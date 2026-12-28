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
		val ssid = "rtgfgye"
		val password = "112233444"
		val wifi = "WIFI:T:WPA;S:$ssid;P:$password;;"
		val bytes = "$wifi\u0000".toByteArray()
		// zxing-cpp reports MIXED if the code has more than one segment,
		// and BINARY if it has only one.
		for (contentType in listOf(ContentType.MIXED, ContentType.BINARY)) {
			val text = scanText(contentType, String(bytes), bytes)
			assertEquals(wifi, text)
			val map = WifiConnector.parseMap(text)
			assertNotNull(map)
			assertEquals(ssid, map?.get("S"))
			assertEquals(password, map?.get("P"))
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
		val foo = "foo"
		val bytes = foo.toByteArray()
		assertEquals("", scanText(ContentType.BINARY, foo, bytes))
		assertEquals("", scanText(ContentType.MIXED, foo, bytes))
	}

	@Test
	fun textIsKept() {
		val foo = "foo"
		assertEquals(
			foo,
			scanText(ContentType.TEXT, foo, foo.toByteArray())
		)
	}

	@Test
	fun resultTextHasNoTrailingNuls() {
		val foo = "foo"
		val bytes = "$foo\u0000".toByteArray()
		for (contentType in listOf(ContentType.MIXED, ContentType.BINARY)) {
			assertEquals(foo, resultText(contentType, String(bytes), bytes))
		}
	}

	@Test
	fun resultTextKeepsTextOfBinaryContent() {
		val bytes = byteArrayOf(0x66, 0, 0x6f, 0)
		val text = String(bytes)
		assertEquals(text, resultText(ContentType.BINARY, text, bytes))
	}

	@Test
	fun restoresControlCharacters() {
		val content = "[)>\u001e06\u001d9N110375286414\u001e\u0004"
		val symbols = "[)>\u241e06\u241d9N110375286414\u241e\u2404"

		assertEquals(
			content,
			scanText(ContentType.ISO15434, symbols, content.toByteArray())
		)
		// These may be meant in other content.
		assertEquals(
			symbols,
			scanText(ContentType.TEXT, symbols, symbols.toByteArray())
		)
	}
}
