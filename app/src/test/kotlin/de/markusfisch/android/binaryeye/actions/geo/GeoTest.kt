package de.markusfisch.android.binaryeye.actions.geo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoTest {
	@Test
	fun recognizesGeoUris() {
		for (uri in listOf(
			"geo:52.520008,13.404954",
			"GEO:-33.8688,151.2093",
			"geo:52.52,13.40,34",
			"geo:52.52,13.40;u=35",
			"geo:0,0?q=Alexanderplatz+Berlin",
		)) {
			assertTrue(uri, GeoAction.canExecuteOn(uri.toByteArray()))
		}
	}

	@Test
	fun rejectsInvalidCoordinates() {
		for (uri in listOf(
			"geo:91,0",
			"geo:0,181",
			"geo:north,east",
			"geo:52.52",
			"https://example.com/?geo:1,2",
		)) {
			assertFalse(uri, GeoAction.canExecuteOn(uri.toByteArray()))
		}
	}

	@Test
	fun addsMarkerQuery() {
		val location = "52.52,13.40"
		val marker = "geo:$location"
		val markerWithAccuracy = "$marker;u=35"
		val query = "geo:0,0?q=Berlin"
		assertEquals(
			"$marker?q=$location",
			GeoAction.toMapUri(marker)
		)
		assertEquals(
			"$markerWithAccuracy?q=$location",
			GeoAction.toMapUri(markerWithAccuracy)
		)
		assertEquals(
			query,
			GeoAction.toMapUri(query)
		)
		assertNull(GeoAction.toMapUri("geo:95,0"))
	}
}
