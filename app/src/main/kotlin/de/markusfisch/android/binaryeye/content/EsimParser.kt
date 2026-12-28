package de.markusfisch.android.binaryeye.content

data class EsimActivation(
	val server: String,
	val matchingId: String?,
	val serverOid: String?,
	val needsConfirmationCode: Boolean
)

/** Parses activation codes for eSIMs, as in section 4.1 of SGP.22 by the
 * GSMA. */
object EsimParser {
	private const val CONFIRMATION_REQUIRED = "1"

	private val prefixRegex = Regex("^LPA:1\\$", RegexOption.IGNORE_CASE)
	private val serverRegex = Regex("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+(:[0-9]+)?")

	fun parse(s: String): EsimActivation? {
		val text = s.trim()
		val prefix = prefixRegex.find(text) ?: return null
		// More fields may follow and have to be ignored.
		val fields = text.substring(prefix.value.length).split('$')
		return EsimActivation(
			server = fields.first().takeIf { it.matches(serverRegex) }
				?: return null,
			matchingId = fields.valueAt(1),
			serverOid = fields.valueAt(2),
			needsConfirmationCode = fields.valueAt(3) == CONFIRMATION_REQUIRED
		)
	}

	private fun List<String>.valueAt(index: Int) =
		getOrNull(index)?.takeIf { it.isNotEmpty() }
}
