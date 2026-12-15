package de.markusfisch.android.binaryeye.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BytesTest {
	@Test
	fun trailingNulsAreRemoved() {
		assertEquals(
			"WIFI:T:WPA;S:rtgfgye;P:112233444;;",
			"WIFI:T:WPA;S:rtgfgye;P:112233444;;\u0000".toByteArray()
				.toTextWithoutTrailingNulsOrNull()
		)
		assertEquals(
			"foo",
			byteArrayOf(0x66, 0x6f, 0x6f, 0, 0).toTextWithoutTrailingNulsOrNull()
		)
	}

	@Test
	fun requiresTrailingNuls() {
		assertNull("foo".toByteArray().toTextWithoutTrailingNulsOrNull())
		assertNull(byteArrayOf().toTextWithoutTrailingNulsOrNull())
	}

	@Test
	fun otherNulsStayBinary() {
		assertNull(byteArrayOf(0x66, 0, 0x6f, 0).toTextWithoutTrailingNulsOrNull())
		assertNull(byteArrayOf(0, 0x66, 0x6f, 0).toTextWithoutTrailingNulsOrNull())
		assertNull(byteArrayOf(0, 0).toTextWithoutTrailingNulsOrNull())
	}

	@Test
	fun trailingNulsDoNotMakeInvalidTextValid() {
		assertNull(byteArrayOf(0x66, 1, 0).toTextWithoutTrailingNulsOrNull())
		assertNull(byteArrayOf(0x66, 0xff.toByte(), 0).toTextWithoutTrailingNulsOrNull())
	}
}
