package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.actions.product.hasValidCheckDigit
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat

data class Gs1Element(val ai: String, val value: String)

/** Parses the element strings of GS1 codes, like GTIN, batch or weight.
 *
 * Scans don't tell if a code is marked as GS1, so the content must prove
 * it: all AIs must be known and have a proper value, and there must be a
 * key with a valid check digit. */
object Gs1Parser {
	// These can't contain anything but GS1 data.
	private val pureFormats = setOf(
		BarcodeFormat.DataBarExp,
		BarcodeFormat.DataBarExpStk
	).map { it.name }

	private val formats = pureFormats + setOf(
		BarcodeFormat.DataBar,
		BarcodeFormat.DataBarOmni,
		BarcodeFormat.DataBarStk,
		BarcodeFormat.DataBarLtd,
		BarcodeFormat.Code128,
		BarcodeFormat.DataMatrix,
		BarcodeFormat.QRCode
	).map { it.name }

	private val symbologyIdentifier = Regex("^](C1|e0|d2|Q3)")

	private const val CS39 = "[#\\-/0-9A-Z]"
	private const val DATE = "[0-9]{6}"
	private const val MEASURE = "[0-9]{6}"
	private const val COUNTRY = "[0-9]{3}"

	// How many digits of the value, including the check digit at the
	// end, belong to the key.
	private val keyLengths = mapOf(
		GS1_SSCC to 18,
		GS1_GTIN to 14,
		GS1_CONTENT to 14,
		"03" to 14,
		"253" to 13,
		"255" to 13,
		"402" to 17,
		"8003" to 14,
		"8006" to 14,
		"8017" to 18,
		"8018" to 18,
		"8026" to 14
	) + (410..417).associate { "$it" to 13 }

	// GS1 General Specifications, section 3.2.
	private val values: Map<String, Regex> = mutableMapOf<String, Regex>().apply {
		fun add(value: String, vararg ais: String) {
			val regex = Regex(value)
			ais.forEach { put(it, regex) }
		}

		fun add(value: String, ais: IntRange) {
			val regex = Regex(value)
			ais.forEach { put("$it", regex) }
		}

		fun digits(max: Int) = "[0-9]{1,$max}"
		fun characters(max: Int) = "$GS1_CHARACTER{1,$max}"

		keyLengths.forEach { (ai, length) -> add("[0-9]{$length}", ai) }
		add("[0-9]{13}$GS1_CHARACTER{0,17}", "253")
		add("[0-9]{13}[0-9]{0,12}", "255")
		add("0[0-9]{13}$GS1_CHARACTER{0,16}", "8003")
		add("[0-9]{18}", "8006", "8026")

		add(
			DATE,
			GS1_PRODUCTION_DATE,
			GS1_DUE_DATE,
			GS1_PACKAGING_DATE,
			GS1_BEST_BEFORE,
			GS1_SELL_BY,
			GS1_EXPIRY,
			"4326",
			"7006"
		)
		add("[0-9]{2}", "20", "7241")
		add(
			characters(20),
			GS1_BATCH, GS1_SERIAL, "22", "243", "254", "420",
			"4318", "7020", "7021", "7022", "7240", "8002", "8012"
		)
		add(characters(20), 710..717)
		add(characters(28), "235")
		add(
			characters(30),
			"240", "241", "250", "251", "400", "401", "403",
			"4308", "4319", "7002", "7023", "8004", "90"
		)
		add(digits(6), "242")
		add(digits(8), GS1_COUNT, GS1_CONTENT_COUNT)

		// The last digit is the number of decimals.
		(310..316).plus(320..337).plus(340..357).plus(360..369).forEach {
			add(MEASURE, it * 10..it * 10 + 5)
		}
		add(digits(15), 3900..3909)
		add(COUNTRY + digits(15), 3910..3919)
		add(digits(15), 3920..3929)
		add(COUNTRY + digits(15), 3930..3939)
		add("[0-9]{4}", 3940..3943)
		add(MEASURE, 3950..3955)

		add(COUNTRY + characters(9), "421")
		add(COUNTRY, "422", "424", "426")
		add("($COUNTRY){1,5}", "423", "425")
		add(characters(3), "427", "7008")

		add(characters(35), "4300", "4301", "4310", "4311", "4320")
		add(characters(70), 4302..4306)
		add(characters(70), 4312..4316)
		add("[A-Z]{2}", "4307", "4317")
		add("[0-9]{20}", "4309")
		add("[01]", 4321..4323)
		add("[0-9]{10}", "4324", "4325", "7003")
		add("[0-9]{6}-?", 4330..4333)

		add("[0-9]{13}", "7001")
		add(digits(4), "7004")
		add(characters(12), "7005")
		add("$DATE($DATE)?", "7007")
		add(characters(10), "7009", "7255")
		add(characters(2), "7010")
		add("$DATE([0-9]{4})?", "7011")
		add(COUNTRY + characters(27), 7030..7039)
		add("[0-9]$GS1_CHARACTER{3}", "7040")
		add(characters(4), "7041")
		add("$GS1_CHARACTER{2}" + characters(28), 7230..7239)
		add(characters(25), "7242", "8013", "8014", "8020")
		add("[0-9]{8}", "7250")
		add("[0-9]{12}", "7251")
		add("[0-9]", "7252")
		add(characters(40), "7253", "7254", "7259")
		add(characters(90), "7256")
		add(characters(70), "7257", "8110", "8112", GS1_PRODUCT_URL)
		add("$GS1_CHARACTER{3}", "7258")

		add("[0-9]{14}", "8001")
		add(MEASURE, "8005")
		add(characters(34), "8007")
		add("[0-9]{8}([0-9]{2}){0,2}", "8008")
		add(characters(50), "8009")
		add("$CS39{1,30}", "8010")
		add(digits(12), "8011")
		add(digits(10), "8019")
		add("[A-Za-z0-9_-]{1,90}", "8030")
		add("[0-9]{15}", "8040", "8041")
		add("[0-9]{32}", "8042")
		add("[0-9]{18}[0-9]{0,2}", "8043")
		add("[0-9]{4}", "8111")
		add(characters(90), 91..99)
	}

	fun parse(
		text: String,
		bytes: ByteArray,
		format: String
	): List<Gs1Element>? = parse(bytes.toString(Charsets.ISO_8859_1), format)
		?: parse(text, format)

	fun parse(text: String, format: String?): List<Gs1Element>? {
		if (format !in formats) {
			return null
		}
		val content = text.trimEnd().replaceFirst(symbologyIdentifier, "")
		val pairs = if (content.startsWith('(')) {
			splitHumanReadableGs1(content)
		} else {
			splitPlain(content)
		} ?: return null
		return elementsFrom(pairs)?.takeIf { elements ->
			format in pureFormats || elements.any { it.ai in keyLengths }
		}
	}

	/** Parses the path of a GS1 Digital Link, which begins with a key
	 * somewhere, and its query. */
	fun parseLink(
		path: List<String>,
		query: List<Pair<String, String>>
	): List<Gs1Element>? {
		val start = path.indexOfFirst { it in keyLengths }
		if (start < 0) {
			return null
		}
		val pairs = path.drop(start).chunked(2) { pair ->
			pair[0] to pair.getOrElse(1) { "" }
		}
		// The query may have parameters that have nothing to do with GS1.
		return elementsFrom(
			pairs + query.filter { (ai, value) -> isValid(ai, value) }
		)
	}

	private fun splitPlain(content: String): List<Pair<String, String>>? {
		val pairs = mutableListOf<Pair<String, String>>()
		var offset = 0
		while (offset < content.length) {
			if (content[offset] == GS1_SEPARATOR) {
				offset++
				continue
			}
			// No AI is the beginning of another one.
			val ai = (2..4).firstNotNullOfOrNull { length ->
				content.drop(offset).take(length).takeIf { it in values }
			} ?: return null
			val start = offset + ai.length
			offset = gs1ValueEnd(content, ai, start) ?: return null
			pairs.add(ai to content.substring(start, offset))
		}
		return pairs
	}

	private fun elementsFrom(pairs: List<Pair<String, String>>): List<Gs1Element>? {
		// An AI may be repeated, but only with the same value.
		val elements = pairs.distinct()
		return if (elements.isEmpty() ||
			elements.distinctBy { it.first }.size < elements.size ||
			!elements.all { (ai, value) -> isValid(ai, value) }
		) {
			null
		} else {
			elements.map { (ai, value) -> Gs1Element(ai, value) }
		}
	}

	private fun isValid(ai: String, value: String): Boolean =
		values[ai]?.matches(value) == true && keyLengths[ai]?.let {
			value.take(it).hasValidCheckDigit()
		} != false
}
