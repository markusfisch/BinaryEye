package de.markusfisch.android.binaryeye.actions.product

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductTest {
	@Test
	fun acceptsValidGtins() {
		for (gtin in listOf(
			"96385074", // EAN-8
			"036000291452", // UPC-A
			"4006381333931", // EAN-13
			"10614141000415", // GTIN-14
		)) {
			assertEquals(gtin, gtinOf(gtin))
		}
	}

	@Test
	fun expandsUpcE() {
		// UPC-E of the UPC-A 042100005264.
		assertEquals("042100005264", gtinOf("04252614"))
	}

	@Test
	fun letsTheFormatDecideBetweenEan8AndUpcE() {
		val upcE = "UPCE"
		// These digits pass both the EAN-8 and the UPC-E check.
		val code = "01000009"
		assertEquals("010000000009", gtinOf(code, upcE))
		assertEquals(code, gtinOf(code, "EAN8"))
		assertEquals(code, gtinOf(code))
		// Not a valid UPC-E.
		assertNull(gtinOf("96385074", upcE))
	}

	@Test
	fun rejectsOtherContent() {
		for (content in listOf(
			"4006381333932", // Wrong check digit.
			"12345",
			"400638133393a",
			"https://example.com",
			"",
		)) {
			assertNull(content, gtinOf(content))
		}
	}
}
