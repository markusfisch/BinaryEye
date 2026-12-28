package de.markusfisch.android.binaryeye.content

internal const val PZN = "PZN"

data class PharmacyProduct(
	val pzn: String,
	val expiry: String?,
	val batch: String?,
	val serial: String?,
	val productionDate: String?,
	val gtins: List<String>
)

/** Parses the Data Matrix code on packs from German pharmacies, as in the
 * PPN Code Specification for Retail Packaging by IFA. There are packs with
 * a GS1 code too, see Gs1MedicationParser. */
object PharmacyProductParser {
	private const val GROUP_SEPARATOR = '\u001d'
	private const val PRODUCT = "9N"
	private const val BATCH = "1T"
	private const val EXPIRY = "D"
	private const val SERIAL = "S"
	private const val PRODUCTION_DATE = "16D"
	private const val GTIN = "8P"

	// The envelope of ISO/IEC 15434 with data identifiers.
	private val envelopeRegex = Regex(
		"^\\[\\)>\u001e06\u001d(.*?)\u001e?\u0004?$",
		RegexOption.DOT_MATCHES_ALL
	)
	private val identifierRegex = Regex("^([0-9]*[A-Z])(.+)$")

	// "11" is for a PZN, which is the only number in use.
	private val productRegex = Regex("(11([0-9]{8}))([0-9]{2})")
	private val dateRegex = Regex("([0-9]{4})([0-9]{2})([0-9]{2})")

	fun parse(s: String): PharmacyProduct? = parse(s, currentYear())

	internal fun parse(s: String, currentYear: Int): PharmacyProduct? {
		val data = envelopeRegex.find(s.trimEnd('\r', '\n'))
			?.groupValues?.get(1) ?: return null
		val fields = data.split(GROUP_SEPARATOR).mapNotNull { field ->
			identifierRegex.find(field)?.destructured?.let { (id, value) ->
				id to value
			}
		}

		fun valueOf(id: String) = fields.find { it.first == id }?.second

		val (product, pzn, checkDigits) = productRegex.matchEntire(
			valueOf(PRODUCT) ?: return null
		)?.destructured ?: return null
		if (checkDigitsOf(product) != checkDigits.toInt()) {
			return null
		}
		return PharmacyProduct(
			pzn = pzn,
			expiry = valueOf(EXPIRY)?.let {
				formatGs1Date(it, currentYear) ?: it
			},
			batch = valueOf(BATCH),
			serial = valueOf(SERIAL),
			productionDate = valueOf(PRODUCTION_DATE)
				?.replace(dateRegex, "$1-$2-$3"),
			gtins = fields.filter { it.first == GTIN }.map { it.second }
		)
	}

	private fun checkDigitsOf(product: String) = product
		.mapIndexed { index, c -> c.code * (index + 2) }
		.sum() % 97
}
