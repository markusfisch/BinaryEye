package de.markusfisch.android.binaryeye.actions.geo

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.IntentAction

object GeoAction : IntentAction() {
	// RFC 5870 with an optional query like Android uses it.
	private val geoRegex =
		"""^geo:([+-]?\d+(?:\.\d+)?),([+-]?\d+(?:\.\d+)?)(?:,[+-]?\d+(?:\.\d+)?)?(?:;[^?]*)?(\?.*)?$""".toRegex(
			RegexOption.IGNORE_CASE
		)

	override val iconResId: Int = R.drawable.ic_action_location
	override val titleResId: Int = R.string.geo_show
	override val errorMsg: Int = R.string.geo_error

	override fun canExecuteOn(data: ByteArray): Boolean =
		parse(String(data).trim()) != null

	override suspend fun createIntent(
		context: Context,
		data: ByteArray
	): Intent? {
		val uri = toMapUri(String(data).trim()) ?: return null
		return Intent(Intent.ACTION_VIEW, uri.toUri())
	}

	// Most map apps only center the map for a bare geo URI, so add
	// the coordinates as query to get a marker.
	internal fun toMapUri(content: String): String? {
		val match = parse(content) ?: return null
		val (latitude, longitude, query) = match.destructured
		return if (query.isEmpty()) {
			"$content?q=$latitude,$longitude"
		} else {
			content
		}
	}

	internal fun parse(content: String): MatchResult? {
		val match = geoRegex.matchEntire(content) ?: return null
		val latitude = match.groupValues[1].toDouble()
		val longitude = match.groupValues[2].toDouble()
		return if (latitude in -90.0..90.0 && longitude in -180.0..180.0) {
			match
		} else {
			null
		}
	}
}
