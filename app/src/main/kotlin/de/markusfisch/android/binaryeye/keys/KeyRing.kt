package de.markusfisch.android.binaryeye.keys

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.VisibleForTesting
import androidx.core.util.writeBytes
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509CertificateHolder
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID

// Either a key pair, the certificate of somebody else, or just a public key.
class KeyEntry(
	val name: String,
	val publicKey: SubjectPublicKeyInfo,
	val certificate: X509CertificateHolder? = null,
	// Only readable on this device.
	internal val protectedPrivateKey: ByteArray? = null,
	val id: String = UUID.randomUUID().toString()
) {
	val isKeyPair = protectedPrivateKey != null
	val curveName: String?
		get() = curveNameOf(publicKey.algorithm)
}

// Private keys are not in files that are backed up, because the backup
// can't be decrypted on another device anyway.
class KeyRing(
	context: Context,
	private val protection: KeyProtection = defaultProtection
) {
	private val keyPairs = KeyFile(File(context.noBackupFilesDir, FILE_NAME))
	private val others = KeyFile(File(context.filesDir, FILE_NAME))

	fun entries(): List<KeyEntry> = keyPairs.entries() + others.entries()

	fun contains(
		publicKey: SubjectPublicKeyInfo,
		certificate: X509CertificateHolder?,
		isKeyPair: Boolean
	) = entries().any {
		it.publicKey == publicKey && it.certificate == certificate &&
				it.isKeyPair == isKeyPair
	}

	fun find(id: String?): KeyEntry? = entries().find { it.id == id }

	@Throws(IOException::class)
	fun add(name: String, certificate: X509CertificateHolder) = others.add(
		KeyEntry(name, certificate.subjectPublicKeyInfo, certificate)
	)

	@Throws(IOException::class)
	fun add(name: String, publicKey: SubjectPublicKeyInfo) = others.add(
		KeyEntry(name, publicKey)
	)

	@Throws(IOException::class)
	fun add(
		name: String,
		keyPair: EcKeyPair,
		certificate: X509CertificateHolder
	) {
		require(keyPair.belongsTo(certificate))
		keyPairs.add(
			KeyEntry(
				name,
				keyPair.publicKey,
				certificate,
				protection.protect(keyPair.privateKey.encoded)
			)
		)
	}

	// Returns null if the key can't be decrypted (anymore).
	fun keyPairOf(entry: KeyEntry): EcKeyPair? = runCatching {
		entry.protectedPrivateKey?.let {
			EcKeyPair.of(PrivateKeyInfo.getInstance(protection.unprotect(it)))
		}
	}.getOrNull()

	@Throws(IOException::class)
	fun remove(id: String) {
		keyPairs.remove(id)
		others.remove(id)
	}

	companion object {
		private const val FILE_NAME = "keys.json"

		// The key store isn't available in unit tests.
		@VisibleForTesting
		internal var defaultProtection: KeyProtection = DeviceKeyProtection
	}
}

private class KeyFile(file: File) {
	private val file = AtomicFile(file)

	fun entries(): List<KeyEntry> = try {
		read().mapNotNull { runCatching { it.toEntry() }.getOrNull() }
	} catch (_: IOException) {
		emptyList()
	}

	fun add(entry: KeyEntry) = write(read() + entry.toJson())

	fun remove(id: String) {
		val objects = read()
		val remaining = objects.filterNot { it.optString(ID) == id }
		if (remaining.size < objects.size) {
			write(remaining)
		}
	}

	// Doesn't leave out what can't be read, because writing the file would
	// delete it otherwise.
	private fun read(): List<JSONObject> = try {
		val array = JSONArray(String(file.readFully()))
		(0 until array.length()).map { array.getJSONObject(it) }
	} catch (_: FileNotFoundException) {
		emptyList()
	} catch (e: JSONException) {
		throw IOException(e)
	}

	private fun write(objects: List<JSONObject>) = file.writeBytes(
		JSONArray(objects).toString().toByteArray()
	)

	private fun KeyEntry.toJson() = JSONObject().apply {
		put(ID, id)
		put(NAME, name)
		// Keys for something else than seals need to be kept apart.
		put(USE, USE_SIGN)
		put(PUBLIC_KEY, publicKey.encoded.toHexString())
		put(CERTIFICATE, certificate?.encoded?.toHexString())
		put(PRIVATE_KEY, protectedPrivateKey?.toHexString())
	}

	private fun JSONObject.toEntry(): KeyEntry? {
		if (getString(USE) != USE_SIGN) {
			return null
		}
		return KeyEntry(
			getString(NAME),
			SubjectPublicKeyInfo.getInstance(getString(PUBLIC_KEY).hexToByteArray()),
			getBytes(CERTIFICATE)?.let { X509CertificateHolder(it) },
			getBytes(PRIVATE_KEY),
			getString(ID)
		)
	}

	private fun JSONObject.getBytes(key: String) =
		if (has(key)) getString(key).hexToByteArray() else null

	private companion object {
		const val ID = "id"
		const val NAME = "name"
		const val USE = "use"
		const val USE_SIGN = "sign"
		const val PUBLIC_KEY = "public_key"
		const val CERTIFICATE = "certificate"
		const val PRIVATE_KEY = "private_key"
	}
}
