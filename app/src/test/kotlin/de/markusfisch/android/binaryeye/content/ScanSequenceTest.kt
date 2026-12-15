package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanSequenceTest {
	private fun part(
		text: String,
		index: Int,
		size: Int = 3,
		id: String = "42",
		raw: ByteArray? = text.toByteArray(),
		format: BarcodeFormat = BarcodeFormat.QRCode
	) = Scan(
		text,
		raw,
		format,
		sequenceSize = size,
		sequenceIndex = index,
		sequenceId = id,
		dateTime = DATE_TIME
	)

	@Test
	fun ignoresSingleSymbols() {
		assertNull(
			ScanSequence.startWith(
				Scan("single", null, BarcodeFormat.QRCode, dateTime = DATE_TIME)
			)
		)
		assertNull(ScanSequence.startWith(part("bad", 3)))
	}

	@Test
	fun collectsPartsInAnyOrderAndMerges() {
		val sequence = ScanSequence.startWith(part("lo, ", 1))!!
		assertEquals(1, sequence.count)
		assertTrue(sequence.add(part("world", 2)))
		assertFalse(sequence.add(part("lo, ", 1)))
		assertFalse(sequence.isComplete)
		assertTrue(sequence.add(part("Hel", 0)))
		assertTrue(sequence.isComplete)

		val merged = sequence.merge()
		assertEquals("Hello, world", merged.text)
		assertArrayEquals("Hello, world".toByteArray(), merged.raw)
		assertEquals(-1, merged.sequenceSize)
		assertEquals(-1, merged.sequenceIndex)
		assertEquals("", merged.sequenceId)
		assertEquals(listOf(0, 1, 2), sequence.orderedParts().map { it.sequenceIndex })
	}

	@Test
	fun rejectsPartsOfOtherSequences() {
		val sequence = ScanSequence.startWith(part("a", 0))!!
		assertFalse(sequence.add(part("b", 1, id = "7")))
		assertFalse(sequence.add(part("b", 1, size = 4)))
		assertFalse(sequence.add(part("b", 1, format = BarcodeFormat.DataMatrix)))
		assertEquals(1, sequence.count)
	}

	@Test
	fun identifiesRepeatedPartsByIndexAndPayload() {
		val first = part("a", 0, size = 2)
		val second = part("b", 1, size = 2)
		val sequence = ScanSequence.startWith(first)!!
		assertTrue(sequence.add(second))

		assertTrue(sequence.containsPart(first.copy(raw = byteArrayOf(97))))
		assertFalse(sequence.containsPart(first.copy(raw = byteArrayOf(98))))
		assertFalse(sequence.containsPart(first.copy(text = "c")))
		assertFalse(sequence.containsPart(first.copy(sequenceIndex = 1)))
		assertFalse(sequence.containsPart(first.copy(sequenceId = "other")))
	}

	@Test
	fun joinsUtf8CharactersSplitBetweenSymbols() {
		val bytes = "Grüße".toByteArray()
		// Split in the middle of the two bytes of "ü".
		val first = bytes.copyOfRange(0, 3)
		val second = bytes.copyOfRange(3, bytes.size)
		val merged = listOf(
			part("Gr?", 0, size = 2, raw = first),
			part("?ße", 1, size = 2, raw = second)
		).mergeSequence()
		assertEquals("Grüße", merged.text)
	}

	@Test
	fun keepsBinaryContentBinary() {
		val merged = listOf(
			part("", 0, size = 2, raw = byteArrayOf(0, 1)),
			part("", 1, size = 2, raw = byteArrayOf(2, -1))
		).mergeSequence()
		assertEquals("", merged.text)
		assertArrayEquals(byteArrayOf(0, 1, 2, -1), merged.raw)
	}

	@Test
	fun removesTrailingNulsOfTheLastPartOnly() {
		val merged = listOf(
			part("foo", 0, size = 2, raw = "foo".toByteArray()),
			part("bar", 1, size = 2, raw = "bar\u0000".toByteArray())
		).mergeSequence()
		assertEquals("foobar", merged.text)
		assertArrayEquals("foobar\u0000".toByteArray(), merged.raw)
	}

	@Test
	fun keepsEmbeddedNulsBinary() {
		val merged = listOf(
			part("foo", 0, size = 2, raw = "foo\u0000".toByteArray()),
			part("bar", 1, size = 2, raw = "bar".toByteArray())
		).mergeSequence()
		assertEquals("", merged.text)
		assertArrayEquals("foo\u0000bar".toByteArray(), merged.raw)
	}
}

private const val DATE_TIME = "2026-12-08 12:00:00"
