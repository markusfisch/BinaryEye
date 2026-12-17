package de.markusfisch.android.binaryeye.net

import com.sun.net.httpserver.HttpServer
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
class ScanSenderRedirectTest {
	private data class Hit(val path: String, val method: String, val body: ByteArray)

	private lateinit var server: HttpServer
	private lateinit var base: String
	private val hits = CopyOnWriteArrayList<Hit>()
	private val scan = Scan("ä & x", null, BarcodeFormat.QRCode)

	@Before
	fun startServer() {
		val loop = "/loop"
		server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
		base = "http://127.0.0.1:${server.address.port}"
		server.createContext("/") { exchange ->
			val path = exchange.requestURI.path
			hits.add(
				Hit(
					path,
					exchange.requestMethod,
					exchange.requestBody.use { it.readBytes() }
				)
			)
			val code = when (path) {
				"/301" -> 301
				"/302" -> 302
				"/303" -> 303
				"/307" -> 307
				"/308" -> 308
				loop -> 302
				else -> 200
			}
			if (code != 200) {
				exchange.responseHeaders.add(
					"Location",
					if (path == loop) loop else "/target"
				)
			}
			exchange.sendResponseHeaders(code, -1)
			exchange.close()
		}
		server.start()
	}

	@After
	fun stopServer() {
		server.stop(0)
	}

	@Test
	fun resendsMultipartImageAfterRedirect() {
		val post = "POST"
		val jpeg = ByteArray(100_000) { it.toByte() }
		for (code in listOf(301, 302, 307, 308)) {
			hits.clear()
			assertEquals(200, scan.send("$base/$code", "5", emptyMap(), jpeg)?.code)
			assertEquals(listOf("/$code", "/target"), hits.map { it.path })
			assertEquals(listOf(post, post), hits.map { it.method })
			// Every request gets a new boundary.
			assertEquals(withoutBoundary(hits[0].body), withoutBoundary(hits[1].body))
			assertTrue(withoutBoundary(hits[1].body).contains(String(jpeg, Charsets.ISO_8859_1)))
		}
	}

	@Test
	fun resendsFormAndJsonAfterRedirect() {
		val post = "POST"
		for (type in listOf("2", "3")) {
			hits.clear()
			assertEquals(200, scan.send("$base/301", type, emptyMap(), null)?.code)
			assertEquals(listOf(post, post), hits.map { it.method })
			assertArrayEquals(hits[0].body, hits[1].body)
			assertTrue(String(hits[1].body).contains("QRCode"))
		}
	}

	@Test
	fun fetchesResultWithoutBodyAfterSeeOther() {
		assertEquals(200, scan.send("$base/303", "3", emptyMap(), null)?.code)
		assertEquals(listOf("POST", "GET"), hits.map { it.method })
		assertEquals(0, hits[1].body.size)
	}

	@Test
	fun stopsFollowingEndlessRedirects() {
		assertEquals(302, scan.send("$base/loop", "2", emptyMap(), null)?.code)
		assertEquals(6, hits.size)
	}

	private fun withoutBoundary(body: ByteArray) = String(body, Charsets.ISO_8859_1)
		.replace("BinaryEye-[0-9a-f-]{36}".toRegex(), "")

	@Test
	fun resolvesOnlySafeRedirectTargets() {
		val path = "/x"
		val target = "https://example.com$path"
		val http = URL("http://example.com/a/b")
		val https = URL("https://example.com/a/b")
		assertEquals("http://example.com/a/c", redirectTarget(http, 301, "c"))
		assertEquals(target, redirectTarget(http, 302, target))
		assertEquals("https://other.example/", redirectTarget(https, 308, "//other.example/"))
		assertNull(redirectTarget(https, 301, "http://example.com/"))
		assertNull(redirectTarget(http, 301, "ftp://example.com/"))
		assertNull(redirectTarget(http, 301, null))
		assertNull(redirectTarget(http, 304, path))
		assertNull(redirectTarget(http, 200, path))
	}
}
