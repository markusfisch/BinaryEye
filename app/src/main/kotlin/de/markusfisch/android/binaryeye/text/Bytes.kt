package de.markusfisch.android.binaryeye.text

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

// Returns the bytes as text if they are valid UTF-8 without control
// characters other than tabs and line breaks.
fun ByteArray.toTextOrNull(): String? {
	val text = try {
		Charsets.UTF_8.newDecoder()
			.onMalformedInput(CodingErrorAction.REPORT)
			.onUnmappableCharacter(CodingErrorAction.REPORT)
			.decode(ByteBuffer.wrap(this))
			.toString()
	} catch (_: CharacterCodingException) {
		return null
	}
	return text.takeIf { t ->
		t.none { it.code < 32 && it !in "\t\n\r" }
	}
}
