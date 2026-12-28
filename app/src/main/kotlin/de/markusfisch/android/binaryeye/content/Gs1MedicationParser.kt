package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.actions.product.hasValidCheckDigit

data class Gs1Medication(
	val gtin: String,
	val expiry: String,
	val batch: String,
	val serial: String,
	val nationalIdentifiers: Map<String, String> = emptyMap()
)

/** Parses plain or human-readable GS1 data in medicine Data Matrix codes. */
object Gs1MedicationParser {
	private val variableValue = Regex("$GS1_CHARACTER{1,20}")

	fun parse(text: String, bytes: ByteArray, format: String): Gs1Medication? {
		if (format != "DataMatrix") {
			return null
		}
		return parse(bytes.toString(Charsets.ISO_8859_1), format)
			?: parse(text, format)
	}

	fun parse(text: String, format: String): Gs1Medication? = parse(
		text,
		format,
		currentYear()
	)

	internal fun parse(
		text: String,
		format: String,
		currentYear: Int
	): Gs1Medication? {
		if (format != "DataMatrix") {
			return null
		}

		val content = text.removePrefix("]d2")
		val elements = if (content.startsWith('(')) {
			parseHumanReadableElements(content) ?: return null
		} else {
			parsePlainElements(content) ?: return null
		}
		return medicationFrom(elements, currentYear)
	}

	private fun parseHumanReadableElements(content: String): Map<String, String>? {
		val elements = mutableMapOf<String, String>()
		for ((ai, value) in splitHumanReadableGs1(content) ?: return null) {
			if (elements.put(ai, value) != null) {
				return null
			}
		}
		return elements
	}

	private fun parsePlainElements(content: String): Map<String, String>? {
		val elements = mutableMapOf<String, String>()
		var offset = 0
		while (offset < content.length) {
			if (content[offset] == GS1_SEPARATOR) {
				offset++
				continue
			}
			if (offset + 2 > content.length) {
				return null
			}
			val aiLength = if (content.startsWith("71", offset) &&
				content.getOrNull(offset + 2)?.let { it in '0'..'7' } == true
			) {
				3
			} else {
				2
			}
			if (offset + aiLength > content.length) {
				return null
			}
			val ai = content.substring(offset, offset + aiLength)
			if (!ai.isAsciiDigits() || ai in elements) {
				return null
			}
			offset += aiLength

			val end = gs1ValueEnd(content, ai, offset) ?: return null
			val value = content.substring(offset, end)
			if (value.isEmpty() || GS1_SEPARATOR in value) {
				return null
			}
			if (ai == GS1_GTIN || ai == GS1_EXPIRY || ai == GS1_BATCH ||
				ai == GS1_SERIAL || ai in nationalReimbursementAis
			) {
				elements[ai] = value
			}
			offset = end
		}
		return elements
	}

	private fun medicationFrom(
		elements: Map<String, String>,
		currentYear: Int
	): Gs1Medication? {
		if (elements.any { (ai, value) ->
				(ai == GS1_BATCH || ai == GS1_SERIAL || ai in nationalReimbursementAis) &&
						!variableValue.matches(value)
			}) {
			return null
		}
		val gtin = elements[GS1_GTIN]?.takeIf(::isValidGtin)
			?: return null

		val expiry = elements[GS1_EXPIRY]?.let { formatGs1Date(it, currentYear) } ?: return null
		val batch = elements[GS1_BATCH] ?: return null
		val serial = elements[GS1_SERIAL] ?: return null
		return Gs1Medication(
			gtin,
			expiry,
			batch,
			serial,
			elements.filterKeys { it in nationalReimbursementAis }
		)
	}

	private val nationalReimbursementAis = setOf(
		"710", "711", "712", "713", "714", "715", "716", "717"
	)

	private fun isValidGtin(value: String): Boolean =
		value.length == 14 && value.isAsciiDigits() && value.hasValidCheckDigit()
}
