package de.markusfisch.android.binaryeye.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SearchSettingsTest {
	private fun migrate(
		search: String? = null,
		product: String? = null,
		openWith: String? = null
	) = SearchSettings.read {
		mapOf(
			"default_search_url" to search,
			"product_lookup_url" to product,
			"open_with_url" to openWith
		)[it]
	}

	@Test
	fun asksWithoutSettings() {
		assertEquals(SearchSettings(), migrate())
		assertEquals(SearchSettings(), migrate("", "", ""))
	}

	@Test
	fun recognizesFormerLinks() {
		val google = "https://www.google.de/search?q="
		val both = SearchSettings(
			defaultId = SearchSettings.GOOGLE,
			productDefaultId = SearchSettings.GOOGLE
		)
		// Products were like unknown data by default.
		assertEquals(both, migrate(google))
		assertEquals(both, migrate(google, openWith = google))
		assertEquals(both.copy(productDefaultId = ""), migrate(google, "ask"))
		for ((url, id) in listOf(
			"https://world.openbeautyfacts.org/product/" to "openfacts",
			"https://world.openfoodfacts.org/product/" to "openfacts",
			"https://www.barcodelookup.com/" to "barcodelookup",
			"https://ean-suche.net/produkt/" to "eansuche"
		)) {
			assertEquals(both.copy(productDefaultId = id), migrate(google, url))
		}
	}

	@Test
	fun keepsOtherLinksAsOwn() {
		val search = "https://ean-suche.net/suche?q="
		val openWith = "https://wiki.example.com/"
		val settings = migrate(search, openWith = openWith)
		assertEquals(listOf(search, openWith), settings.links.map { it.url })
		assertEquals("wiki.example.com", settings.links.last().name)
		assertEquals(settings.links.first().id, settings.defaultId)
		assertEquals("eansuche", settings.productDefaultId)
	}

	@Test
	fun mergesOpenFactsSearchesIntoOne() {
		val search = "cgi/search.pl?search_terms="
		val settings = migrate("https://world.openpetfoodfacts.org/$search")
		assertEquals(
			"https://world.openfoodfacts.org/$search",
			settings.links.single().url
		)
	}

	@Test
	fun readsWhatWasWritten() {
		val settings = migrate(
			"https://duckduckgo.com/?q=",
			"ask",
			"https://example.com/"
		)
		val values = mutableMapOf<String, String>()
		settings.write { key, value -> values[key] = value }
		assertEquals(settings, SearchSettings.read { values[it] })
		assertTrue(settings.links.single().enabled)
	}
}
