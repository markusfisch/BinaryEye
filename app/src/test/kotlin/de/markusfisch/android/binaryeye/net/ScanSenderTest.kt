package de.markusfisch.android.binaryeye.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanSenderTest {
	@Test
	fun buildsMultipartBodyWithImage() {
		val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x0D, 0x0A, 0xFF.toByte(), 0xD9.toByte())
		val body = multipartBody(
			mapOf("content" to "Grüße\r\nzwei Zeilen", "format" to "QRCode"),
			jpeg,
			"b"
		)
		val head = (
			"--b\r\n" +
				"Content-Disposition: form-data; name=\"content\"\r\n\r\n" +
				"Grüße\r\nzwei Zeilen\r\n" +
				"--b\r\n" +
				"Content-Disposition: form-data; name=\"format\"\r\n\r\n" +
				"QRCode\r\n" +
				"--b\r\n" +
				"Content-Disposition: form-data; name=\"image\"; filename=\"scan.jpg\"\r\n" +
				"Content-Type: image/jpeg\r\n\r\n"
			).toByteArray()
		val tail = "\r\n--b--\r\n".toByteArray()
		assertEquals(
			(head + jpeg + tail).toList(),
			body.toList()
		)
	}

	@Test
	fun buildsMultipartBodyWithoutImage() {
		assertEquals(
			"--b\r\nContent-Disposition: form-data; name=\"content\"\r\n\r\n" +
				"x\r\n--b--\r\n",
			String(multipartBody(mapOf("content" to "x"), null, "b"))
		)
	}

	@Test
	fun onlyMultipartTypesSendImages() {
		assertFalse((0..4).any { isImageSendType(it.toString()) })
		assertTrue(isImageSendType("5"))
		assertTrue(isImageSendType("6"))
		assertNull(scanImageMaxSize("5"))
		assertEquals(1024, scanImageMaxSize("6"))
	}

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
