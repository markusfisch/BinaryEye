package de.markusfisch.android.binaryeye.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlCheckTest {
	private fun warnings(url: String) = checkUrl(url)?.warnings

	@Test
	fun acceptsPlainHttpsUrl() {
		val check = checkUrl("https://www.example.com/path?q=1#top")
		assertEquals("www.example.com", check?.host)
		assertEquals(emptyList<UrlWarning>(), check?.warnings)
	}

	@Test
	fun ignoresNonWebContent() {
		assertNull(checkUrl("mailto:jane@example.com"))
		assertNull(checkUrl("WIFI:T:WPA;S:Net;P:secret;;"))
		assertNull(checkUrl("tel:+49123"))
		assertNull(checkUrl("Just some text."))
		assertNull(checkUrl("jane@example.com"))
	}

	@Test
	fun flagsInsecureConnections() {
		assertEquals(listOf(UrlWarning.INSECURE), warnings("http://example.com"))
		assertFalse(UrlWarning.INSECURE.blocksOpeningImmediately)
	}

	@Test
	fun doesNotFlagColloquialUrlsAsInsecure() {
		val check = checkUrl("URL: example.com/menu")
		assertEquals("example.com", check?.host)
		assertEquals(emptyList<UrlWarning>(), check?.warnings)
	}

	@Test
	fun flagsInternationalDomains() {
		// Cyrillic "а" instead of Latin "a".
		val check = checkUrl("https://аpple.com/login")
		assertEquals("xn--pple-43d.com", check?.host)
		assertEquals(listOf(UrlWarning.INTERNATIONAL_DOMAIN), check?.warnings)
		assertEquals(
			listOf(UrlWarning.INTERNATIONAL_DOMAIN),
			warnings("https://xn--pple-43d.com/")
		)
		assertTrue(UrlWarning.INTERNATIONAL_DOMAIN.blocksOpeningImmediately)
	}

	@Test
	fun flagsUserInfoAndShowsRealHost() {
		val check = checkUrl("https://bank.example.com@evil.example/")
		assertEquals("evil.example", check?.host)
		assertEquals(listOf(UrlWarning.USER_INFO), check?.warnings)
	}

	@Test
	fun flagsBackslashAndShowsRealHost() {
		// Browsers open evil.example here, not mybank.com.
		val check = checkUrl("https://evil.example\\@mybank.com/login")
		assertEquals("evil.example", check?.host)
		assertEquals(listOf(UrlWarning.BACKSLASH), check?.warnings)
		assertEquals(
			"evil.example",
			checkUrl("https://evil.example\\.mybank.com/")?.host
		)
		assertEquals(
			listOf(UrlWarning.BACKSLASH),
			warnings("evil.example\\.mybank.com")
		)
		// Backslashes after the domain are harmless.
		assertEquals(
			emptyList<UrlWarning>(),
			warnings("https://example.com/a\\b?c=\\")
		)
		assertTrue(UrlWarning.BACKSLASH.blocksOpeningImmediately)
	}

	@Test
	fun flagsIpAddresses() {
		assertEquals(
			listOf(UrlWarning.IP_ADDRESS),
			warnings("https://192.168.1.1:8443/admin")
		)
		assertEquals(
			listOf(UrlWarning.IP_ADDRESS),
			warnings("https://[2001:db8::1]/")
		)
		assertEquals(
			listOf(UrlWarning.IP_ADDRESS),
			warnings("https://3232235777/")
		)
		for (url in listOf(
			"https://127.1/",
			"https://10.0.1/",
			"https://0x7f.0.0.1/",
			"https://0xC0.0xA8.1.1/login",
			"https://0300.0250.1.1/",
		)) {
			assertEquals(url, listOf(UrlWarning.IP_ADDRESS), warnings(url))
		}
		// Domains with digits aren't addresses.
		assertEquals(emptyList<UrlWarning>(), warnings("https://1.example.com/"))
		assertEquals(emptyList<UrlWarning>(), warnings("https://0xabc.de/"))
	}

	@Test
	fun flagsShorteners() {
		assertEquals(
			listOf(UrlWarning.SHORTENER, UrlWarning.INSECURE),
			warnings("http://bit.ly/abc")
		)
		assertEquals(
			listOf(UrlWarning.SHORTENER),
			warnings("https://www.tinyurl.com/abc")
		)
		assertEquals(emptyList<UrlWarning>(), warnings("https://notbit.ly/abc"))
	}
}
