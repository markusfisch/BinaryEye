package de.markusfisch.android.binaryeye.keys

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.annotation.RequiresApi
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface KeyProtection {
	fun protect(privateKey: ByteArray): ByteArray
	fun unprotect(protectedKey: ByteArray): ByteArray
}

// Android's key store doesn't support the Brainpool curves, so it holds the
// key that encrypts the private keys instead of the private keys.
val canProtectKeys = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

object DeviceKeyProtection : KeyProtection {
	private const val KEY_STORE = "AndroidKeyStore"
	private const val ALIAS = "key_ring"
	private const val TRANSFORMATION = "AES/GCM/NoPadding"
	private const val IV_SIZE = 12
	private const val TAG_BITS = 128
	private const val KEY_BITS = 256

	@RequiresApi(Build.VERSION_CODES.M)
	override fun protect(privateKey: ByteArray): ByteArray {
		val cipher = Cipher.getInstance(TRANSFORMATION)
		cipher.init(Cipher.ENCRYPT_MODE, getKey() ?: createKey())
		return cipher.iv + cipher.doFinal(privateKey)
	}

	override fun unprotect(protectedKey: ByteArray): ByteArray {
		val cipher = Cipher.getInstance(TRANSFORMATION)
		cipher.init(
			Cipher.DECRYPT_MODE,
			checkNotNull(getKey()),
			GCMParameterSpec(TAG_BITS, protectedKey, 0, IV_SIZE)
		)
		return cipher.doFinal(protectedKey, IV_SIZE, protectedKey.size - IV_SIZE)
	}

	private fun getKey() = KeyStore.getInstance(KEY_STORE)
		.apply { load(null) }
		.getKey(ALIAS, null) as? SecretKey

	@RequiresApi(Build.VERSION_CODES.M)
	private fun createKey(): SecretKey = KeyGenerator
		.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEY_STORE)
		.apply {
			init(
				KeyGenParameterSpec.Builder(
					ALIAS,
					KeyProperties.PURPOSE_ENCRYPT or
							KeyProperties.PURPOSE_DECRYPT
				)
					.setBlockModes(KeyProperties.BLOCK_MODE_GCM)
					.setEncryptionPaddings(
						KeyProperties.ENCRYPTION_PADDING_NONE
					)
					.setKeySize(KEY_BITS)
					.build()
			)
		}
		.generateKey()
}
