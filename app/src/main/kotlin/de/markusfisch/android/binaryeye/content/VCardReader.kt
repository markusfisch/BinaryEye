package de.markusfisch.android.binaryeye.content

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Locale

// Reads the fields of the contact form from a single vCard (2.1, 3.0
// or 4.0), like the ones contact apps share. Returns null if the text
// isn't a vCard.
fun readVCardForForm(text: String): Map<String, String>? {
	val lines = text.unfoldContentLines()
	if (!lines.firstOrNull().equals("BEGIN:VCARD", true) ||
		!lines.lastOrNull().equals("END:VCARD", true) ||
		lines.count { it.equals("BEGIN:VCARD", true) } != 1
	) {
		return null
	}
	val properties = readVCardProperties(lines)
	fun first(name: String) = properties.firstOrNull {
		it.name == name && it.value.isNotBlank()
	}

	val values = mutableMapOf<String, String>()
	val name = first("N")?.components()
	if (name != null) {
		values[KEY_LAST_NAME] = name.getOrElse(0) { "" }
		values[KEY_FIRST_NAME] = name.getOrElse(1) { "" }
	}
	if (values[KEY_FIRST_NAME].isNullOrBlank() &&
		values[KEY_LAST_NAME].isNullOrBlank()
	) {
		first("FN")?.let { values[KEY_FIRST_NAME] = it.text() }
	}
	first("ORG")?.let { values[KEY_ORGANIZATION] = it.components().first() }
	// vCard 4.0 may give the number as a tel: URI.
	first("TEL")?.let { values[KEY_PHONE] = it.text().removePrefix("tel:") }
	first("EMAIL")?.let { values[KEY_EMAIL] = it.text() }
	first("URL")?.let { values[KEY_WEBSITE] = it.text() }
	first("ADR")?.components()?.let { address ->
		// PO box;extended address;street;locality;region;postal code;country
		values[KEY_STREET] = address.getOrElse(2) { "" }
		values[KEY_CITY] = address.getOrElse(3) { "" }
		values[KEY_POSTAL_CODE] = address.getOrElse(5) { "" }
		values[KEY_COUNTRY] = address.getOrElse(6) { "" }
	}
	first("NOTE")?.let { values[KEY_NOTE] = it.text() }
	return values.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
}

// Read unfolded lines, dropping group prefixes and uppercasing names.
internal fun readVCardProperties(
	lines: List<String>
): List<VCardProperty> = lines.mapNotNull { it.toProperty() }

internal class VCardProperty(
	val name: String,
	val parameters: List<String>,
	val value: String
) {
	val isQuotedPrintable: Boolean
		get() = parameters.any {
			it.equals("ENCODING=QUOTED-PRINTABLE", true) ||
					it.equals("QUOTED-PRINTABLE", true)
		}

	// Decoded value with escapes still in place.
	private val decoded: String by lazy {
		if (isQuotedPrintable) {
			val charset = parameters.firstOrNull {
				it.startsWith("CHARSET=", true)
			}?.substring(8)?.let {
				try {
					Charset.forName(it)
				} catch (_: IllegalArgumentException) {
					null
				}
			} ?: Charsets.UTF_8
			String(value.decodeQuotedPrintable(), charset)
		} else {
			value
		}
	}

	fun text() = decoded.unescapeVCard()

	fun components() = decoded.splitUnescaped(';').map { it.unescapeVCard() }
}

private fun String.toProperty(
	allowQuotedColon: Boolean = false
): VCardProperty? {
	// A quoted parameter like ALTREP="https://example.org/a;b" can
	// contain both delimiters.
	val head = mutableListOf<String>()
	var start = 0
	var quoted = false
	for ((i, c) in withIndex()) {
		when (c) {
			'"' -> {
				quoted = !quoted
				continue
			}

			';' -> if (quoted) continue
			':' -> if (quoted && !allowQuotedColon) continue
			else -> continue
		}
		head.add(substring(start, i))
		start = i + 1
		if (c == ':') {
			if (head[0].isEmpty()) {
				return null
			}
			// Drop a group prefix like "item1.".
			val name = head[0].substringAfterLast('.').uppercase(Locale.US)
			return VCardProperty(name, head.drop(1), substring(start))
		}
	}
	// If a quote is unclosed, try the first colon but keep semicolons
	// inside the quoted parameter.
	return if (allowQuotedColon) null else toProperty(allowQuotedColon = true)
}

internal fun String.unfoldContentLines(): List<String> {
	val result = mutableListOf<String>()
	for (line in trim().replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
		val last = result.lastOrNull()
		when {
			// Soft line break of a quoted-printable value. Comes first
			// because white space after it belongs to the value.
			last != null && last.endsWith("=") &&
					last.toProperty()?.isQuotedPrintable == true ->
				result[result.size - 1] = last.dropLast(1) + line

			// RFC folding: a continuation starts with white space.
			last != null && (line.startsWith(" ") || line.startsWith("\t")) ->
				result[result.size - 1] = last + line.substring(1)

			line.isNotEmpty() -> result.add(line)
		}
	}
	return result
}

private fun String.decodeQuotedPrintable(): ByteArray {
	val out = ByteArrayOutputStream()
	var i = 0
	while (i < length) {
		val c = this[i]
		if (c == '=' && i + 2 <= lastIndex) {
			val hex = substring(i + 1, i + 3).toIntOrNull(16)
			if (hex != null) {
				out.write(hex)
				i += 3
				continue
			}
		}
		out.write(c.code)
		i++
	}
	return out.toByteArray()
}

internal fun String.splitUnescaped(delimiter: Char): List<String> {
	val parts = mutableListOf<String>()
	val current = StringBuilder()
	var escaped = false
	for (c in this) {
		when {
			escaped -> {
				current.append('\\').append(c)
				escaped = false
			}

			c == '\\' -> escaped = true
			c == delimiter -> {
				parts.add(current.toString())
				current.clear()
			}

			else -> current.append(c)
		}
	}
	if (escaped) {
		current.append('\\')
	}
	parts.add(current.toString())
	return parts
}

internal fun String.unescapeVCard(): String {
	val sb = StringBuilder()
	var escaped = false
	for (c in this) {
		if (escaped) {
			sb.append(if (c == 'n' || c == 'N') '\n' else c)
			escaped = false
		} else if (c == '\\') {
			escaped = true
		} else {
			sb.append(c)
		}
	}
	if (escaped) {
		sb.append('\\')
	}
	return sb.toString()
}
