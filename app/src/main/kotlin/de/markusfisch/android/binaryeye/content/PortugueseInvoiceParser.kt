package de.markusfisch.android.binaryeye.content

import java.math.BigDecimal

data class PortugueseInvoice(
	val type: String,
	val cancelled: Boolean,
	val number: String,
	val uniqueCode: String?,
	val date: String,
	val issuer: String,
	// Null if the customer is an unknown consumer.
	val customer: String?,
	val total: BigDecimal,
	val taxes: BigDecimal,
	// Turnovers include the tax like on other receipts.
	val standard: BigDecimal,
	val intermediate: BigDecimal,
	val reduced: BigDecimal,
	val untaxed: BigDecimal,
	val information: String?
)

/** Parses the code on Portuguese invoices, as in the technical
 * specification by the Autoridade Tributária e Aduaneira, version 1.1. */
object PortugueseInvoiceParser {
	private const val PREFIX = "A:"
	private const val SEPARATOR = '*'
	private const val CANCELLED = "A"
	private const val UNKNOWN_CONSUMER = "999999990"

	// The mainland, the Azores and Madeira, or another country.
	private val regions = listOf("I", "J", "K")

	private val issuerRegex = Regex("[0-9]{9}")
	private val dateRegex = Regex("[0-9]{8}")
	private val amountRegex = Regex("-?[0-9]+\\.[0-9]{2}")

	private val types = mapOf(
		"FT" to "Fatura",
		"FS" to "Fatura simplificada",
		"FR" to "Fatura-recibo",
		"ND" to "Nota de débito",
		"NC" to "Nota de crédito",
		"PF" to "Fatura pró-forma",
		"GT" to "Guia de transporte",
		"GR" to "Guia de remessa",
		"RC" to "Recibo"
	)

	fun parse(s: String): PortugueseInvoice? {
		val text = s.trim()
		if (!text.startsWith(PREFIX)) {
			return null
		}
		val fields = text.split(SEPARATOR).associate {
			it.substringBefore(':') to it.substringAfter(':', "").trim()
		}

		fun amount(key: String) = fields[key]
			?.takeIf { it.matches(amountRegex) }
			?.let { BigDecimal(it) }

		fun sum(vararg numbers: Int) = regions
			.flatMap { region -> numbers.map { amount("$region$it") } }
			.fold(BigDecimal.ZERO) { sum, it -> sum + (it ?: BigDecimal.ZERO) }

		val type = fields["D"] ?: return null
		return PortugueseInvoice(
			type = types[type] ?: type,
			cancelled = fields["E"] == CANCELLED,
			number = fields["G"] ?: return null,
			uniqueCode = fields["H"],
			date = fields["F"]?.takeIf { it.matches(dateRegex) }
				?: return null,
			issuer = fields["A"]?.takeIf { it.matches(issuerRegex) }
				?: return null,
			customer = fields["B"]?.takeIf { it != UNKNOWN_CONSUMER },
			total = amount("O") ?: return null,
			taxes = amount("N") ?: return null,
			standard = sum(7, 8),
			intermediate = sum(5, 6),
			reduced = sum(3, 4),
			// Including what has no tax on the invoice for other reasons.
			untaxed = sum(2) + (amount("L") ?: BigDecimal.ZERO),
			information = fields["S"]
		)
	}
}
