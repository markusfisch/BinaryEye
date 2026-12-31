package de.markusfisch.android.binaryeye.keys

import org.bouncycastle.asn1.pkcs.PrivateKeyInfo
import org.bouncycastle.asn1.sec.ECPrivateKey
import org.bouncycastle.asn1.x500.X500NameBuilder
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x9.ECNamedCurveTable
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Calendar
import java.util.TimeZone

private const val SERIAL_NUMBER_BITS = 32
private const val DAYS_FOR_OTHER_TIME_ZONES = 1

class EcKeyPair private constructor(
	val curveName: String,
	val privateKey: PrivateKeyInfo,
	val publicKey: SubjectPublicKeyInfo
) {
	// Seals refer to their signer by its certificate, so there needs to be
	// one, even if nobody else has issued it.
	fun createCertificate(
		country: String,
		signer: String,
		years: Int
	): X509CertificateHolder {
		val name = X500NameBuilder(BCStyle.INSTANCE)
			.addRDN(BCStyle.C, country)
			.addRDN(BCStyle.CN, signer)
			.build()
		val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
		calendar.add(Calendar.DATE, -DAYS_FOR_OTHER_TIME_ZONES)
		val first = calendar.time
		calendar.add(Calendar.YEAR, years)
		return X509v3CertificateBuilder(
			name,
			// The number is part of every VDS, so keep it short.
			BigInteger(SERIAL_NUMBER_BITS, SecureRandom()).add(BigInteger.ONE),
			first,
			calendar.time,
			name,
			publicKey
		).build(
			JcaContentSignerBuilder("SHA256withECDSA")
				.setProvider(bouncyCastle)
				.build(
					KeyFactory.getInstance("EC", bouncyCastle)
						.generatePrivate(PKCS8EncodedKeySpec(privateKey.encoded))
				)
		)
	}

	fun belongsTo(certificate: X509CertificateHolder) =
		certificate.subjectPublicKeyInfo.withNamedCurve() == publicKey

	companion object {
		fun generate(curveName: String): EcKeyPair {
			val keyPair = KeyPairGenerator.getInstance("EC", bouncyCastle)
				.apply { initialize(ECGenParameterSpec(curveName)) }
				.generateKeyPair()
			return checkNotNull(
				of(PrivateKeyInfo.getInstance(keyPair.private.encoded))
			)
		}

		// Returns null if the key can't be used for seals.
		fun of(privateKey: PrivateKeyInfo): EcKeyPair? {
			val curveName = curveNameOf(privateKey.privateKeyAlgorithm)
				?: return null
			val curve = ECNamedCurveTable.getByName(curveName)
			val secret = ECPrivateKey.getInstance(privateKey.parsePrivateKey()).key
			if (secret.signum() < 1 || secret >= curve.n) {
				return null
			}
			val algorithm = algorithmOf(curveName)
			// Never trust the public key that may come with the private one.
			val point = curve.g.multiply(secret).normalize().getEncoded(false)
			return EcKeyPair(
				curveName,
				PrivateKeyInfo(
					algorithm,
					ECPrivateKey(curve.n.bitLength(), secret)
				),
				SubjectPublicKeyInfo(algorithm, point)
			)
		}
	}
}
