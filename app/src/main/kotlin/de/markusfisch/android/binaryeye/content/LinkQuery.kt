package de.markusfisch.android.binaryeye.content

import android.net.Uri

internal fun hasAmbiguousPaymentQuery(text: String): Boolean {
	val link = text.trim()
	return when {
		link.startsWith(UpiPaymentParser.SCHEME, ignoreCase = true) ->
			parseLinkQuery(link) == null

		link.startsWith(BitcoinPaymentParser.SCHEME, ignoreCase = true) ->
			BitcoinPaymentParser.parseQuery(link) == null

		link.startsWith(NanoPaymentParser.SCHEME, ignoreCase = true) ->
			NanoPaymentParser.parseQuery(link) == null

		else -> false
	}
}

// Returns the parameters of a link by their names in lower case, because
// links in QR codes are often in upper case. Unlike the methods of Uri,
// this works for links without slashes, and leaves plus signs as they are.
// Returns null if a unique name is repeated. By default, all are unique.
internal fun parseLinkQuery(
	link: String,
	uniqueNameOf: (String) -> String? = { it }
): Map<String, String>? {
	val fields = mutableMapOf<String, String>()
	val uniqueNames = mutableSetOf<String>()
	for (part in link.substringAfter('?', "").split('&')) {
		if (part.isEmpty()) {
			continue
		}
		val key = Uri.decode(part.substringBefore('=')).lowercase()
		// Wallets may use the first or the last occurrence. Check before
		// dropping empty values so they cannot mask another occurrence.
		val uniqueName = uniqueNameOf(key)
		if (uniqueName != null && !uniqueNames.add(uniqueName)) {
			return null
		}
		fields[key] = Uri.decode(part.substringAfter('=', "")).trim()
	}
	return fields.filterValues { it.isNotEmpty() }
}
