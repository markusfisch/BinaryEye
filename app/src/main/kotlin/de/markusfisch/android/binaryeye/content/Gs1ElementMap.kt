package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import java.math.BigDecimal

private const val NET_WEIGHT_KG = "310"
private const val NET_WEIGHT_LB = "320"
private const val GROSS_WEIGHT_KG = "330"
private const val GROSS_WEIGHT_LB = "340"

// The amount may come with the number of its currency.
private const val AMOUNT = "390"
private const val AMOUNT_WITH_CURRENCY = "391"
private const val PRICE = "392"
private const val PRICE_WITH_CURRENCY = "393"
private const val CURRENCY_LENGTH = 3

private val dates = mapOf(
	GS1_PRODUCTION_DATE to R.string.gs1_production_date,
	GS1_DUE_DATE to R.string.gs1_due_date,
	GS1_PACKAGING_DATE to R.string.gs1_packaging_date,
	GS1_BEST_BEFORE to R.string.gs1_best_before,
	GS1_SELL_BY to R.string.gs1_sell_by,
	GS1_EXPIRY to R.string.gs1_expiry
)

private val labels = dates + mapOf(
	GS1_SSCC to R.string.gs1_sscc,
	GS1_GTIN to R.string.gs1_gtin,
	GS1_CONTENT to R.string.gs1_content,
	GS1_BATCH to R.string.gs1_batch,
	GS1_SERIAL to R.string.gs1_serial,
	GS1_COUNT to R.string.gs1_count,
	GS1_CONTENT_COUNT to R.string.gs1_count,
	GS1_PRODUCT_URL to R.string.parsed_type_url
)

// For AIs that have the number of decimals at the end.
private val decimalLabels = mapOf(
	NET_WEIGHT_KG to R.string.gs1_net_weight,
	NET_WEIGHT_LB to R.string.gs1_net_weight,
	GROSS_WEIGHT_KG to R.string.gs1_gross_weight,
	GROSS_WEIGHT_LB to R.string.gs1_gross_weight,
	AMOUNT to R.string.epc_amount,
	AMOUNT_WITH_CURRENCY to R.string.epc_amount,
	PRICE to R.string.gs1_price,
	PRICE_WITH_CURRENCY to R.string.gs1_price
)

private val units = mapOf(
	"kg" to setOf(NET_WEIGHT_KG, GROSS_WEIGHT_KG),
	"m" to setOf("311", "312", "313", "331", "332", "333"),
	"m²" to setOf("314", "334"),
	"l" to setOf("315", "335"),
	"m³" to setOf("316", "336"),
	"kg/m²" to setOf("337"),
	"lb" to setOf(NET_WEIGHT_LB, GROSS_WEIGHT_LB),
	"in" to setOf("321", "324", "327", "341", "344", "347"),
	"ft" to setOf("322", "325", "328", "342", "345", "348"),
	"yd" to setOf("323", "326", "329", "343", "346", "349"),
	"in²" to setOf("350", "353"),
	"ft²" to setOf("351", "354"),
	"yd²" to setOf("352", "355"),
	"oz t" to setOf("356"),
	"fl oz" to setOf("357"),
	"qt" to setOf("360", "362"),
	"gal" to setOf("361", "363"),
	"in³" to setOf("364", "367"),
	"ft³" to setOf("365", "368"),
	"yd³" to setOf("366", "369")
).flatMap { (unit, ais) -> ais.map { it to unit } }.toMap()

// Elements without a name of their own are listed with their AI.
internal fun Gs1Element.toField(currentYear: Int = currentYear()): ParsedField {
	val group = ai.dropLast(1)
	return ParsedField(
		labels[ai] ?: decimalLabels[group] ?: "AI $ai",
		when {
			ai in dates -> formatGs1Date(value, currentYear) ?: value
			group == AMOUNT || group == PRICE -> withDecimals(value)
			group == AMOUNT_WITH_CURRENCY || group == PRICE_WITH_CURRENCY ->
				withDecimals(value.drop(CURRENCY_LENGTH)) + " " +
						currencyCode(value.take(CURRENCY_LENGTH))

			else -> units[group]?.let { "${withDecimals(value)} $it" } ?: value
		}
	)
}

private fun Gs1Element.withDecimals(digits: String) = BigDecimal(digits)
	.movePointLeft(ai.last() - '0')
	.toPlainString()
