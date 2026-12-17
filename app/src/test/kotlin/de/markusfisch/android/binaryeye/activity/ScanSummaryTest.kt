package de.markusfisch.android.binaryeye.activity

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ScanSummaryTest {
	private val context = RuntimeEnvironment.getApplication()

	private fun summary(text: String, format: BarcodeFormat = BarcodeFormat.QRCode) =
		scanSummary(context, Scan(text, null, format)).split("\n")

	@Test
	fun showsTypeAndPreview() {
		val lines = summary("WIFI:T:WPA;S:Home;P:secret123;;")
		assertEquals(
			"QR Code • " + context.getString(R.string.parsed_type_wifi_network),
			lines[0]
		)
		assertEquals("Home", lines[1])
		assertEquals(2, lines.size)
	}

	@Test
	fun showsPlainTextAsIs() {
		val ean = "4006381333931"
		assertEquals(listOf("EAN 13", ean), summary(ean, BarcodeFormat.EAN13))
	}

	@Test
	fun warnsAboutDeceptiveLinks() {
		val lines = summary("https://bank.example@xn--pple-43d.com/")
		assertEquals(3, lines.size)
		assertEquals("⚠ " + context.getString(R.string.url_warning_title), lines[2])
	}
}
