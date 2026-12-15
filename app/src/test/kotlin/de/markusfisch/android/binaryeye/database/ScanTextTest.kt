package de.markusfisch.android.binaryeye.database

import de.markusfisch.android.binaryeye.actions.wifi.WifiConnector
import de.markusfisch.android.zxingcpp.ZxingCpp.ContentType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ScanTextTest {
	// https://github.com/markusfisch/BinaryEye/issues/721
	@Test
	fun wifiCodeWithTrailingNulIsText() {
		val bytes = "WIFI:T:WPA;S:rtgfgye;P:112233444;;\u0000".toByteArray()
		// zxing-cpp reports MIXED if the code has more than one segment,
		// and BINARY if it has only one.
		for (contentType in listOf(ContentType.MIXED, ContentType.BINARY)) {
			val text = scanText(contentType, String(bytes), bytes)
			assertEquals("WIFI:T:WPA;S:rtgfgye;P:112233444;;", text)
			val map = WifiConnector.parseMap(text)
			assertNotNull(map)
			assertEquals("rtgfgye", map?.get("S"))
			assertEquals("112233444", map?.get("P"))
			assertArrayEquals(
				bytes.copyOf(bytes.size - 1),
				contentBytes(text, bytes)
			)
		}
	}

	@Test
	fun binaryContentStaysBinary() {
		val bytes = byteArrayOf(0x66, 0, 0x6f, 0)
		assertEquals("", scanText(ContentType.BINARY, String(bytes), bytes))
		assertEquals("", scanText(ContentType.MIXED, String(bytes), bytes))
		assertArrayEquals(bytes, contentBytes("", bytes))
	}

	@Test
	fun binaryContentWithoutTrailingNulStaysBinary() {
		val bytes = "foo".toByteArray()
		assertEquals("", scanText(ContentType.BINARY, "foo", bytes))
		assertEquals("", scanText(ContentType.MIXED, "foo", bytes))
	}

	@Test
	fun textIsKept() {
		assertEquals(
			"foo",
			scanText(ContentType.TEXT, "foo", "foo".toByteArray())
		)
	}
}
