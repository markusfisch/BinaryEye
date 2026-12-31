package de.markusfisch.android.binaryeye.keys

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
class KeyReaderTest {
	private val certificate = readOne<KeyItem.Certificate>(CERTIFICATE)
		.certificate

	@Test
	fun readsCertificates() {
		assertEquals("DEXY", certificate.signerIdentifier())
		assertEquals("DEXY1a2b", certificate.vdsReference())
		assertEquals(
			certificate,
			readOne<KeyItem.Certificate>("cert.cer").certificate
		)
		assertEquals(
			certificate,
			(readKeys(certificate.toPem().toByteArray()).single()
					as KeyItem.Certificate).certificate
		)
	}

	@Test
	fun readsPublicKey() = assertEquals(
		certificate.subjectPublicKeyInfo,
		readOne<KeyItem.PublicKey>("pub.pem").publicKey
	)

	@Test
	fun readsPrivateKeys() {
		for (name in listOf(PRIVATE_KEY, "p8.pem")) {
			assertBelongsToCertificate(readOne<KeyItem.PrivateKey>(name))
		}
	}

	@Test
	fun readsProtectedPrivateKeys() {
		for (name in listOf("p8enc.pem", "pair.p12")) {
			for (password in listOf(null, "wrong")) {
				assertThrows(name, PasswordRequiredException::class.java) {
					readKeys(resource(name), password)
				}
			}
			assertBelongsToCertificate(
				readOne<KeyItem.PrivateKey>(name, PASSWORD)
			)
		}
	}

	@Test
	fun joinsPrivateKeyAndCertificate() {
		val names = listOf(PRIVATE_KEY, CERTIFICATE)
		val zip = ByteArrayOutputStream().also { out ->
			ZipOutputStream(out).use { zip ->
				names.forEach {
					zip.putNextEntry(ZipEntry(it))
					zip.write(resource(it))
				}
			}
		}.toByteArray()
		for (bytes in listOf(
			zip,
			names.map(::resource).reduce(ByteArray::plus)
		)) {
			assertEquals(
				certificate,
				(readKeys(bytes).single() as KeyItem.PrivateKey).certificate
			)
		}
	}

	@Test
	fun restoresExportedKeyPairs() {
		for (curveName in curveNames) {
			val keyPair = EcKeyPair.generate(curveName)
			val own = keyPair.createCertificate("DE", "AB", 5)
			val restored = readKeys(
				writePkcs12("name", keyPair, own, PASSWORD),
				PASSWORD
			).single() as KeyItem.PrivateKey
			assertEquals(own, restored.certificate)
			assertEquals(curveName, restored.keyPair.curveName)
			assertArrayEquals(
				keyPair.privateKey.encoded,
				restored.keyPair.privateKey.encoded
			)
			assertTrue(own.isIssuedByAnyOf(listOf(own)))
		}
	}

	@Test
	fun ignoresEverythingElse() {
		for (text in listOf("", "Hello", "PK\u0003\u0004", "-----BEGIN X-----")) {
			assertTrue(text, readKeys(text.toByteArray()).isEmpty())
		}
		val truncated = resource("cert.cer").let { it.copyOf(it.size / 2) }
		assertTrue(readKeys(truncated).isEmpty())
	}

	private fun assertBelongsToCertificate(key: KeyItem.PrivateKey) {
		assertTrue(key.keyPair.belongsTo(certificate))
		key.certificate?.let { assertEquals(certificate, it) }
			?: assertNull(key.certificate)
	}

	private inline fun <reified T : KeyItem> readOne(
		name: String,
		password: String? = null
	) = readKeys(resource(name), password).single() as T

	private fun resource(name: String) = checkNotNull(
		javaClass.getResourceAsStream("/keys/$name")
	).use { it.readBytes() }

	private companion object {
		const val CERTIFICATE = "cert.pem"
		const val PRIVATE_KEY = "sec1.pem"
		const val PASSWORD = "secret"
	}
}
