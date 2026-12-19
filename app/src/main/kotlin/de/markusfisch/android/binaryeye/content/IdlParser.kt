package de.markusfisch.android.binaryeye.content

data class IdlInfo(
	var iin: String? = null,
	val elements: MutableMap<String, String> = linkedMapOf()
)

object IdlParser {
	// The file type follows the compliance indicator and the separators,
	// but some codes have additional or missing separators.
	private const val HEADER_SEARCH_LENGTH = 12
	private val FILE_TYPES = listOf("ANSI", "AAMVA")

	private fun resolveSex(value: String): String = when (value.firstOrNull()) {
		'1' -> "M"
		'2' -> "F"
		'9' -> "X"
		else -> value
	}

	private fun skipWhitespace(s: String, p: Int): Int {
		var i = p
		while (i < s.length && s[i].isWhitespace()) {
			++i;
		}
		return i
	}

	private fun findSubType(s: String, idlInfo: IdlInfo): String {
		val len = s.length
		var p = skipWhitespace(s, 0)

		if (p < len && s[p] == '@') {
			while (p < len) {
				if (!s[p].isDigit()) {
					++p
					continue
				}
				var d = p
				while (d < len && s[d].isDigit()) {
					++d
				}
				if (d - p < 8 || len - d < 3) {
					p = d
					continue
				}

				val code = s.substring(d, d + 2)
				if (code != "DL" && code != "ID") {
					p = d + 2
					continue
				}

				idlInfo.elements["DL"] = code
				d += 2

				while (d < len) {
					while (d < len && s[d] !in "DI") {
						++d
					}
					if (len - d < 2) break

					val sec = s.substring(d, d + 2)
					if (sec == "DL" || sec == "ID") {
						return s.substring(d + 2)
					}
					++d
				}
				break
			}
		}
		return s
	}

	private fun findIIN(s: String): String? {
		val ansi = s.indexOf("ANSI").takeIf { it >= 0 } ?: return null
		var p = ansi + 4
		val len = s.length
		val whitespaceSkipped = skipWhitespace(s, p)
		if (whitespaceSkipped == p) {
			return null
		}
		p = whitespaceSkipped
		val iinStart = p
		var digits = 0
		while (digits < 6 && p < len && s[p].isDigit()) {
			++p
			++digits
		}
		return s.substring(iinStart, p)
	}

	// AAMVA data starts with "@", three separator characters, and the
	// file type "ANSI " (or "AAMVA" in versions before 2000). Without
	// it, any text with lines like "DTSTART" or "DEAR" would look like
	// data elements.
	private fun hasHeader(s: String): Boolean {
		val p = skipWhitespace(s, 0)
		if (p >= s.length || s[p] != '@') {
			return false
		}
		val header = s.substring(p, minOf(s.length, p + HEADER_SEARCH_LENGTH))
		return FILE_TYPES.any { header.contains(it) }
	}

	fun parse(s: String?): IdlInfo? {
		if (s.isNullOrEmpty() || !hasHeader(s)) {
			return null
		}

		val idlInfo = IdlInfo().apply {
			iin = findIIN(s)
		}
		val data = findSubType(s, idlInfo)
		val len = data.length
		var start = 0
		var skipSubtype = false

		for (p in 0..len) {
			if (p < len && data[p] > '\u001f') {
				continue
			}

			// Per spec, CR (0x0d) is the subfile boundary marker. The segment
			// immediately following a CR may begin with a 2-char subfile type
			// identifier (e.g. "ZV", "ZI") prepended to the first field.
			// Detect this by checking that the marker matches the key prefix
			// (jurisdiction fields always share their 2-char subfile prefix).
			val seg = if (skipSubtype && p - start >= 4 &&
				data[start] == data[start + 2] &&
				data[start + 1] == data[start + 3]
			) {
				start + 2
			} else {
				start
			}

			if (p - seg > 3) {
				val vp = seg + 3
				val key = data.substring(seg, vp)

				if (key.matches(Regex("[DZ][A-Z]{2}"))) {
					var value = data.substring(vp, p)
					if (key == "DBC") {
						value = resolveSex(value)
					}
					idlInfo.elements[key] = value.trim()
				}
			}
			skipSubtype = p < len && data[p] == '\r'
			start = p + 1
		}

		return if (idlInfo.elements.isEmpty()) null else idlInfo
	}
}
