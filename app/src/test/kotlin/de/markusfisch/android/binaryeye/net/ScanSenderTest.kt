package de.markusfisch.android.binaryeye.net

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanSenderTest {
	@Test
	fun addsScanArgumentsBeforeTheFragment() {
		assertEquals(
			"https://example.org/scan?content=abc#results?view=full",
			buildUrl("https://example.org/scan#results?view=full", "content=abc")
		)
		assertEquals(
			"https://example.org/scan?key=1&content=abc#results",
			buildUrl("https://example.org/scan?key=1#results", "content=abc")
		)
	}
}
