package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.keys.curveNameOf
import de.markusfisch.android.binaryeye.keys.idbReference
import de.markusfisch.android.binaryeye.keys.isIssuedByAnyOf
import de.markusfisch.android.binaryeye.keys.loadCertificateAssets
import de.markusfisch.android.binaryeye.keys.vdsReference
import de.markusfisch.android.binaryeye.keys.withNamedCurve
import de.tsenger.vdstools.Verifier
import de.tsenger.vdstools.asn1.DerTlv
import de.tsenger.vdstools.generic.Seal
import de.tsenger.vdstools.generic.SignatureInfo
import de.tsenger.vdstools.idb.IdbSeal
import kotlinx.datetime.LocalDate
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509CertificateHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Certificates of signers sign the seals. They are usually not part of the
// seal and only trusted if a state (CSCA) has issued them, or if the user
// has added them.
class SealCertificates(
	val signers: List<X509CertificateHolder>,
	val added: List<KeyEntry> = emptyList(),
	val isMasterListOutdated: () -> Boolean = { false },
	loadIssuers: () -> List<X509CertificateHolder>
) {
	val issuers by lazy(loadIssuers)
}

// The first one wins if there are different results for several signers.
enum class SealVerification(val labelResId: Int) {
	VERIFIED(R.string.idb_verification_verified),
	VERIFIED_BY_ADDED_KEY(R.string.seal_verified_by_added_key),
	SIGNATURE_INVALID(R.string.idb_verification_signature_invalid),
	SIGNER_INVALID(R.string.idb_verification_invalid_signer_certificate),
	ISSUER_UNKNOWN(
		R.string.idb_verification_signer_certificate_issuer_not_found_in_master_list
	),
	SIGNER_MISSING(R.string.idb_verification_missing_signer_certificate),
	UNSIGNED(R.string.idb_verification_unsigned),
	ERROR(R.string.idb_verification_error)
}

class SealStatus(
	val verification: SealVerification,
	val signer: X509CertificateHolder? = null,
	// What the user calls the key.
	val keyName: String? = null,
	// Only the master list can tell if the signer is official.
	val needsMasterList: Boolean = false
)

object SealVerifier {
	private const val SIGNERS_ASSET = "signer_certificates"
	private const val SIGNER_CERTIFICATE_TAG: Byte = 0x7e
	private const val SIGNED_IDB_HEADER_SIZE = 12

	@Volatile
	private var bundledSigners: List<X509CertificateHolder>? = null

	fun verify(context: Context, seal: Seal) = verify(
		seal,
		context.loadCertificates()
	)

	internal fun verify(
		seal: Seal,
		certificates: SealCertificates
	): SealStatus {
		val signatureInfo = seal.signatureInfo
			?: return SealStatus(SealVerification.UNSIGNED)
		val reference = signatureInfo.signerCertificateReference
		val isIdb = seal is IdbSeal
		val embedded = if (seal is IdbSeal) seal.embeddedCertificate() else null
		val candidates = listOfNotNull(embedded) + certificates.signers +
				certificates.added.mapNotNull { it.certificate }
		return candidates.distinct().filter {
			(if (isIdb) it.idbReference() else it.vdsReference())
				.equals(reference, ignoreCase = true)
		}.map {
			verifyWith(it, signatureInfo, certificates)
		}.minByOrNull {
			it.verification
		} ?: verifyWithPublicKeys(signatureInfo, certificates.added)
	}

	private fun verifyWith(
		signer: X509CertificateHolder,
		signatureInfo: SignatureInfo,
		certificates: SealCertificates
	): SealStatus {
		val added = certificates.added.find { it.certificate == signer }
		val isOfficial = signer.isIssuedByAnyOf(certificates.issuers)
		val verification = when {
			!isOfficial && added == null -> SealVerification.ISSUER_UNKNOWN

			// Documents are valid for longer than their signer signs,
			// so only the date of the signature matters.
			!signer.isValidOn(signatureInfo.signingDate) ->
				SealVerification.SIGNER_INVALID

			else -> verifySignature(
				signatureInfo,
				signer.subjectPublicKeyInfo,
				if (isOfficial) {
					SealVerification.VERIFIED
				} else {
					SealVerification.VERIFIED_BY_ADDED_KEY
				}
			)
		}
		return SealStatus(
			verification,
			signer,
			added?.name,
			(verification == SealVerification.ISSUER_UNKNOWN ||
					verification == SealVerification.VERIFIED_BY_ADDED_KEY) &&
					// States don't let signers issue themselves.
					signer.issuer != signer.subject &&
					certificates.isMasterListOutdated()
		)
	}

	// Nothing in the seal refers to a key without a certificate, so the
	// only way to find it is to try.
	private fun verifyWithPublicKeys(
		signatureInfo: SignatureInfo,
		added: List<KeyEntry>
	): SealStatus = added.filter { it.certificate == null }.find {
		verifySignature(
			signatureInfo,
			it.publicKey,
			SealVerification.VERIFIED_BY_ADDED_KEY
		) == SealVerification.VERIFIED_BY_ADDED_KEY
	}?.let {
		SealStatus(SealVerification.VERIFIED_BY_ADDED_KEY, keyName = it.name)
	} ?: SealStatus(SealVerification.SIGNER_MISSING)

	private fun verifySignature(
		signatureInfo: SignatureInfo,
		publicKey: SubjectPublicKeyInfo,
		verified: SealVerification
	): SealVerification = try {
		// The library needs a name for the curve.
		val namedKey = checkNotNull(publicKey.withNamedCurve())
		when (
			Verifier(
				signatureInfo,
				namedKey.encoded,
				checkNotNull(curveNameOf(namedKey.algorithm))
			).verify()
		) {
			Verifier.Result.SignatureValid -> verified
			Verifier.Result.SignatureInvalid ->
				SealVerification.SIGNATURE_INVALID

			Verifier.Result.VerifyError -> SealVerification.ERROR
		}
	} catch (_: Exception) {
		SealVerification.ERROR
	}

	// The library parses this certificate but doesn't give access to it.
	private fun IdbSeal.embeddedCertificate() = runCatching {
		DerTlv.parseAll(
			encoded.copyOfRange(SIGNED_IDB_HEADER_SIZE, encoded.size)
		).find {
			it.tag == SIGNER_CERTIFICATE_TAG
		}?.let {
			X509CertificateHolder(it.value)
		}
	}.getOrNull()

	private fun X509CertificateHolder.isValidOn(date: LocalDate) =
		date.toString() in notBefore.toIsoDate()..notAfter.toIsoDate()

	private fun Date.toIsoDate() = SimpleDateFormat(
		"yyyy-MM-dd",
		Locale.US
	).apply {
		timeZone = TimeZone.getTimeZone("UTC")
	}.format(this)

	internal fun Context.loadCertificates() = SealCertificates(
		bundledSigners ?: loadCertificateAssets(SIGNERS_ASSET)
			.also { bundledSigners = it },
		KeyRing(this).entries(),
		{ MasterLists(this).isOutdated() }
	) {
		MasterLists(this).issuers()
	}
}
