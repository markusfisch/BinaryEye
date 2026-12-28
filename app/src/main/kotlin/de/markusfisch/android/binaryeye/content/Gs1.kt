package de.markusfisch.android.binaryeye.content

import java.util.GregorianCalendar
import java.util.Locale

internal const val GS1_SSCC = "00"
internal const val GS1_GTIN = "01"
internal const val GS1_CONTENT = "02"
internal const val GS1_BATCH = "10"
internal const val GS1_PRODUCTION_DATE = "11"
internal const val GS1_DUE_DATE = "12"
internal const val GS1_PACKAGING_DATE = "13"
internal const val GS1_BEST_BEFORE = "15"
internal const val GS1_SELL_BY = "16"
internal const val GS1_EXPIRY = "17"
internal const val GS1_SERIAL = "21"
internal const val GS1_COUNT = "30"
internal const val GS1_CONTENT_COUNT = "37"
internal const val GS1_PRODUCT_URL = "8200"

// Characters in GS1 AI encodable character set 82.
internal const val GS1_CHARACTER = "[!\"%-?A-Z_a-z]"
internal const val GS1_SEPARATOR = '\u001d'

private val humanReadableAi = Regex("\\(([0-9]{2,4})\\)")

// Splits the human-readable form with the AIs in parentheses.
internal fun splitHumanReadableGs1(content: String): List<Pair<String, String>>? {
	val matches = humanReadableAi.findAll(content).toList()
	if (matches.isEmpty() || matches.first().range.first != 0) {
		return null
	}
	return matches.mapIndexed { index, match ->
		val end = matches.getOrNull(index + 1)?.range?.first ?: content.length
		val value = content.substring(match.range.last + 1, end)
			.trimEnd(GS1_SEPARATOR)
		if (GS1_SEPARATOR in value) {
			return null
		}
		match.groupValues[1] to value
	}
}

// Returns the end of the value that starts at offset, or null if it's
// truncated. GS1 General Specifications, table 7-6: predefined lengths
// include the AI and depend only on its first two digits. All other
// element strings end at a separator or end of input.
internal fun gs1ValueEnd(content: String, ai: String, offset: Int): Int? {
	val length = predefinedLength(ai.take(2))
	return if (length != null) {
		(offset + length - ai.length).takeIf { it <= content.length }
	} else {
		val separator = content.indexOf(GS1_SEPARATOR, offset)
		if (separator < 0) content.length else separator
	}
}

private fun predefinedLength(prefix: String): Int? = when (prefix) {
	"00" -> 20
	"01", "02", "03" -> 16
	"04" -> 18
	in "11".."19" -> 8
	"20" -> 4
	in "31".."36" -> 10
	"41" -> 16
	else -> null
}

internal fun currentYear() = GregorianCalendar().get(GregorianCalendar.YEAR)

internal fun formatGs1Date(value: String, currentYear: Int): String? {
	if (value.length != 6 || !value.isAsciiDigits()) {
		return null
	}
	val shortYear = value.substring(0, 2).toInt()
	var year = currentYear / 100 * 100 + shortYear
	if (year < currentYear - 49) {
		year += 100
	} else if (year > currentYear + 50) {
		year -= 100
	}
	val month = value.substring(2, 4).toInt()
	val day = value.substring(4, 6).toInt()
	if (month !in 1..12 || day !in 0..31) {
		return null
	}
	if (day != 0 && day > daysInMonth(year, month)) {
		return null
	}
	val actualDay = if (day == 0) daysInMonth(year, month) else day
	return String.format(Locale.ROOT, "%04d-%02d-%02d", year, month, actualDay)
}

private fun daysInMonth(year: Int, month: Int): Int = when (month) {
	2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
	4, 6, 9, 11 -> 30
	else -> 31
}

internal fun String.isAsciiDigits() = all { it in '0'..'9' }
