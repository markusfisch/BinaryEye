package de.markusfisch.android.binaryeye.content

import android.util.Base64
import androidx.core.net.toUri

data class OtpExport(
	val accounts: List<OtpAccount>,
	// Large exports are split into several codes.
	val part: Int,
	val parts: Int
)

data class OtpAccount(
	val name: String,
	val issuer: String,
	val secret: String,
	val type: String,
	val algorithm: String,
	val digits: Int,
	val counter: Long
) {
	companion object {
		// What almost all accounts use.
		const val DEFAULT_ALGORITHM = "SHA1"
		const val DEFAULT_DIGITS = 6
		const val TOTP = "TOTP"
		const val HOTP = "HOTP"
	}
}

/** Parses the codes Google Authenticator exports accounts with. The data
 * is a message in the format of Protocol Buffers. */
object OtpExportParser {
	private const val PREFIX = "otpauth-migration://"

	private const val EXPORT_ACCOUNT = 1
	private const val EXPORT_PARTS = 3
	private const val EXPORT_PART_INDEX = 4

	private const val ACCOUNT_SECRET = 1
	private const val ACCOUNT_NAME = 2
	private const val ACCOUNT_ISSUER = 3
	private const val ACCOUNT_ALGORITHM = 4
	private const val ACCOUNT_DIGITS = 5
	private const val ACCOUNT_TYPE = 6
	private const val ACCOUNT_COUNTER = 7

	private const val EIGHT_DIGITS = 2L
	private const val TYPE_HOTP = 1L

	private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

	private val algorithms = mapOf(
		2L to "SHA256",
		3L to "SHA512",
		4L to "MD5"
	)

	fun parse(s: String): OtpExport? {
		val text = s.trim()
		if (!text.startsWith(PREFIX, ignoreCase = true)) {
			return null
		}
		val data = text.toUri().getQueryParameter("data") ?: return null
		val export = try {
			// An unescaped plus is read as a space.
			readMessage(Base64.decode(data.replace(' ', '+'), Base64.DEFAULT))
		} catch (_: IllegalArgumentException) {
			null
		} ?: return null
		val accounts = export.filter { it.number == EXPORT_ACCOUNT }.map {
			parseAccount(it.bytes ?: return null) ?: return null
		}
		if (accounts.isEmpty()) {
			return null
		}
		return OtpExport(
			accounts,
			part = export.numberOf(EXPORT_PART_INDEX).toInt() + 1,
			parts = export.numberOf(EXPORT_PARTS).toInt()
		)
	}

	private fun parseAccount(bytes: ByteArray): OtpAccount? {
		val account = readMessage(bytes) ?: return null
		return OtpAccount(
			name = account.textOf(ACCOUNT_NAME),
			issuer = account.textOf(ACCOUNT_ISSUER),
			secret = account.bytesOf(ACCOUNT_SECRET)?.toBase32() ?: return null,
			type = if (account.numberOf(ACCOUNT_TYPE) == TYPE_HOTP) {
				OtpAccount.HOTP
			} else {
				OtpAccount.TOTP
			},
			algorithm = algorithms[account.numberOf(ACCOUNT_ALGORITHM)]
				?: OtpAccount.DEFAULT_ALGORITHM,
			digits = if (account.numberOf(ACCOUNT_DIGITS) == EIGHT_DIGITS) {
				8
			} else {
				OtpAccount.DEFAULT_DIGITS
			},
			counter = account.numberOf(ACCOUNT_COUNTER)
		)
	}

	// Either has a value or bytes. What's zero or empty is left out.
	private class Field(
		val number: Int,
		val value: Long,
		val bytes: ByteArray? = null
	)

	private fun List<Field>.numberOf(number: Int): Long =
		lastOrNull { it.number == number }?.value ?: 0L

	private fun List<Field>.bytesOf(number: Int): ByteArray? =
		lastOrNull { it.number == number }?.bytes

	private fun List<Field>.textOf(number: Int): String =
		bytesOf(number)?.let { String(it) } ?: ""

	private fun readMessage(bytes: ByteArray): List<Field>? {
		val fields = mutableListOf<Field>()
		var pos = 0

		fun readVarint(): Long? {
			var value = 0L
			for (shift in 0..63 step 7) {
				val byte = bytes.getOrNull(pos++)?.toLong() ?: return null
				value = value or ((byte and 0x7f) shl shift)
				if (byte and 0x80 == 0L) {
					return value
				}
			}
			return null
		}

		while (pos < bytes.size) {
			val tag = readVarint() ?: return null
			val number = (tag ushr 3).toInt()
			val wireType = (tag and 7).toInt()
			if (wireType == 0) {
				fields.add(Field(number, readVarint() ?: return null))
				continue
			}
			val length = when (wireType) {
				1 -> 8L
				2 -> readVarint() ?: return null
				5 -> 4L
				else -> return null
			}
			if (length < 0 || length > bytes.size - pos) {
				return null
			}
			val end = pos + length.toInt()
			fields.add(Field(number, 0L, bytes.copyOfRange(pos, end)))
			pos = end
		}
		return fields
	}

	// How secrets are entered in an authenticator app.
	private fun ByteArray.toBase32(): String {
		val bits = joinToString("") {
			(it.toInt() and 0xff).toString(2).padStart(8, '0')
		}
		return bits.chunked(5).joinToString("") {
			BASE32[it.padEnd(5, '0').toInt(2)].toString()
		}
	}
}
