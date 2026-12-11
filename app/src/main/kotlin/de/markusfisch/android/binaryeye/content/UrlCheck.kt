package de.markusfisch.android.binaryeye.content

import java.net.IDN
import java.util.Locale

enum class UrlWarning {
	// The domain contains international characters that may imitate
	// a familiar domain (homograph attack).
	INTERNATIONAL_DOMAIN,

	// There's something before an "@" that looks like a domain but
	// isn't, like in https://bank.example@attacker.example/.
	USER_INFO,

	// A backslash ends the domain early because browsers read it like
	// "/", so https://attacker.example\@bank.example/ opens
	// attacker.example.
	BACKSLASH,

	// The link points to a bare IP address.
	IP_ADDRESS,

	// A URL shortener hides the real destination.
	SHORTENER,

	// The connection isn't encrypted.
	INSECURE;

	// Warnings that should stop opening a link without asking.
	val blocksOpeningImmediately: Boolean
		get() = this != INSECURE
}

data class UrlCheck(
	// The host in its ASCII (Punycode) form.
	val host: String,
	val warnings: List<UrlWarning>
)

private val schemeRegex = "^([a-z][a-z0-9+.-]*):(//)?".toRegex(RegexOption.IGNORE_CASE)
private val colloquialRegex = "^[^\\s/?#@:]+\\.[^\\s/?#@:]{2,}([:/?#].*)?$".toRegex()

// Browsers read one to four decimal or hex parts as an IPv4 address,
// like 127.1 or 0x7f.0.0.1.
private val ipv4Regex =
	"^(0x[0-9a-f]*|\\d+)(\\.(0x[0-9a-f]*|\\d+)){0,3}$".toRegex()

// Well-known public URL shorteners and QR code redirect services.
private val shorteners = setOf(
	"bit.ly", "bitly.com", "bit.do", "buff.ly", "cutt.ly", "goo.gl",
	"is.gd", "lnkd.in", "ow.ly", "qrco.de", "rb.gy", "rebrand.ly",
	"s.id", "shorturl.at", "t.co", "t.ly", "tiny.cc", "tinyurl.com",
	"tr.ee", "u.to", "v.gd", "x.co"
)

fun checkUrl(content: String): UrlCheck? {
	var url = content.trim()
	if (url.startsWith("URL:", true)) {
		url = url.substring(4).trim()
	}
	if (url.isEmpty() || url.any { it.isWhitespace() }) {
		return null
	}
	val warnings = mutableListOf<UrlWarning>()
	val scheme = schemeRegex.find(url)
	val rest = if (scheme != null) {
		when (scheme.groupValues[1].lowercase(Locale.US)) {
			"https" -> Unit
			"http" -> warnings.add(UrlWarning.INSECURE)
			else -> return null
		}
		if (scheme.groupValues[2].isEmpty()) {
			return null
		}
		url.substring(scheme.range.last + 1)
	} else if (url.matches(colloquialRegex)) {
		// Like "example.com/path" without a scheme.
		url
	} else {
		return null
	}
	val authorityAndBackslash = rest.substringBefore('/')
		.substringBefore('?')
		.substringBefore('#')
	if (authorityAndBackslash.contains('\\')) {
		warnings.add(UrlWarning.BACKSLASH)
	}
	val authority = authorityAndBackslash.substringBefore('\\')
	if (authority.contains('@')) {
		warnings.add(UrlWarning.USER_INFO)
	}
	val hostAndPort = authority.substringAfterLast('@')
	val host = if (hostAndPort.startsWith("[")) {
		// IPv6 literal.
		warnings.add(UrlWarning.IP_ADDRESS)
		hostAndPort.substringBefore(']') + "]"
	} else {
		hostAndPort.substringBefore(':')
	}.trimEnd('.').lowercase(Locale.US)
	if (host.isEmpty()) {
		return null
	}
	val asciiHost = try {
		IDN.toASCII(host, IDN.ALLOW_UNASSIGNED)
	} catch (_: IllegalArgumentException) {
		host
	}
	if (host.any { it.code > 127 } ||
		asciiHost.split('.').any { it.startsWith("xn--") }
	) {
		warnings.add(UrlWarning.INTERNATIONAL_DOMAIN)
	}
	if (asciiHost.matches(ipv4Regex)) {
		warnings.add(UrlWarning.IP_ADDRESS)
	}
	if (asciiHost.removePrefix("www.") in shorteners) {
		warnings.add(UrlWarning.SHORTENER)
	}
	return UrlCheck(asciiHost, warnings.sorted())
}
