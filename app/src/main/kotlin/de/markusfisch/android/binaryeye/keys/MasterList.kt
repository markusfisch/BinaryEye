package de.markusfisch.android.binaryeye.keys

import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.cms.CMSAttributes
import org.bouncycastle.asn1.cms.Time
import org.bouncycastle.asn1.icao.CscaMasterList
import org.bouncycastle.asn1.icao.ICAOObjectIdentifiers
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import java.util.Date

private const val ISSUER_COUNTRY = "DE"
private val masterListSigning = KeyPurposeId.getInstance(
	ASN1ObjectIdentifier("2.23.136.1.1.3")
)

// The certificates states use to issue other certificates (CSCA),
// collected and signed by one of these states.
class MasterList private constructor(
	val encoded: ByteArray,
	val certificates: List<X509CertificateHolder>,
	val signer: X509CertificateHolder,
	val date: Date
) {
	val countries = certificates.map { it.country().uppercase() }.distinct()

	// Only a list that is signed by Germany may be used without asking. New
	// issuers are certified by their predecessors, so even very old issuers
	// lead to the one that has issued the signer.
	fun isTrustedBy(issuers: List<X509CertificateHolder>): Boolean {
		val candidates = certificates.filter { it.isGerman() && it.isIssuer() }
		var trusted = issuers.filter { it.isGerman() }
		do {
			val added = candidates.filter {
				it !in trusted && it.isIssuedByAnyOf(trusted)
			}
			trusted = trusted + added
		} while (added.isNotEmpty())
		return ExtendedKeyUsage.fromExtensions(signer.extensions)
			?.hasKeyPurposeId(masterListSigning) == true &&
				signer.isValidOn(date) &&
				signer.isIssuedByAnyOf(trusted)
	}

	companion object {
		fun isMasterList(signedData: CMSSignedData) =
			signedData.signedContentTypeOID ==
					ICAOObjectIdentifiers.id_icao_cscaMasterList.id

		// Throws an exception if the list isn't signed properly.
		fun of(encoded: ByteArray): MasterList {
			val signedData = CMSSignedData(encoded)
			require(isMasterList(signedData))
			val signature = signedData.signerInfos.signers.first()
			val signer = signedData.certificates.getMatches(null)
				.filterIsInstance<X509CertificateHolder>()
				.first { signature.sid.match(it) }
			require(
				signature.verify(
					JcaSimpleSignerInfoVerifierBuilder()
						.setProvider(bouncyCastle)
						// Also checks if the certificate was valid at the
						// date of the signature.
						.build(signer)
				)
			)
			return MasterList(
				encoded,
				CscaMasterList.getInstance(
					signedData.signedContent.content as ByteArray
				).certStructs.map { X509CertificateHolder(it) },
				signer,
				Time.getInstance(
					signature.signedAttributes
						.get(CMSAttributes.signingTime)
						.attrValues.getObjectAt(0)
				).date
			)
		}
	}
}

private fun X509CertificateHolder.isGerman() =
	country().equals(ISSUER_COUNTRY, ignoreCase = true)

private fun X509CertificateHolder.isIssuer() =
	BasicConstraints.fromExtensions(extensions)?.isCA == true
