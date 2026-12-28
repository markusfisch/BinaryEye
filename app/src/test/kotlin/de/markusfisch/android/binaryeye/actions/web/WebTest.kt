package de.markusfisch.android.binaryeye.actions.web

import de.markusfisch.android.binaryeye.content.PIX
import junit.framework.TestCase.assertEquals
import org.junit.Test

class WebTest {
	@Test
	fun correct() {
		val urls = listOf(
			"https://google.com",
			"https://markusfisch.de",
			"http://markusfisch.de",
			"http://www.markusfisch.de",
			"http://www.markusfisch.de/",
			"http://www.markusfisch.de/?",
			"http://www.markusfisch.de/?foo=bar",
			"https://markusfisch.de/foo",
			"https://markusfisch.de/foo#bar",
			"https://foo.example.com/",
			"http://example.com/",
		)
		for (url in urls) {
			assertEquals(url, resolve(url))
		}
	}

	@Test
	fun colloquial() {
		val urls = listOf(
			"google.com",
			"GOOGLE.com",
			"GOOGLE.COM",
			" foo.com",
			"foo.com ",
			" foo.com ",
			"  foo.com ",
			"foo.com",
			"foo.com/bar",
			"foo.com?bar",
			"foo.com#bar",
		)
		for (url in urls) {
			assertEquals(url, resolve(url))
		}
	}


	@Test
	fun paymentCodeIsNoUrl() {
		assertEquals(null, resolve(PIX))
	}

	@Test
	fun noUrls() {
		val urls = listOf(
			"",
			"foo",
			"foo . bar",
			"exa mple.com",
			"example.co m",
			"some string",
			"some string.",
			".foo",
			"..foo",
			"...foo",
			"foo.",
			"foo..",
			"foo...",
			"foo. foo",
		)
		for (url in urls) {
			assertEquals(null, resolve(url))
		}
	}

	@Test
	fun acceptAnyHostWithScheme() {
		listOf(
			"http://192.168.0.1/login",
			"https://10.0.0.1:8443",
			"http://[::1]/",
			"http://localhost:8080/path",
			"http://fritz/"
		).forEach { assertEquals(it, resolve(it)) }
	}

	@Test
	fun acceptUpperCaseScheme() {
		listOf(
			"HTTPS://EXAMPLE.COM",
			"HTTP://EXAMPLE.COM/PATH?A=B",
			"Https://example.com",
			"HTTP://192.168.0.1/LOGIN",
			"url:HTTPS://EXAMPLE.COM"
		).forEach { assertEquals(it, resolve(it)) }
	}

	@Test
	fun rejectSchemeWithoutHost() {
		listOf(
			"http://",
			"http:///path",
			"http://192.168.0.1 and more",
			"192.168.0.1"
		).forEach { assertEquals(null, resolve(it)) }
	}
}

private fun resolve(s: String) = if (
	WebAction.canExecuteOn(s.toByteArray())
) s else null
