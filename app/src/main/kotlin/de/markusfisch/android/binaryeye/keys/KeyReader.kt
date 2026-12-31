package de.markusfisch.android.binaryeye.keys

import org.bouncycastle.asn1.ASN1BitString
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.ASN1Sequence
import org.bouncycastle.asn1.cms.CMSObjectIdentifiers
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo
import org.bouncycastle.asn1.sec.ECPrivateKey
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.pkcs.PKCS8EncryptedPrivateKeyInfo
import org.bouncycastle.pkcs.jcajce.JcePKCSPBEInputDecryptorProviderBuilder
import org.bouncycastle.util.encoders.Base64
import org.bouncycastle.util.io.pem.PemReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.KeyFactory
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.ZipInputStream

const val MAX_KEY_FILE_SIZE = 16 * 1024 * 1024
private const val MAX_ZIP_ENTRIES = 64
private const val PEM_PREFIX = "-----BEGIN "
private const val PKCS12 = "PKCS12"

// Stronger than the default, which is for very old software.
private const val PKCS12_WITH_AES = "PKCS12-AES256-AES128"

private val zipMagic = "PK\u0003\u0004".toByteArray()
private val base64Regex = """[A-Za-z0-9+/\s]+[=\s]*""".toRegex()

sealed class KeyItem {
	class Certificate(val certificate: X509CertificateHolder) : KeyItem()
	class PublicKey(val publicKey: SubjectPublicKeyInfo) : KeyItem()
	class PrivateKey(
		val keyPair: EcKeyPair,
		val certificate: X509CertificateHolder? = null
	) : KeyItem()

	class Issuers(val masterList: MasterList) : KeyItem()
}

class PasswordRequiredException : IOException()

// Finds out what's in there, because nobody should need to know the format.
// Leaves out what can't be used for seals.
@Throws(PasswordRequiredException::class)
fun readKeys(bytes: ByteArray, password: String? = null): List<KeyItem> {
	val items = if (bytes.startsWith(zipMagic)) {
		readZip(bytes).flatMap { readFile(it, password) }
	} else {
		readFile(bytes, password)
	}
	// A private key and its certificate may be separate parts of a file.
	val certificates = items.filterIsInstance<KeyItem.Certificate>()
		.map { it.certificate }
	val joined = items.map { item ->
		if (item is KeyItem.PrivateKey && item.certificate == null) {
			KeyItem.PrivateKey(
				item.keyPair,
				certificates.find { item.keyPair.belongsTo(it) }
			)
		} else {
			item
		}
	}
	val used = joined.filterIsInstance<KeyItem.PrivateKey>()
		.mapNotNull { it.certificate }
	return joined.filterNot {
		it is KeyItem.Certificate && it.certificate in used
	}
}

private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size &&
		copyOf(prefix.size).contentEquals(prefix)

private fun readZip(bytes: ByteArray): List<ByteArray> = try {
	ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
		var left = MAX_KEY_FILE_SIZE
		generateSequence { zip.nextEntry }
			.take(MAX_ZIP_ENTRIES)
			.filterNot { it.isDirectory }
			.map { zip.readBytesOrThrow(left).also { left -= it.size } }
			.toList()
	}
} catch (_: IOException) {
	emptyList()
}

@Throws(IOException::class)
fun InputStream.readBytesOrThrow(max: Int): ByteArray {
	val out = ByteArrayOutputStream()
	val buffer = ByteArray(8192)
	while (true) {
		val count = read(buffer)
		if (count < 0) {
			return out.toByteArray()
		}
		if (out.size() + count > max) {
			throw IOException("too large")
		}
		out.write(buffer, 0, count)
	}
}

private fun readFile(bytes: ByteArray, password: String?): List<KeyItem> {
	val text = String(bytes, Charsets.ISO_8859_1)
	return when {
		text.contains(PEM_PREFIX) -> PemReader(text.reader()).use { reader ->
			generateSequence {
				runCatching { reader.readPemObject() }.getOrNull()
			}.map { it.content }.toList()
		}

		text.matches(base64Regex) -> listOfNotNull(
			runCatching { Base64.decode(text) }.getOrNull()
		)

		else -> listOf(bytes)
	}.flatMap {
		try {
			readDer(it, password)
		} catch (e: PasswordRequiredException) {
			throw e
		} catch (_: Exception) {
			emptyList()
		}
	}
}

private fun readDer(der: ByteArray, password: String?): List<KeyItem> {
	val parts = ASN1Sequence.getInstance(der).toList()
	val (first, second) = parts
	return when {
		first == CMSObjectIdentifiers.signedData -> readSignedData(der)
		first is ASN1Integer && second is ASN1OctetString ->
			listOfNotNull(readSec1(ECPrivateKey.getInstance(der)))

		first is ASN1Integer && second is ASN1Sequence ->
			if (second.getObjectAt(0) == CMSObjectIdentifiers.data) {
				readPkcs12(der, password ?: throw PasswordRequiredException())
			} else {
				listOfNotNull(readPrivateKey(PrivateKeyInfo.getInstance(der)))
			}

		first is ASN1Sequence && second is ASN1OctetString ->
			listOfNotNull(
				readEncryptedKey(
					der,
					password ?: throw PasswordRequiredException()
				)
			)

		first is ASN1Sequence && second is ASN1BitString ->
			listOfNotNull(
				SubjectPublicKeyInfo.getInstance(der).withNamedCurve()
					?.let { KeyItem.PublicKey(it) }
			)

		else -> listOfNotNull(readCertificate(X509CertificateHolder(der)))
	}
}

private fun readCertificate(certificate: X509CertificateHolder) =
	curveNameOf(certificate.subjectPublicKeyInfo.algorithm)?.let {
		KeyItem.Certificate(certificate)
	}

private fun readPrivateKey(privateKey: PrivateKeyInfo) =
	EcKeyPair.of(privateKey)?.let { KeyItem.PrivateKey(it) }

private fun readSec1(privateKey: ECPrivateKey) = privateKey.parametersObject
	?.let {
		readPrivateKey(
			PrivateKeyInfo(
				AlgorithmIdentifier(X9ObjectIdentifiers.id_ecPublicKey, it),
				privateKey
			)
		)
	}

private fun readSignedData(der: ByteArray): List<KeyItem> {
	val signedData = CMSSignedData(der)
	return if (MasterList.isMasterList(signedData)) {
		listOf(KeyItem.Issuers(MasterList.of(der)))
	} else {
		signedData.certificates.getMatches(null)
			.filterIsInstance<X509CertificateHolder>()
			.mapNotNull(::readCertificate)
	}
}

private fun readEncryptedKey(der: ByteArray, password: String) = try {
	readPrivateKey(
		PKCS8EncryptedPrivateKeyInfo(der).decryptPrivateKeyInfo(
			JcePKCSPBEInputDecryptorProviderBuilder()
				.setProvider(bouncyCastle)
				.build(password.toCharArray())
		)
	)
} catch (_: Exception) {
	// There's no way to tell a wrong password from broken data.
	throw PasswordRequiredException()
}

private fun readPkcs12(der: ByteArray, password: String): List<KeyItem> {
	val chars = password.toCharArray()
	val keyStore = KeyStore.getInstance(PKCS12, bouncyCastle)
	try {
		keyStore.load(ByteArrayInputStream(der), chars)
	} catch (_: IOException) {
		throw PasswordRequiredException()
	}
	return keyStore.aliases().toList().mapNotNull { alias ->
		val certificate = keyStore.getCertificate(alias)?.let {
			X509CertificateHolder(it.encoded)
		}
		if (keyStore.isKeyEntry(alias)) {
			EcKeyPair.of(
				PrivateKeyInfo.getInstance(keyStore.getKey(alias, chars).encoded)
			)?.let { keyPair ->
				KeyItem.PrivateKey(
					keyPair,
					certificate?.takeIf { keyPair.belongsTo(it) }
				)
			}
		} else {
			certificate?.let(::readCertificate)
		}
	}
}

fun writePkcs12(
	name: String,
	keyPair: EcKeyPair,
	certificate: X509CertificateHolder,
	password: String
): ByteArray {
	val chars = password.toCharArray()
	return ByteArrayOutputStream().also {
		KeyStore.getInstance(PKCS12_WITH_AES, bouncyCastle).apply {
			load(null, null)
			setKeyEntry(
				name,
				KeyFactory.getInstance("EC", bouncyCastle)
					.generatePrivate(
						PKCS8EncodedKeySpec(
							keyPair.privateKey.encoded
						)
					),
				chars,
				arrayOf(
					CertificateFactory
						.getInstance("X.509", bouncyCastle)
						.generateCertificate(certificate.encoded.inputStream())
				)
			)
		}.store(it, chars)
	}.toByteArray()
}

fun X509CertificateHolder.toPem() = encoded.toPem("CERTIFICATE")

private fun ByteArray.toPem(type: String) = "-----BEGIN $type-----\n" +
		Base64.toBase64String(this).chunked(64).joinToString("\n") +
		"\n-----END $type-----\n"
