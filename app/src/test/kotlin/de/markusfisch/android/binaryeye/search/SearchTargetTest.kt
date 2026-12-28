package de.markusfisch.android.binaryeye.search

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SearchTargetTest {
	private val builtIn = listOf("a", "b", "c").map {
		SearchTarget(it, SearchKind.ENGINE, it, "https://$it.example.com/?q=")
	}

	@Test
	fun putsContentIntoLink() {
		val content = "a b&c"
		val encoded = "a%20b%26c"
		val url = "https://example.com/"
		assertEquals(url + encoded, SearchTarget.link("", url).urlFor(content))
		assertEquals(
			"$url$encoded/edit",
			SearchTarget.link("", "$url{RESULT}/edit").urlFor(content)
		)
	}

	@Test
	fun keepsOrderAndAddsNewBuiltInTargets() {
		val link = SearchTarget.link("Wiki", "https://example.com/", true)
		val saved = listOf(builtIn[2], link, builtIn[0].copy(enabled = false))
		assertEquals(
			saved + builtIn[1],
			SearchTarget.fromJsonArray(SearchTarget.toJsonArray(saved), builtIn)
		)
		assertEquals(builtIn, SearchTarget.fromJsonArray("invalid", builtIn))
	}

	@Test
	fun ignoresUnavailableDefault() {
		val product = builtIn[0].copy(productsOnly = true)
		val disabled = builtIn[1].copy(enabled = false)
		val targets = listOf(product, disabled)
		assertEquals(product, targets.findDefault(product.id, true))
		assertNull(targets.findDefault(product.id, false))
		assertNull(targets.findDefault(disabled.id, false))
		assertNull(targets.findDefault("", false))
	}

	@Test
	@Config(qualifiers = "de")
	fun hasLinksInGerman() = assertResourcesMatch()

	@Test
	@Config(qualifiers = "tr")
	fun hasLinksInTurkish() = assertResourcesMatch()

	@Test
	@Config(qualifiers = "fa")
	fun hasLinksInPersian() = assertResourcesMatch()

	@Test
	fun hasLinksInEnglish() = assertResourcesMatch()

	// Former settings only have the link, in any language.
	private fun assertResourcesMatch() {
		val context = RuntimeEnvironment.getApplication()
		val original = prefs.searchSettings
		prefs.searchSettings = SearchSettings()
		try {
			val targets = context.searchTargets()
			for (kind in listOf(SearchKind.PRODUCT, SearchKind.ENGINE, SearchKind.AI)) {
				assertTrue(targets.any { it.kind == kind })
			}
			for (target in targets.filter { it.kind == SearchKind.ENGINE }) {
				assertEquals(
					target.id,
					SearchSettings.read {
						target.url.takeIf { _ -> it == "default_search_url" }
					}.defaultId
				)
			}
			for ((names, urls) in listOf(
				R.array.search_engines_names to R.array.search_engines_values,
				R.array.product_lookup_names to R.array.product_lookup_values
			)) {
				assertEquals(
					context.resources.getStringArray(names).size,
					context.resources.getStringArray(urls).size
				)
			}
		} finally {
			prefs.searchSettings = original
		}
	}
}
