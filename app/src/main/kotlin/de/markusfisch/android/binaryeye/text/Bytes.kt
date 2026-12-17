package de.markusfisch.android.binaryeye.text

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

// Returns the bytes as text if they are valid UTF-8.
fun ByteArray.decodeUtf8OrNull(): String? = try {
	Charsets.UTF_8.newDecoder()
		.onMalformedInput(CodingErrorAction.REPORT)
		.onUnmappableCharacter(CodingErrorAction.REPORT)
		.decode(ByteBuffer.wrap(this))
		.toString()
} catch (_: CharacterCodingException) {
	null
}

// Returns the bytes as text if they are valid UTF-8 without control
// characters other than tabs and line breaks.
fun ByteArray.toTextOrNull(): String? = decodeUtf8OrNull()?.takeIf { t ->
	t.none { it.code < 32 && it !in "\t\n\r" }
}

fun ByteArray.trimTrailingNuls(): ByteArray {
	val end = indexOfLast { it != 0.toByte() } + 1
	return if (end < size) copyOf(end) else this
}

// Returns the bytes as text if they end with NUL bytes, and are text
// according to toTextOrNull() without them.
fun ByteArray.toTextWithoutTrailingNulsOrNull(): String? =
	trimTrailingNuls().takeIf { it.size in 1 until size }?.toTextOrNull()
