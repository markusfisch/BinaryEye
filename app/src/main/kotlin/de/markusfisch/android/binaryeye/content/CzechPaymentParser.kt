package de.markusfisch.android.binaryeye.content

import android.net.Uri

data class CzechPayment(
	val name: String?,
	val iban: String,
	val bic: String?,
	val otherAccounts: List<String>,
	val amount: String?,
	val currency: String?,
	val dueDate: String?,
	val reference: String?,
	val message: String?,
	// Numbers payments have in the Czech Republic, by their names.
	val symbols: Map<String, String>
)

/** Parses Short Payment Descriptors, known as "QR Platba". */
object CzechPaymentParser {
	const val VARIABLE_SYMBOL = "Variabilní symbol"

	private const val SEPARATOR = '*'
	private const val BIC_SEPARATOR = '+'
	private val headerRegex = Regex("^SPD\\*[0-9]+\\.[0-9]+\\*")
	private val ibanRegex = Regex("[A-Z]{2}[0-9]{2}[0-9A-Z]{11,30}")
	private val amountRegex = Regex("[0-9]+(\\.[0-9]{0,2})?")

	private val symbolNames = mapOf(
		"X-VS" to VARIABLE_SYMBOL,
		"X-SS" to "Specifický symbol",
		"X-KS" to "Konstantní symbol"
	)

	fun parse(s: String): CzechPayment? {
		val text = s.trim()
		val header = headerRegex.find(text)?.value ?: return null
		val fields = text.substring(header.length)
			.split(SEPARATOR)
			.associate {
				it.substringBefore(':') to
						Uri.decode(it.substringAfter(':', "")).trim()
			}
			.filterValues { it.isNotEmpty() }
		val account = fields["ACC"] ?: return null
		val iban = account.substringBefore(BIC_SEPARATOR)
		if (!iban.matches(ibanRegex)) {
			return null
		}
		return CzechPayment(
			name = fields["RN"],
			iban = iban,
			bic = account.substringAfter(BIC_SEPARATOR, "")
				.ifEmpty { null },
			otherAccounts = fields["ALT-ACC"]?.split(',').orEmpty(),
			amount = fields["AM"]?.takeIf { it.matches(amountRegex) },
			currency = fields["CC"],
			dueDate = fields["DT"],
			reference = fields["RF"],
			message = fields["MSG"],
			symbols = symbolNames.mapNotNull { (key, name) ->
				fields[key]?.let { name to it }
			}.toMap()
		)
	}
}
