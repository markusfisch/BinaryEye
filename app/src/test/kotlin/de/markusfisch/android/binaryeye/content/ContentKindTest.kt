package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.actions.ActionRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ContentKindTest {
	@Test
	fun recognizesKindOfContent() {
		val matrix = "QRCode"
		listOf(
			Triple("https://www.example.org/menu", matrix, ContentKind.WEBSITE),
			Triple("example.org", matrix, ContentKind.WEBSITE),
			Triple("WIFI:S:Guests;T:WPA;P:secret;;", matrix, ContentKind.WIFI),
			Triple("tel:+49123456", matrix, ContentKind.PHONE),
			Triple("smsto:+49123456:Hi", matrix, ContentKind.SMS),
			Triple("geo:49.4,11.0", matrix, ContentKind.LOCATION),
			Triple("mailto:me@example.org", matrix, ContentKind.EMAIL),
			Triple("MATMSG:TO:me@example.org;SUB:Hi;BODY:Hi;;", matrix, ContentKind.EMAIL),
			// Contains the reversed domain name of the payment network.
			Triple(PIX, matrix, ContentKind.MERCHANT_PAYMENT),
			Triple("4006381333931", "EAN13", ContentKind.PRODUCT),
			// Eight digits that happen to have a valid check digit.
			Triple("12345670", matrix, ContentKind.TEXT),
			Triple("Just some text", matrix, ContentKind.TEXT),
			Triple("", matrix, ContentKind.BINARY)
		).forEach { (text, format, expected) ->
			assertEquals(text, expected, kindOf(text, format))
		}
	}

	private fun kindOf(text: String, format: String): ContentKind {
		val bytes = if (text.isEmpty()) byteArrayOf(0, 1) else text.toByteArray()
		val action = ActionRegistry.getAction(bytes, format)
		val data = parseData(
			RuntimeEnvironment.getApplication(),
			text,
			bytes,
			format,
			action
		)
		return contentKind(data.type, action, text, format)
	}
}
