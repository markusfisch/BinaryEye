package de.markusfisch.android.binaryeye.content

data class SwissQrBill(
	val iban: String,
	val payee: QrBillParty,
	val amount: String,
	val currency: String,
	val debtor: QrBillParty?,
	val reference: String,
	val message: String,
	val information: List<String>
)

data class QrBillParty(val name: String, val address: String)

/** Parses the payment part of Swiss QR-bills, as in the Swiss
 * Implementation Guidelines for the QR-bill by SIX. */
object SwissQrBillParser {
	private const val TYPE = "SPC"
	private const val CODING = "1"
	private const val TRAILER = "EPD"

	// The guidelines only have structured addresses now, but there are
	// still bills with the address in two lines.
	private const val STRUCTURED = "S"

	// Lines of the code. The ones for an ultimate creditor in between
	// are reserved for future use.
	private const val LINE_TYPE = 0
	private const val LINE_VERSION = 1
	private const val LINE_CODING = 2
	private const val LINE_IBAN = 3
	private const val LINE_PAYEE = 4
	private const val LINE_AMOUNT = 18
	private const val LINE_CURRENCY = 19
	private const val LINE_DEBTOR = 20
	private const val LINE_REFERENCE = 28
	private const val LINE_MESSAGE = 29
	private const val LINE_TRAILER = 30

	private val versionRegex = Regex("02[0-9]{2}")
	private val ibanRegex = Regex("(CH|LI)[0-9]{7}[0-9A-Z]{12}")
	private val amountRegex = Regex("([0-9]{1,9}(\\.[0-9]{1,2})?)?")
	private val currencies = setOf("CHF", "EUR")

	fun parse(s: String): SwissQrBill? {
		// Checked first because this is invoked for every content.
		if (!s.startsWith(TYPE)) {
			return null
		}
		val lines = splitLines(s)?.map { it.trim() } ?: return null
		if (lines.size <= LINE_TRAILER ||
			lines[LINE_TYPE] != TYPE ||
			!lines[LINE_VERSION].matches(versionRegex) ||
			lines[LINE_CODING] != CODING ||
			lines[LINE_TRAILER] != TRAILER
		) {
			return null
		}
		return SwissQrBill(
			iban = lines[LINE_IBAN].takeIf { it.matches(ibanRegex) }
				?: return null,
			payee = lines.partyAt(LINE_PAYEE) ?: return null,
			amount = lines[LINE_AMOUNT].takeIf { it.matches(amountRegex) }
				?: return null,
			currency = lines[LINE_CURRENCY].takeIf { it in currencies }
				?: return null,
			debtor = lines.partyAt(LINE_DEBTOR),
			reference = lines[LINE_REFERENCE],
			message = lines[LINE_MESSAGE],
			// For accounting and other ways to pay, like eBill.
			information = lines.drop(LINE_TRAILER + 1).filter { it.isNotEmpty() }
		)
	}

	private fun List<String>.partyAt(line: Int): QrBillParty? {
		val (type, name, first, second, postalCode) = drop(line)
		val (city, country) = drop(line + 5)
		if (name.isEmpty()) {
			return null
		}
		val address = if (type == STRUCTURED) {
			listOf("$first $second", "$postalCode $city", country)
		} else {
			listOf(first, second, country)
		}
		return QrBillParty(
			name,
			address.map { it.trim() }
				.filter { it.isNotEmpty() }
				.joinToString("\n")
		)
	}
}
