package de.markusfisch.android.binaryeye.content

import android.net.Uri

// Returns the parameters of a link by their names in lower case, because
// links in QR codes are often in upper case. Unlike the methods of Uri,
// this works for links without slashes, and leaves plus signs as they are.
internal fun parseLinkQuery(link: String): Map<String, String> = link
	.substringAfter('?', "")
	.split('&')
	.associate {
		it.substringBefore('=').lowercase() to
				Uri.decode(it.substringAfter('=', "")).trim()
	}
	.filterValues { it.isNotEmpty() }
