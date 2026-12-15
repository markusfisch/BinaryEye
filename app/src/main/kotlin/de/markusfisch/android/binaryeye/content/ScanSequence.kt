package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.text.toTextWithoutTrailingNulsOrNull
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

// Collects the symbols of a Structured Append sequence (QR Code,
// DataMatrix, Aztec) until it is complete.
class ScanSequence private constructor(
	private val format: BarcodeFormat,
	val size: Int,
	private val id: String
) {
	private val parts = mutableMapOf<Int, Scan>()

	val count: Int
		get() = parts.size

	val isComplete: Boolean
		get() = parts.size >= size

	// The most recently added part, to show if the user gives up.
	var lastPart: Scan? = null
		private set

	fun matches(scan: Scan) = format == scan.format &&
			size == scan.sequenceSize &&
			id == scan.sequenceId

	fun containsPart(scan: Scan): Boolean {
		if (!matches(scan)) {
			return false
		}
		val part = parts[scan.sequenceIndex] ?: return false
		return part.text == scan.text && part.raw.contentEquals(scan.raw)
	}

	// Returns true if the scan was a new part of this sequence.
	fun add(scan: Scan): Boolean {
		if (!matches(scan) ||
			scan.sequenceIndex !in 0 until size ||
			parts.containsKey(scan.sequenceIndex)
		) {
			return false
		}
		parts[scan.sequenceIndex] = scan
		lastPart = scan
		return true
	}

	fun orderedParts() = (0 until size).mapNotNull(parts::get)

	fun merge(): Scan = orderedParts().mergeSequence()

	companion object {
		fun startWith(scan: Scan): ScanSequence? = if (scan.isSequencePart()) {
			ScanSequence(
				scan.format,
				scan.sequenceSize,
				scan.sequenceId
			).also { it.add(scan) }
		} else {
			null
		}
	}
}

fun Scan.isSequencePart() = sequenceSize > 1 &&
		sequenceIndex in 0 until sequenceSize

fun List<Scan>.mergeSequence(): Scan {
	require(isNotEmpty())
	val raw = fold(ByteArray(0)) { acc, scan -> acc + scan.payloadBytes() }
	val text = when {
		any { it.text.isEmpty() } -> ""
		// Parts may be text with trailing NUL bytes, see scanText().
		// Only NUL bytes at the very end of the payload are allowed.
		any { it.raw?.lastOrNull() == 0.toByte() } ->
			raw.toTextWithoutTrailingNulsOrNull() ?: ""
		// A multi-byte character may be split between two symbols,
		// so decode the joined bytes if they are valid UTF-8.
		else -> raw.decodeUtf8OrNull() ?: joinToString("") { it.text }
	}
	return first().copy(
		text = text,
		raw = raw,
		symbol = null,
		sequenceSize = -1,
		sequenceIndex = -1,
		sequenceId = ""
	)
}

private fun Scan.payloadBytes() = raw?.takeIf { it.isNotEmpty() }
	?: text.toByteArray()

private fun ByteArray.decodeUtf8OrNull(): String? = try {
	Charsets.UTF_8.newDecoder()
		.onMalformedInput(CodingErrorAction.REPORT)
		.onUnmappableCharacter(CodingErrorAction.REPORT)
		.decode(ByteBuffer.wrap(this))
		.toString()
} catch (_: CharacterCodingException) {
	null
}
