package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.actions.geo.GeoAction

// Decimals are mandatory to tell "52.52,13.40" from "52,52".
private const val COORDINATE = """([+-]?\d{1,3}[.,]\d+)"""
private val coordinatesRegex =
	"""^$COORDINATE(?:\s*[,;]\s*|\s+)$COORDINATE$""".toRegex()

// Reads the fields of the location form from a geo: URI or a pair of
// decimal coordinates, like the ones map apps copy. Returns null if the
// text is anything else.
fun readLocationForForm(text: String): Map<String, String>? {
	val content = text.trim()
	val match = GeoAction.parse(content) ?: coordinatesRegex.matchEntire(
		content
	) ?: return null
	val latitude = match.groupValues[1].replace(',', '.')
	val longitude = match.groupValues[2].replace(',', '.')
	if (latitude.toDouble() !in -90.0..90.0 ||
		longitude.toDouble() !in -180.0..180.0
	) {
		return null
	}
	// In "geo:0,0?q=Berlin" the query is the location.
	if (match.groupValues.getOrElse(3) { "" }.isNotEmpty() &&
		latitude.toDouble() == 0.0 && longitude.toDouble() == 0.0
	) {
		return null
	}
	return mapOf(KEY_LATITUDE to latitude, KEY_LONGITUDE to longitude)
}
