package de.markusfisch.android.binaryeye.content

data class BitcoinPayment(
	val name: String?,
	val address: String?,
	val amount: String?,
	val message: String?,
	// Other ways to pay, by their names.
	val alternatives: Map<String, String>
)

/** Parses "bitcoin:" links, as in BIP 21 and BIP 321. The checksum of the
 * address isn't verified, wallets do that. */
object BitcoinPaymentParser {
	const val CURRENCY = "BTC"
	const val LIGHTNING = "Lightning"

	private const val PREFIX = "bitcoin:"
	private val addressRegex = Regex("[0-9A-Za-z]{25,90}")
	private val amountRegex = Regex("[0-9]+(\\.[0-9]*)?|\\.[0-9]+")

	private val alternativeNames = mapOf(
		"lightning" to LIGHTNING,
		"lno" to "Lightning (BOLT 12)",
		"sp" to "Silent Payments"
	)

	fun parse(s: String): BitcoinPayment? {
		val text = s.trim()
		if (!text.startsWith(PREFIX, ignoreCase = true)) {
			return null
		}
		val address = text.substring(PREFIX.length).substringBefore('?')
		if (address.isNotEmpty() && !address.matches(addressRegex)) {
			return null
		}
		val fields = parseLinkQuery(text)
		val alternatives = alternativeNames.mapNotNull { (key, name) ->
			fields[key]?.let { name to it }
		}.toMap()
		if (address.isEmpty() && alternatives.isEmpty()) {
			return null
		}
		return BitcoinPayment(
			name = fields["label"],
			address = address.ifEmpty { null },
			amount = fields["amount"]?.takeIf { it.matches(amountRegex) },
			message = fields["message"],
			alternatives = alternatives
		)
	}
}
