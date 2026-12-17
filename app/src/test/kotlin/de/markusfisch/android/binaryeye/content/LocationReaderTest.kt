package de.markusfisch.android.binaryeye.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocationReaderTest {
	private fun assertLocation(
		latitude: String,
		longitude: String,
		text: String
	) = assertEquals(
		text,
		mapOf(KEY_LATITUDE to latitude, KEY_LONGITUDE to longitude),
		readLocationForForm(text)
	)

	@Test
	fun readsGeoUris() {
		assertLocation("52.520008", "13.404954", "geo:52.520008,13.404954")
		assertLocation("-33.8688", "151.2093", " GEO:-33.8688,151.2093,34;u=35\n")
		assertLocation("52.52", "13", "geo:52.52,13?z=17")
		assertLocation("0", "0", "geo:0,0")
	}

	@Test
	fun readsCoordinates() {
		val latitude = "52.520008"
		val longitude = "13.404954"
		assertLocation(latitude, longitude, "$latitude, $longitude")
		assertLocation(latitude, "-$longitude", "$latitude,-$longitude")
		assertLocation(latitude, longitude, "$latitude $longitude\n")
		assertLocation(latitude, longitude, "52,520008, 13,404954")
		assertLocation(latitude, longitude, "52,520008; 13,404954")
	}

	@Test
	fun ignoresEverythingElse() {
		for (text in listOf(
			"",
			"Hello",
			"52.520008",
			"52,520008",
			"52, 13",
			"91.0, 13.4",
			"52.5, 181.0",
			"geo:91,0",
			"geo:0,0?q=Berlin",
			"52.52, 13.40, 34.0",
			"Berlin 52.52, 13.40",
			"https://maps.app.goo.gl/abc",
			"https://www.google.com/maps/@52.52,13.40,15z"
		)) {
			assertNull(text, readLocationForForm(text))
		}
	}
}
