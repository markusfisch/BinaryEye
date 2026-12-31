package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.tsenger.vdstools.Verifier
import de.tsenger.vdstools.asn1.DerTlv
import de.tsenger.vdstools.generic.Seal
import de.tsenger.vdstools.idb.IdbSeal
import kotlinx.datetime.LocalDate
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.icao.CscaMasterList
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.asn1.x9.X962Parameters
import org.bouncycastle.asn1.x9.X9ECParameters
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// Certificates of signers sign the seals. They are usually not part of the
// seal and only trusted if a state (CSCA) has issued them.
class SealCertificates(
	val signers: List<X509CertificateHolder>,
	loadIssuers: () -> List<X509CertificateHolder>
) {
	val issuers by lazy(loadIssuers)
}

enum class SealVerification(val labelResId: Int) {
	UNSIGNED(R.string.idb_verification_unsigned),
	SIGNER_MISSING(R.string.idb_verification_missing_signer_certificate),
	ISSUER_UNKNOWN(
		R.string.idb_verification_signer_certificate_issuer_not_found_in_master_list
	),
	SIGNER_INVALID(R.string.idb_verification_invalid_signer_certificate),
	SIGNATURE_INVALID(R.string.idb_verification_signature_invalid),
	VERIFIED(R.string.idb_verification_verified),
	ERROR(R.string.idb_verification_error)
}

object SealVerifier {
	private const val MASTER_LIST_ASSET = "DE_ML_2026-01-08-12-20-54.ml"
	private const val SIGNERS_ASSET = "signer_certificates"
	private const val SIGNER_CERTIFICATE_TAG: Byte = 0x7e
	private const val SIGNED_IDB_HEADER_SIZE = 12
	private const val CERTIFICATE_REFERENCE_SIZE = 5

	private val provider by lazy { BouncyCastleProvider() }

	// The curves ICAO 9303-13 allows for seals.
	private val curves by lazy {
		listOf(
			"secp224r1",
			"secp256r1",
			"secp384r1",
			"secp521r1",
			"brainpoolP224r1",
			"brainpoolP256r1",
			"brainpoolP320r1",
			"brainpoolP384r1",
			"brainpoolP512r1"
		).map { it to ECNamedCurveTable.getByName(it) }
	}

	@Volatile
	private var bundledCertificates: SealCertificates? = null

	fun verify(context: Context, seal: Seal): List<SealField> = verify(
		context,
		seal,
		bundledCertificates ?: context.loadCertificates().also {
			bundledCertificates = it
		}
	)

	internal fun verify(
		context: Context,
		seal: Seal,
		certificates: SealCertificates
	): List<SealField> = buildList {
		val signer = seal.findSigner(certificates.signers)
		add(
			SealField(
				R.string.idb_verification,
				context.getString(
					verificationOf(seal, signer, certificates).labelResId
				)
			)
		)
		val signatureInfo = seal.signatureInfo ?: return@buildList
		add(
			SealField(
				R.string.idb_certificate_reference,
				signatureInfo.signerCertificateReference
			)
		)
		add(
			SealField(
				R.string.vds_signing_date,
				signatureInfo.signingDate.toString()
			)
		)
		if (signer != null) {
			add(
				SealField(
					R.string.idb_signer_certificate_subject,
					signer.subject.toString()
				)
			)
			add(
				SealField(
					R.string.idb_signer_certificate_issuer,
					signer.issuer.toString()
				)
			)
		}
	}

	private fun verificationOf(
		seal: Seal,
		signer: X509CertificateHolder?,
		certificates: SealCertificates
	): SealVerification = try {
		val signatureInfo = seal.signatureInfo
		when {
			signatureInfo == null -> SealVerification.UNSIGNED
			signer == null -> SealVerification.SIGNER_MISSING
			!signer.isIssuedByAnyOf(certificates.issuers) ->
				SealVerification.ISSUER_UNKNOWN

			// Documents are valid for longer than their signer signs, so
			// only the date of the signature matters.
			!signer.isValidOn(signatureInfo.signingDate) ->
				SealVerification.SIGNER_INVALID

			else -> {
				val (curveName, publicKey) = checkNotNull(
					namedCurveKeyOf(signer)
				)
				when (
					Verifier(signatureInfo, publicKey.encoded, curveName)
						.verify()
				) {
					Verifier.Result.SignatureValid ->
						SealVerification.VERIFIED

					Verifier.Result.SignatureInvalid ->
						SealVerification.SIGNATURE_INVALID

					Verifier.Result.VerifyError -> SealVerification.ERROR
				}
			}
		}
	} catch (_: Exception) {
		SealVerification.ERROR
	}

	private fun Seal.findSigner(
		signers: List<X509CertificateHolder>
	): X509CertificateHolder? {
		val reference = signatureInfo?.signerCertificateReference
			?: return null
		return if (this is IdbSeal) {
			(listOfNotNull(embeddedCertificate()) + signers).find {
				it.idbReference().equals(reference, ignoreCase = true)
			}
		} else {
			signers.find {
				it.vdsReference().equals(reference, ignoreCase = true)
			}
		}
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

	// The last bytes of the SHA-1 of the certificate.
	internal fun X509CertificateHolder.idbReference() = MessageDigest
		.getInstance("SHA-1")
		.digest(encoded)
		.takeLast(CERTIFICATE_REFERENCE_SIZE)
		.toByteArray()
		.toHexString()

	// Country and name of the signer, followed by the serial number.
	internal fun X509CertificateHolder.vdsReference() =
		listOf(BCStyle.C, BCStyle.CN).joinToString("") { type ->
			subject.getRDNs(type).firstOrNull()?.first?.value?.toString()
				.orEmpty()
		} + serialNumber.toString(16)

	internal fun X509CertificateHolder.isIssuedByAnyOf(
		issuers: List<X509CertificateHolder>
	) = issuers.any {
		it.subject == issuer && runCatching {
			isSignatureValid(
				JcaContentVerifierProviderBuilder()
					.setProvider(provider)
					.build(it.subjectPublicKeyInfo)
			)
		}.getOrDefault(false)
	}

	private fun X509CertificateHolder.isValidOn(date: LocalDate) =
		date.toString() in notBefore.toIsoDate()..notAfter.toIsoDate()

	private fun Date.toIsoDate() = SimpleDateFormat(
		"yyyy-MM-dd",
		Locale.US
	).apply {
		timeZone = TimeZone.getTimeZone("UTC")
	}.format(this)

	// Certificates of states contain the parameters of the curve instead
	// of its name, but the library needs a name.
	internal fun namedCurveKeyOf(
		certificate: X509CertificateHolder
	): Pair<String, SubjectPublicKeyInfo>? {
		val key = certificate.subjectPublicKeyInfo
		val parameters = X962Parameters.getInstance(key.algorithm.parameters)
			.parameters
		val oid = parameters as? ASN1ObjectIdentifier
		val explicit = if (oid == null) {
			X9ECParameters.getInstance(parameters)
		} else {
			null
		}
		val name = curves.find { (name, curve) ->
			if (explicit == null) {
				ECNamedCurveTable.getOID(name) == oid
			} else {
				curve.curve.equals(explicit.curve) &&
						curve.g.equals(explicit.g) &&
						curve.n == explicit.n
			}
		}?.first ?: return null
		return name to SubjectPublicKeyInfo(
			AlgorithmIdentifier(
				key.algorithm.algorithm,
				ECNamedCurveTable.getOID(name)
			),
			key.publicKeyData.bytes
		)
	}

	internal fun Context.loadCertificates() = SealCertificates(
		assets.list(SIGNERS_ASSET).orEmpty().map { name ->
			assets.open("$SIGNERS_ASSET/$name").use {
				X509CertificateHolder(it.readBytes())
			}
		}
	) {
		val signedContent = assets.open(MASTER_LIST_ASSET).use {
			CMSSignedData(it.readBytes())
		}.signedContent.content as ByteArray
		CscaMasterList.getInstance(signedContent).certStructs.map {
			X509CertificateHolder(it)
		}
	}
}
