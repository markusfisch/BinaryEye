package de.markusfisch.android.binaryeye.widget

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class HexEditorViewTest {
	@Test
	fun formatsEightBytesPerLine() {
		val digit = "4"
		assertEquals("", formatHexDigits(""))
		assertEquals(digit, formatHexDigits(digit))
		assertEquals("48 69", formatHexDigits("4869"))
		assertEquals(
			"00 01 02 03 04 05 06 07\n08",
			formatHexDigits("000102030405060708")
		)
	}

	@Test
	fun keepsCursorAfterSameNumberOfDigits() {
		val text = formatHexDigits("000102030405060708")
		for (count in 0..18) {
			val position = cursorPositionAfterDigits(count)
			assertEquals(count, hexDigitsOf(text.substring(0, position)).length)
			if (count > 0) {
				// Right after a digit, not after a separator.
				assertEquals(true, text[position - 1].isLetterOrDigit())
			}
		}
	}

	@Test
	fun readsDigitsLeniently() {
		assertEquals("4D3133", hexDigitsOf("4d 31\n33 "))
		assertArrayEquals(
			byteArrayOf(0x4d, 0x31, -1),
			"4D31FF".hexDigitsToBytes()
		)
		assertEquals("00FF7F", byteArrayOf(0, -1, 127).toHexDigits())
	}

	@Test
	fun buildsOffsetAndAsciiColumns() {
		assertEquals("0000", hexOffsets(0))
		assertEquals("0000\n0008", hexOffsets(18))
		assertEquals("Hi.", hexAscii("486900"))
		assertEquals("ABCDEFGH\nI", hexAscii("414243444546474849"))
		// An incomplete byte is left out.
		assertEquals("H", hexAscii("486"))
	}
}
