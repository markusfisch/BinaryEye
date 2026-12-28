package de.markusfisch.android.binaryeye.content

data class SerbianPayment(
	val name: String,
	val account: String,
	val amount: String?,
	val currency: String?,
	val payer: String?,
	val paymentCode: String?,
	val purpose: String?,
	val reference: String?
)

/** Parses the NBS IPS QR code for instant payments in Serbia. */
object SerbianPaymentParser {
	private const val SEPARATOR = '|'
	private const val VERSION = "01"

	// Bills, payments at the counter and in shops on the web.
	private val headerRegex = Regex("^K:(PR|PT|PK|EK)\\|")
	private val accountRegex = Regex("([0-9]{3})([0-9]{13})([0-9]{2})")
	private val amountRegex = Regex("([A-Z]{3})([0-9]+)(?:,([0-9]{0,2}))?")

	fun parse(s: String): SerbianPayment? {
		val text = s.trim()
		if (!headerRegex.containsMatchIn(text)) {
			return null
		}
		val fields = text.split(SEPARATOR)
			.associate {
				it.substringBefore(':') to it.substringAfter(':', "").trim()
			}
			.filterValues { it.isNotEmpty() }
		if (fields["V"] != VERSION) {
			return null
		}
		val account = fields["R"]?.let { accountRegex.matchEntire(it) }
			?: return null
		val amount = fields["I"]?.let { amountRegex.matchEntire(it) }
		return SerbianPayment(
			name = fields["N"] ?: return null,
			account = account.destructured.let { (bank, number, check) ->
				// It's written like this everywhere else.
				"$bank-${number.trimStart('0').ifEmpty { "0" }}-$check"
			},
			amount = amount?.destructured?.let { (_, whole, fraction) ->
				"$whole,${fraction.padEnd(2, '0')}"
			},
			currency = amount?.groupValues?.get(1),
			payer = fields["P"],
			paymentCode = fields["SF"],
			purpose = fields["S"],
			reference = fields["RO"]
		)
	}
}
