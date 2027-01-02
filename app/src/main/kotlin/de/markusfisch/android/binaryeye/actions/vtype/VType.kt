package de.markusfisch.android.binaryeye.actions.vtype

import de.markusfisch.android.binaryeye.content.readVCardProperties
import de.markusfisch.android.binaryeye.content.splitUnescaped
import de.markusfisch.android.binaryeye.content.unescapeVCard
import de.markusfisch.android.binaryeye.content.unfoldContentLines
import java.util.Locale

object VTypeParser {
	private const val BACKSLASH_R_LEGACY =
		"(?:\u000D\u000A|[\u000A\u000B\u000C\u000D\u0085\u2028\u2029])"
	private val vTypeRegex =
		"""^BEGIN:(V.+)(?:$BACKSLASH_R_LEGACY.+?:[\s\S]+?)+?${BACKSLASH_R_LEGACY}END:\1$BACKSLASH_R_LEGACY?$""".toRegex(
			RegexOption.IGNORE_CASE
		)

	fun parseVType(data: String): String? = parseMeCard(data)?.let {
		"VCARD"
	} ?: vTypeRegex.matchEntire(
		data
	)?.groupValues?.get(1)?.uppercase(Locale.US)

	fun parseMap(
		data: String
	): Map<String, List<VTypeProperty>> =
		parseMeCard(data) ?: parseLines(data.unfoldContentLines())

	// vCard and iCalendar share the syntax of unfolded content lines.
	internal fun parseLines(
		lines: List<String>
	): Map<String, List<VTypeProperty>> =
		readVCardProperties(lines).groupBy({ it.name }) {
			VTypeProperty(it.parameters, it.text(), it.components())
		}
}

private const val MECARD = "MECARD:"

internal const val FULL_NAME = "FN"
internal const val STRUCTURED_NAME = "N"
internal const val ORGANIZATION = "ORG"
internal const val ADDRESS = "ADR"

// A MECARD has the same properties as a vCard but separates them with a
// semicolon, and the parts of a value with a comma. Returns null if the
// data isn't a MECARD.
private fun parseMeCard(data: String): Map<String, List<VTypeProperty>>? {
	if (!data.startsWith(MECARD)) {
		return null
	}
	return data.removePrefix(MECARD).splitUnescaped(';').filter {
		it.contains(':')
	}.map {
		val name = it.substringBefore(':').trim().uppercase(Locale.US)
		val value = it.substringAfter(':').trim()
		val parts = value.splitUnescaped(',').map { part ->
			part.unescapeVCard().trim()
		}
		when {
			// The last name comes first.
			name == STRUCTURED_NAME -> FULL_NAME to VTypeProperty(
				emptyList(),
				(parts.drop(1) + parts.first())
					.filter { part -> part.isNotEmpty() }
					.joinToString(" ")
			)

			// A complete address has the same parts as in a vCard.
			name == ADDRESS && parts.size == 7 -> name to VTypeProperty(
				emptyList(),
				parts.joinToString(";"),
				parts
			)

			else -> name to VTypeProperty(emptyList(), value.unescapeVCard())
		}
	}.groupBy({ it.first }) { it.second }.takeIf { it.isNotEmpty() }
}

data class VTypeProperty(
	val info: List<String>,
	val value: String,
	// The parts of a structured value like N, ORG or ADR.
	val components: List<String> = listOf(value)
) {
	val firstTypeOrFirstInfo: String?
		get() = this.info.find { it.startsWith("TYPE=", true) }?.let {
			typeRegex.matchEntire(it)?.groupValues?.get(1)
		} ?: this.info.firstOrNull()

	companion object {
		private val typeRegex = """^TYPE=([A-Z_]+)[:;]?.*$""".toRegex(RegexOption.IGNORE_CASE)
	}
}
