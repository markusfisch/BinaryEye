package de.markusfisch.android.binaryeye.preference

import de.markusfisch.android.binaryeye.app.prefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IgnoreCodeTest {
	@Test
	fun ignoresCodesForAuthenticationByDefault() {
		val export = "otpauth-migration://offline?data=ABC"
		mapOf(
			"fido:/123" to true,
			"otpauth://totp/Example?secret=ABC" to true,
			export to true,
			export.uppercase() to true,
			"otpauth is a scheme" to false,
			"https://example.com" to false
		).forEach { (content, ignored) ->
			assertEquals(content, ignored, prefs.shouldIgnoreHistoryContent(content, "QRCode"))
		}
	}
}
