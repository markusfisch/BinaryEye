package de.markusfisch.android.binaryeye.keys

import android.content.Context
import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.asn1.x9.X962Parameters
import org.bouncycastle.asn1.x9.X9ECParameters
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentVerifierProviderBuilder
import java.security.MessageDigest

private const val CERTIFICATE_REFERENCE_SIZE = 5

// Android's own provider lacks the Brainpool curves.
val bouncyCastle by lazy { BouncyCastleProvider() }

// The curves ICAO 9303-13 allows for seals, so nothing above 512 bits.
val curveNames = listOf(
	"secp256r1",
	"secp224r1",
	"secp384r1",
	"brainpoolP224r1",
	"brainpoolP256r1",
	"brainpoolP320r1",
	"brainpoolP384r1",
	"brainpoolP512r1"
)

private val curves by lazy {
	curveNames.map { it to ECNamedCurveTable.getByName(it) }
}

fun algorithmOf(curveName: String) = AlgorithmIdentifier(
	X9ObjectIdentifiers.id_ecPublicKey,
	ECNamedCurveTable.getOID(curveName)
)

// Certificates of states contain the parameters of the curve instead of
// its name. Returns null for other curves, and for keys that aren't EC.
fun curveNameOf(algorithm: AlgorithmIdentifier): String? {
	if (algorithm.algorithm != X9ObjectIdentifiers.id_ecPublicKey) {
		return null
	}
	val parameters = X962Parameters.getInstance(algorithm.parameters).parameters
	if (parameters is ASN1ObjectIdentifier) {
		return curveNames.find { ECNamedCurveTable.getOID(it) == parameters }
	}
	val explicit = X9ECParameters.getInstance(parameters)
	return curves.find { (_, curve) ->
		curve.curve.equals(explicit.curve) &&
				curve.g.equals(explicit.g) &&
				curve.n == explicit.n
	}?.first
}

// Returns the same key with the name of its curve.
fun SubjectPublicKeyInfo.withNamedCurve(): SubjectPublicKeyInfo? =
	curveNameOf(algorithm)?.let {
		SubjectPublicKeyInfo(algorithmOf(it), publicKeyData.bytes)
	}

// The last bytes of the SHA-1 of the certificate.
fun X509CertificateHolder.idbReference() = MessageDigest
	.getInstance("SHA-1")
	.digest(encoded)
	.takeLast(CERTIFICATE_REFERENCE_SIZE)
	.toByteArray()
	.toHexString()

fun X509CertificateHolder.country() = attribute(BCStyle.C)

// Country and name of the signer.
fun X509CertificateHolder.signerIdentifier() =
	(country() + attribute(BCStyle.CN)).uppercase()

// The identifier of the signer, followed by the serial number.
fun X509CertificateHolder.vdsReference() =
	signerIdentifier() + serialNumber.toString(16)

private fun X509CertificateHolder.attribute(type: ASN1ObjectIdentifier) =
	subject.getRDNs(type).firstOrNull()?.first?.value?.toString().orEmpty()

fun X509CertificateHolder.fingerprint() = fingerprintOf(encoded)

fun fingerprintOf(bytes: ByteArray) = MessageDigest
	.getInstance("SHA-256")
	.digest(bytes)
	.toHexString()
	.uppercase()
	.chunked(4)
	.joinToString(" ")

fun X509CertificateHolder.isIssuedByAnyOf(
	issuers: List<X509CertificateHolder>
) = issuers.any {
	it.subject == issuer && runCatching {
		isSignatureValid(
			JcaContentVerifierProviderBuilder()
				.setProvider(bouncyCastle)
				.build(it.subjectPublicKeyInfo)
		)
	}.getOrDefault(false)
}

fun Context.loadCertificateAssets(directory: String) = assets.list(directory)
	.orEmpty()
	.map { name ->
		assets.open("$directory/$name").use {
			X509CertificateHolder(it.readBytes())
		}
	}
