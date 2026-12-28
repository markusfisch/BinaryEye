package de.markusfisch.android.binaryeye.content

import java.math.BigDecimal

data class AustrianReceipt(
	val registerId: String,
	val number: String,
	val time: String,
	val standard: BigDecimal,
	// There are two reduced rates.
	val reduced: List<BigDecimal>,
	val untaxed: BigDecimal,
	// For the few places with another standard rate and for basic food.
	val special: BigDecimal,
	val type: String?
) {
	val total: BigDecimal
		get() = standard + reduced.reduce(BigDecimal::add) + untaxed + special
}

/** Parses the code on Austrian receipts, as in the annex of the RKSV. The
 * signature isn't verified. */
object AustrianReceiptParser {
	private const val SEPARATOR = '_'
	private const val FIELDS = 14
	private const val FIRST_AMOUNT = 5
	private const val AMOUNTS = 5
	private const val COUNTER = 10

	private val prefixRegex = Regex("^_R[0-9]+-[A-Z]{2}[0-9]+_")
	private val amountRegex = Regex("-?[0-9]+,[0-9]{2}")

	// These receipts have a mark instead of the encrypted counter.
	private val types = mapOf(
		"U1RP" to "Stornobeleg",
		"VFJB" to "Trainingsbeleg"
	)

	fun parse(s: String): AustrianReceipt? {
		val text = s.trim()
		if (!prefixRegex.containsMatchIn(text)) {
			return null
		}
		// The first field is empty because there's a leading separator.
		val fields = text.split(SEPARATOR)
		if (fields.size != FIELDS) {
			return null
		}
		val (_, _, registerId, number, time) = fields
		val amounts = fields.subList(FIRST_AMOUNT, FIRST_AMOUNT + AMOUNTS)
			.filter { it.matches(amountRegex) }
			.map { BigDecimal(it.replace(',', '.')) }
		if (amounts.size != AMOUNTS) {
			return null
		}
		return AustrianReceipt(
			registerId = registerId,
			number = number,
			time = time,
			standard = amounts[0],
			reduced = amounts.subList(1, 3),
			untaxed = amounts[3],
			special = amounts[4],
			type = types[fields[COUNTER]]
		)
	}
}
