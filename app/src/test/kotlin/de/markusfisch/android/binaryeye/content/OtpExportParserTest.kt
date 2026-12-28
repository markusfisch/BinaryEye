package de.markusfisch.android.binaryeye.content

import android.content.Context
import android.net.Uri
import android.util.Base64
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.otpauth.OtpExportAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val PREFIX = "otpauth-migration://offline?data="
private const val ISSUER = "Example"
private const val NAME = "alice@example.com"
private const val BOB = "Example:bob"

// From the test vectors in RFC 4648.
private const val SECRET = "foobar"
private const val SECRET_BASE32 = "MZXW6YTBOI"
private const val SHORT_SECRET = "fo"
private const val SHORT_SECRET_BASE32 = "MZXQ"

@RunWith(RobolectricTestRunner::class)
class OtpExportParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	private val alice = bytes(1, SECRET) + bytes(2, NAME) + bytes(3, ISSUER) +
			number(4, 1) + number(5, 1) + number(6, 2)
	private val bob = bytes(1, SHORT_SECRET) + bytes(2, BOB) +
			bytes(3, ISSUER) + number(4, 3) + number(5, 2) + number(6, 1) +
			number(7, 300)
	private val export = bytes(1, alice) + bytes(1, bob) + number(2, 1) +
			number(3, 2) + number(4, 1) + number(5, 123456789)
	private val parsedAlice = OtpAccount(
		NAME, ISSUER, SECRET_BASE32,
		OtpAccount.TOTP,
		OtpAccount.DEFAULT_ALGORITHM,
		OtpAccount.DEFAULT_DIGITS,
		0L
	)

	@Test
	fun parsesExport() {
		val expected = OtpExport(
			listOf(
				parsedAlice,
				OtpAccount(
					BOB, ISSUER, SHORT_SECRET_BASE32,
					OtpAccount.HOTP, "SHA512", 8, 300L
				)
			),
			part = 2,
			parts = 2
		)
		assertEquals(expected, OtpExportParser.parse(uri(export)))
		// Without escaping.
		assertEquals(expected, OtpExportParser.parse(PREFIX + base64(export)))
	}

	@Test
	fun parsesUnescapedPlus() {
		// Has a plus in Base64.
		val name = "~~~>>>"
		val data = bytes(1, bytes(1, SECRET) + bytes(2, name))
		val text = PREFIX + base64(data)
		assertEquals(true, '+' in text)
		assertEquals(
			name,
			OtpExportParser.parse(text)?.accounts?.first()?.name
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(OtpExportParser.parse(""))
		assertNull(OtpExportParser.parse("otpauth://totp/A?secret=ABC"))
		assertNull(OtpExportParser.parse(PREFIX))
		assertNull(OtpExportParser.parse("$PREFIX***"))
		assertNull(OtpExportParser.parse(uri(number(2, 1))))
		for (size in 1 until bytes(1, alice).size) {
			assertNull(
				OtpExportParser.parse(uri(bytes(1, alice).copyOf(size)))
			)
		}
	}

	@Test
	fun showsAccountsAndNeverSearches() {
		val text = uri(export)
		val bytes = text.toByteArray()
		val parsed = parseData(context, text, bytes, "QRCode")
		val account = "$ISSUER: $NAME"

		assertEquals(ParsedContentType.OTP_EXPORT, parsed.type)
		assertEquals(
			listOf(
				R.string.otp_export_part to "2 / 2",
				R.string.otp_account to account,
				R.string.otp_secret to SECRET_BASE32,
				R.string.otp_account to BOB,
				R.string.otp_secret to SHORT_SECRET_BASE32,
				R.string.entry_type to OtpAccount.HOTP,
				R.string.otp_counter to "300",
				R.string.otp_algorithm to "SHA512",
				R.string.otp_digits to "8"
			),
			parsed.fields.map { it.key to it.value }
		)
		assertEquals("$account, $BOB", parsed.getContentPreview(text, bytes))
		assertSame(OtpExportAction, ActionRegistry.getAction(bytes))
	}

	private fun uri(bytes: ByteArray) = PREFIX + Uri.encode(base64(bytes))

	private fun base64(bytes: ByteArray) =
		Base64.encodeToString(bytes, Base64.NO_WRAP)

	private fun number(field: Int, value: Int) =
		varint(field shl 3) + varint(value)

	private fun bytes(field: Int, value: ByteArray) =
		varint(field shl 3 or 2) + varint(value.size) + value

	private fun bytes(field: Int, value: String) =
		bytes(field, value.toByteArray())

	private fun varint(value: Int): ByteArray = if (value < 0x80) {
		byteArrayOf(value.toByte())
	} else {
		byteArrayOf((value and 0x7f or 0x80).toByte()) + varint(value ushr 7)
	}
}
