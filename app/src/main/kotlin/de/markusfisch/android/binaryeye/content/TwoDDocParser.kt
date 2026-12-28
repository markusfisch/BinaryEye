package de.markusfisch.android.binaryeye.content

import java.util.Calendar
import java.util.GregorianCalendar
import java.util.Locale

data class TwoDDoc(
	val type: String,
	val country: String,
	val issueDate: String?,
	val signingDate: String?,
	// Names and values, dates are in ISO 8601.
	val fields: List<Pair<String, String>>
)

/** Parses the 2D-Doc of French documents. There's also a binary format, but
 * no document uses it yet. The signature isn't verified. */
object TwoDDocParser {
	private const val FIRST_VERSION_WITH_COUNTRY = "04"
	private const val DEFAULT_COUNTRY = "FR"

	private const val GROUP_SEPARATOR = '\u001d'

	// Follows a value that was cut off.
	private const val RECORD_SEPARATOR = '\u001e'
	private const val UNIT_SEPARATOR = '\u001f'
	private const val ID_LENGTH = 2
	private const val FIRST_YEAR = 2000

	// Version, authority and certificate, dates, type, and the perimeter,
	// which is the same for all documents. Version 2 doesn't have it and
	// version 1 can't be read without errors.
	private val headerRegex = Regex(
		"^DC(02|03(?=.{18}01)|04(?=.{18}01))[0-9A-Z]{8}" +
				"([0-9A-F]{4})([0-9A-F]{4})([0-9A-Z]{2})"
	)

	fun parse(s: String): TwoDDoc? {
		val header = headerRegex.find(s) ?: return null
		// Some scanners append a line break.
		val end = s.indexOf(UNIT_SEPARATOR)
		if (end < 0) {
			return null
		}
		val (version, issued, signed, type) = header.destructured
		var start = header.value.length
		var country = DEFAULT_COUNTRY
		if (version != "02") {
			start += ID_LENGTH
		}
		if (version == FIRST_VERSION_WITH_COUNTRY) {
			country = s.substring(start, start + ID_LENGTH)
			start += ID_LENGTH
		}
		if (start > end) {
			return null
		}
		// There may be more fields that aren't signed.
		val unsigned = s.substring(end)
			.substringAfter(GROUP_SEPARATOR, "")
			.trimEnd('\r', '\n')
		return TwoDDoc(
			type = twoDDocTypes[type] ?: type,
			country = country,
			issueDate = parseDays(issued),
			signingDate = parseDays(signed),
			fields = (parseFields(s.substring(start, end)) ?: return null) +
					parseFields(unsigned).orEmpty()
		)
	}

	private fun parseFields(s: String): List<Pair<String, String>>? {
		val fields = mutableListOf<Pair<String, String>>()
		var pos = 0
		while (pos < s.length) {
			val start = pos + ID_LENGTH
			if (start > s.length) {
				return null
			}
			val id = s.substring(pos, start)
			val field = twoDDocFields[id]
			var end = start + (field?.length ?: 0)
			if (end > s.length) {
				return null
			}
			if (field?.length == null) {
				end = s.indexOfAny(
					charArrayOf(GROUP_SEPARATOR, RECORD_SEPARATOR),
					start
				).takeIf { it >= 0 } ?: s.length
				// Unless the value is longer than it should be.
				val full = start + (field?.maxLength ?: s.length)
				if (full < end &&
					s.drop(full).take(ID_LENGTH) in twoDDocFields
				) {
					end = full
				}
			}
			val value = s.substring(start, end).trim()
			val separator = s.getOrNull(end)
			fields.add(
				(field?.name ?: id) to
						(field?.encoding.decode(value) ?: value) +
						if (separator == RECORD_SEPARATOR) "…" else ""
			)
			pos = if (
				separator == GROUP_SEPARATOR || separator == RECORD_SEPARATOR
			) {
				end + 1
			} else {
				end
			}
		}
		return fields
	}

	private fun TwoDDocEncoding?.decode(value: String): String? =
		when (this) {
			TwoDDocEncoding.DATE -> parseDate(value)
			TwoDDocEncoding.TIME -> value.chunked(2).joinToString(":")
			TwoDDocEncoding.DAYS -> parseDays(value)
			TwoDDocEncoding.BOOLEAN -> when (value) {
				"0" -> "Non"
				"1" -> "Oui"
				else -> null
			}

			TwoDDocEncoding.HEXADECIMAL -> value.toIntOrNull(16)?.toString()
			TwoDDocEncoding.BASE36 -> value.toIntOrNull(36)?.toString()
			TwoDDocEncoding.BASE32 -> decodeBase32(value)
			TwoDDocEncoding.TEXT, null -> null
		}

	// The year is behind the month but before the time.
	private fun parseDate(s: String): String? {
		if (s.length < 8 || !s.all { it in '0'..'9' }) {
			return null
		}
		val date = "${s.substring(4, 8)}-${s.substring(2, 4)}-${s.take(2)}"
		val time = s.drop(8)
		return if (time.isEmpty()) {
			date
		} else {
			"$date ${time.chunked(2).joinToString(":")}"
		}
	}

	// "FFFF" is for no date.
	private fun parseDays(s: String): String? = s.toIntOrNull(16)
		?.takeIf { it != 0xffff }
		?.let {
			val date = GregorianCalendar(FIRST_YEAR, Calendar.JANUARY, 1)
			date.add(Calendar.DAY_OF_YEAR, it)
			"%d-%02d-%02d".format(
				Locale.US,
				date[Calendar.YEAR],
				date[Calendar.MONTH] + 1,
				date[Calendar.DAY_OF_MONTH]
			)
		}

	private fun decodeBase32(s: String): String? {
		val bytes = mutableListOf<Byte>()
		var buffer = 0
		var bits = 0
		for (c in s) {
			val value = BASE32.indexOf(c)
			if (value < 0) {
				return null
			}
			buffer = (buffer shl 5) or value
			bits += 5
			if (bits >= 8) {
				bits -= 8
				bytes.add((buffer shr bits).toByte())
				buffer = buffer and ((1 shl bits) - 1)
			}
		}
		return String(bytes.toByteArray())
	}
}
