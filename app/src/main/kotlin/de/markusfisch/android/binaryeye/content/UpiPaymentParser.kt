package de.markusfisch.android.binaryeye.content

data class UpiPayment(
	val name: String?,
	val address: String,
	val amount: String?,
	val currency: String?,
	val note: String?,
	val reference: String?,
	val url: String?
)

/** Parses payment links of the Unified Payments Interface in India, as in
 * the UPI Linking Specifications by NPCI. */
object UpiPaymentParser {
	internal const val SCHEME = "upi:"
	private const val PREFIX = "$SCHEME//pay?"

	// The only supported one.
	private const val DEFAULT_CURRENCY = "INR"

	private val addressRegex = Regex("[^@\\s]+@[^@\\s]+")
	private val amountRegex = Regex("[0-9]+(\\.[0-9]*)?")

	fun parse(s: String): UpiPayment? {
		val text = s.trim()
		if (!text.startsWith(PREFIX, ignoreCase = true)) {
			return null
		}
		val fields = parseLinkQuery(text) ?: return null
		val amount = fields["am"]?.takeIf { it.matches(amountRegex) }
		return UpiPayment(
			name = fields["pn"],
			address = fields["pa"]?.takeIf { it.matches(addressRegex) }
				?: return null,
			amount = amount,
			currency = amount?.let { fields["cu"] ?: DEFAULT_CURRENCY },
			note = fields["tn"],
			reference = fields["tr"],
			url = fields["url"]
		)
	}
}
