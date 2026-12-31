package de.markusfisch.android.binaryeye.keys

import android.content.Context
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class KeyRingTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val keyRing = KeyRing(context, FlippedBits)
	private val keyPair = EcKeyPair.generate(curveNames.first())
	private val certificate = keyPair.createCertificate("DE", "XY", 5)

	@Test
	fun keepsKeys() {
		assertTrue(keyRing.entries().isEmpty())
		keyRing.add(CERTIFICATE, certificate)
		keyRing.add(PUBLIC_KEY, keyPair.publicKey)
		keyRing.add(KEY_PAIR, keyPair, certificate)

		val entries = KeyRing(context, FlippedBits).entries()
		assertEquals(
			listOf(KEY_PAIR, CERTIFICATE, PUBLIC_KEY),
			entries.map { it.name }
		)
		assertEquals(
			listOf(certificate, certificate, null),
			entries.map { it.certificate }
		)
		assertTrue(entries.all { it.publicKey == keyPair.publicKey })
		assertEquals(listOf(true, false, false), entries.map { it.isKeyPair })
		assertArrayEquals(
			keyPair.privateKey.encoded,
			keyRing.keyPairOf(entries.first())?.privateKey?.encoded
		)

		keyRing.remove(entries.first().id)
		assertNull(keyRing.find(entries.first().id))
		assertEquals(2, keyRing.entries().size)
	}

	@Test
	fun doesNotBackUpPrivateKeys() {
		keyRing.add(KEY_PAIR, keyPair, certificate)
		assertFalse(
			context.filesDir.walk().any {
				it.isFile && KEY_PAIR in it.readText()
			}
		)
	}

	@Test
	fun doesNotReplaceUnreadableFile() {
		keyRing.add(CERTIFICATE, certificate)
		val file = context.filesDir.walk().first { it.isFile }
		val broken = "broken"
		file.writeText(broken)
		assertTrue(keyRing.entries().isEmpty())
		assertThrows(IOException::class.java) {
			keyRing.add(PUBLIC_KEY, keyPair.publicKey)
		}
		assertEquals(broken, file.readText())
	}

	@Test
	fun survivesLostProtection() {
		keyRing.add(KEY_PAIR, keyPair, certificate)
		val other = KeyRing(context, object : KeyProtection by FlippedBits {
			override fun unprotect(protectedKey: ByteArray) =
				throw IllegalStateException()
		})
		assertNull(other.keyPairOf(other.entries().single()))
	}

	private companion object {
		const val CERTIFICATE = "a certificate"
		const val PUBLIC_KEY = "a public key"
		const val KEY_PAIR = "a key pair"
	}
}

// The key store of Android isn't available in unit tests.
object FlippedBits : KeyProtection {
	override fun protect(privateKey: ByteArray) = flip(privateKey)
	override fun unprotect(protectedKey: ByteArray) = flip(protectedKey)
	private fun flip(bytes: ByteArray) =
		ByteArray(bytes.size) { bytes[it].toInt().inv().toByte() }
}
