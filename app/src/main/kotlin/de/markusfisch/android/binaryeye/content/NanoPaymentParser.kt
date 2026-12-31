package de.markusfisch.android.binaryeye.content

import java.math.BigDecimal

data class NanoPayment(
	val name: String?,
	val address: String,
	// In XNO, converted from the raw units of the link.
	val amount: String?,
	val message: String?
)

/** Parses "nano:" payment links of the Nano (XNO) currency. The checksum
 * of the address isn't verified, wallets do that. */
object NanoPaymentParser {
	const val CURRENCY = "XNO"

	internal const val SCHEME = "nano:"
	private const val AMOUNT = "amount"
	private const val LABEL = "label"
	private const val MESSAGE = "message"

	// One XNO is 10^30 raw, the unit amounts are given in.
	private const val RAW_DECIMALS = 30

	private val uniqueNames = setOf(AMOUNT, LABEL, MESSAGE)

	// "nano_" (or the older "xrb_"), then 60 characters of the Base32
	// alphabet Nano uses, which has no 0, 2, l and v.
	private val addressRegex = Regex(
		"(nano|xrb)_[13][13456789abcdefghijkmnopqrstuwxyz]{59}"
	)

	// The largest amount that exists, 2^128 - 1 raw, has 39 digits.
	private val rawRegex = Regex("[0-9]{1,39}")

	fun parse(s: String): NanoPayment? {
		val text = s.trim()
		if (!text.startsWith(SCHEME, ignoreCase = true)) {
			return null
		}
		// QR codes are often in upper case to fit more characters.
		val address = text.substring(SCHEME.length)
			.substringBefore('?')
			.lowercase()
		if (!address.matches(addressRegex)) {
			return null
		}
		val fields = parseQuery(text) ?: return null
		return NanoPayment(
			name = fields[LABEL],
			address = address,
			amount = fields[AMOUNT]?.let { rawToXno(it) },
			message = fields[MESSAGE]
		)
	}

	/** Returns null if a parameter is repeated that must be unique. */
	internal fun parseQuery(link: String): Map<String, String>? =
		parseLinkQuery(link) { key -> key.takeIf { it in uniqueNames } }

	internal fun rawToXno(raw: String): String? = raw.takeIf {
		it.matches(rawRegex)
	}?.let {
		BigDecimal(it).movePointLeft(RAW_DECIMALS)
			.stripTrailingZeros()
			.toPlainString()
	}
}
