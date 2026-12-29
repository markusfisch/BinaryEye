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

	internal const val SCHEME = "bitcoin:"
	private const val AMOUNT = "amount"
	private const val LABEL = "label"
	private const val MESSAGE = "message"
	private const val PROOF_OF_PAYMENT = "pop"

	// Marks parameters a wallet has to understand.
	private const val REQUIRED = "req-"

	// BIP 321 allows to repeat all others, for example to give more than
	// one address.
	private val uniqueNames = setOf(AMOUNT, LABEL, MESSAGE, PROOF_OF_PAYMENT)

	private val addressRegex = Regex("[0-9A-Za-z]{25,90}")
	private val amountRegex = Regex("[0-9]+(\\.[0-9]*)?|\\.[0-9]+")

	private val alternativeNames = mapOf(
		"lightning" to LIGHTNING,
		"lno" to "Lightning (BOLT 12)",
		"sp" to "Silent Payments"
	)

	fun parse(s: String): BitcoinPayment? {
		val text = s.trim()
		if (!text.startsWith(SCHEME, ignoreCase = true)) {
			return null
		}
		val address = text.substring(SCHEME.length).substringBefore('?')
		if (address.isNotEmpty() && !address.matches(addressRegex)) {
			return null
		}
		val fields = parseQuery(text) ?: return null
		val alternatives = alternativeNames.mapNotNull { (key, name) ->
			fields[key]?.let { name to it }
		}.toMap()
		if (address.isEmpty() && alternatives.isEmpty()) {
			return null
		}
		return BitcoinPayment(
			name = fields[LABEL],
			address = address.ifEmpty { null },
			amount = fields[AMOUNT]?.takeIf { it.matches(amountRegex) },
			message = fields[MESSAGE],
			alternatives = alternatives
		)
	}

	/** Returns null if a parameter is repeated that must be unique. */
	internal fun parseQuery(link: String): Map<String, String>? =
		parseLinkQuery(link) { key ->
			key.removePrefix(REQUIRED).takeIf { it in uniqueNames }
		}
}
