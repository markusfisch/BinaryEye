package de.markusfisch.android.binaryeye.content

import java.text.DateFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal const val DATE_PATTERN = "yyyyMMdd"
internal const val DATE_TIME_PATTERN = "yyyy-MM-dd'T'HH:mm:ss"

// Without a time zone. Dates that are incomplete are left as they are.
internal fun String.formatDate(
	pattern: String,
	format: () -> DateFormat
): String = parseDate(pattern)?.let { format().format(it) } ?: this

private fun String.parseDate(pattern: String): Date? = try {
	SimpleDateFormat(pattern, Locale.US).apply {
		isLenient = false
	}.parse(this)
} catch (_: ParseException) {
	null
}
