package de.markusfisch.android.binaryeye.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanSenderTest {
	@Test
	fun buildsMultipartBodyWithImage() {
		val content = "Grüße\r\nzwei Zeilen"
		val format = "QRCode"
		val boundary = "b"
		val delimiter = "--$boundary\r\n"
		val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0x0D, 0x0A, 0xFF.toByte(), 0xD9.toByte())
		val body = multipartBody(
			mapOf("content" to content, "format" to format),
			jpeg,
			boundary
		)
		val head = (
			delimiter +
				"Content-Disposition: form-data; name=\"content\"\r\n\r\n" +
				"$content\r\n" +
				delimiter +
				"Content-Disposition: form-data; name=\"format\"\r\n\r\n" +
				"$format\r\n" +
				delimiter +
				"Content-Disposition: form-data; name=\"image\"; filename=\"scan.jpg\"\r\n" +
				"Content-Type: image/jpeg\r\n\r\n"
			).toByteArray()
		val tail = "\r\n--$boundary--\r\n".toByteArray()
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
		val fullImage = "5"
		val smallImage = "6"
		assertFalse((0..4).any { isImageSendType(it.toString()) })
		assertTrue(isImageSendType(fullImage))
		assertTrue(isImageSendType(smallImage))
		assertNull(scanImageMaxSize(fullImage))
		assertEquals(1024, scanImageMaxSize(smallImage))
	}

	@Test
	fun testsBrowserUrlInTheBackground() {
		val get = "0"
		assertEquals(get, testSendType("4"))
		for (type in listOf(get, "1", "2", "3", "5", "6")) {
			assertEquals(type, testSendType(type))
		}
	}

	@Test
	fun addsOnlyTheEncodedContent() {
		assertEquals(
			"https://example.org/Book/CreateBook?query=9783753800080",
			addContent(
				"https://example.org/Book/CreateBook?query=",
				"9783753800080"
			)
		)
		assertEquals(
			"https://example.org/scan/a%26b%3Dc",
			addContent("https://example.org/scan/", "a&b=c")
		)
	}

	@Test
	fun addsScanArgumentsBeforeTheFragment() {
		val arguments = "content=abc"
		assertEquals(
			"https://example.org/scan?$arguments#results?view=full",
			buildUrl("https://example.org/scan#results?view=full", arguments)
		)
		assertEquals(
			"https://example.org/scan?key=1&$arguments#results",
			buildUrl("https://example.org/scan?key=1#results", arguments)
		)
	}

	@Test
	fun keepsImageAsSeparatePart() {
		val jpeg = byteArrayOf(1, 2, 3)
		val parts = multipartParts(mapOf("content" to "x"), jpeg, "b")
		assertEquals(3, parts.size)
		assertTrue(parts[1] === jpeg)
	}

	@Test
	fun limitsPendingUploads() {
		val limit = UploadLimit(2)
		assertTrue(limit.tryAcquire())
		assertTrue(limit.tryAcquire())
		assertFalse(limit.tryAcquire())
		limit.release()
		assertTrue(limit.tryAcquire())
		assertFalse(limit.tryAcquire())
	}

	private fun multipartBody(
		fields: Map<String, String>,
		jpeg: ByteArray?,
		boundary: String
	) = multipartParts(fields, jpeg, boundary).reduce { a, b -> a + b }
}
