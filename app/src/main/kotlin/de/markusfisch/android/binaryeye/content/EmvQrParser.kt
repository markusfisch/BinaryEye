package de.markusfisch.android.binaryeye.content

import android.os.Build
import java.util.Currency
import java.util.Locale

data class EmvPayment(
	val name: String?,
	val city: String?,
	val country: String?,
	val amount: String?,
	val currency: String,
	val accounts: List<String>,
	val billNumber: String?,
	val reference: String?,
	val purpose: String?,
	val validChecksum: Boolean
)

// Payment codes merchants present, as in the EMV QR Code Specification for
// Payment Systems. Pix, PromptPay, DuitNow, etc. are based on it.
object EmvQrParser {
	private const val ID_LENGTH = 2
	private const val HEADER_LENGTH = ID_LENGTH + 2

	private const val PAYLOAD_FORMAT = "00"
	private const val PAYLOAD_VERSION = "01"
	private const val CURRENCY = "53"
	private const val AMOUNT = "54"
	private const val COUNTRY = "58"
	private const val NAME = "59"
	private const val CITY = "60"
	private const val ADDITIONAL_DATA = "62"
	private const val CHECKSUM = "63"
	private val PLAIN_ACCOUNTS = 2..25
	private val ACCOUNT_TEMPLATES = 26..51

	// Within ADDITIONAL_DATA.
	private const val BILL_NUMBER = "01"
	private const val REFERENCE = "05"
	private const val PURPOSE = "08"

	// Tells the payment app to ask for the value.
	private const val PLACEHOLDER = "***"

	private val CHECKSUM_REGEX = Regex("[0-9A-Fa-f]{4}")

	fun parse(s: String): EmvPayment? {
		val text = s.trim()
		// Checked first because this is invoked for every content.
		if (!text.startsWith(PAYLOAD_FORMAT)) {
			return null
		}
		val root = parseObjects(text) ?: return null
		val checksum = root[CHECKSUM] ?: return null
		if (root[PAYLOAD_FORMAT] != PAYLOAD_VERSION ||
			root.keys.last() != CHECKSUM ||
			!checksum.matches(CHECKSUM_REGEX)
		) {
			return null
		}
		val accounts = root.mapNotNull { (id, value) ->
			when (id.toInt()) {
				in PLAIN_ACCOUNTS -> value
				in ACCOUNT_TEMPLATES -> parseObjects(value)
					?.values?.joinToString("\n") ?: value

				else -> null
			}
		}
		if (accounts.isEmpty()) {
			return null
		}
		val country = root[COUNTRY] ?: return null
		val additional = root[ADDITIONAL_DATA]?.let { parseObjects(it) }.orEmpty()
		return EmvPayment(
			name = root[NAME],
			city = root[CITY],
			country = country,
			amount = root[AMOUNT],
			currency = currencyCode(root[CURRENCY] ?: return null, country),
			accounts = accounts,
			billNumber = additional.valueOf(BILL_NUMBER),
			reference = additional.valueOf(REFERENCE),
			purpose = additional.valueOf(PURPOSE),
			validChecksum = checksum.toInt(16) == crc16(
				text.dropLast(checksum.length).toByteArray()
			)
		)
	}

	// Every object is an ID, the number of characters and the value.
	private fun parseObjects(s: String): Map<String, String>? {
		val objects = linkedMapOf<String, String>()
		var pos = 0
		while (pos < s.length) {
			val start = pos + HEADER_LENGTH
			if (start > s.length) {
				return null
			}
			val header = s.substring(pos, start)
			if (!header.all { it in '0'..'9' }) {
				return null
			}
			val end = start + header.substring(ID_LENGTH).toInt()
			if (end > s.length) {
				return null
			}
			val id = header.substring(0, ID_LENGTH)
			if (objects.put(id, s.substring(start, end)) != null) {
				return null
			}
			pos = end
		}
		return objects
	}

	private fun Map<String, String>.valueOf(id: String) = get(id)?.takeIf {
		it != PLACEHOLDER
	}

	private fun currencyCode(number: String, country: String): String {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
			return number
		}
		val numericCode = number.toIntOrNull()?.takeIf { it > 0 }
		val currencies = Currency.getAvailableCurrencies().filter {
			it.numericCode == numericCode
		}
		// A currency may share its number with the one it replaced.
		val currency = currencies.singleOrNull() ?: currencies.find {
			it == currencyOf(country)
		}
		return currency?.currencyCode ?: number
	}

	private fun currencyOf(country: String): Currency? = try {
		Currency.getInstance(Locale("", country))
	} catch (_: IllegalArgumentException) {
		null
	}

	// CRC-16 with polynomial x^16 + x^12 + x^5 + 1.
	internal fun crc16(data: ByteArray): Int {
		var crc = 0xffff
		for (byte in data) {
			crc = crc xor ((byte.toInt() and 0xff) shl 8)
			repeat(8) {
				crc = crc shl 1
				if (crc and 0x10000 != 0) {
					crc = crc xor 0x11021
				}
			}
		}
		return crc
	}
}
