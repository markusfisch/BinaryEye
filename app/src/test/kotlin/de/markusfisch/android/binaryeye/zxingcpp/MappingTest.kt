package de.markusfisch.android.binaryeye.zxingcpp

import de.markusfisch.android.binaryeye.activity.toFormatSet
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val UNKNOWN_NAME = "NoSuchFormat"

class MappingTest {
	@Test
	fun legacyNamesAreMigrated() {
		assertEquals(BarcodeFormat.QRCode, "QR_CODE".toBarcodeFormatOrNull())
	}

	@Test
	fun unknownNamesAreNull() {
		assertNull(UNKNOWN_NAME.toBarcodeFormatOrNull())
	}

	@Test
	fun formatSetSkipsUnknownNames() {
		val known = BarcodeFormat.EAN13
		assertEquals(
			setOf(known),
			setOf(known.name, UNKNOWN_NAME).toFormatSet()
		)
	}
}
