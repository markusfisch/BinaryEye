package de.markusfisch.android.binaryeye.search

/** The settings of the search as they are saved in a profile. */
data class SearchSettings(
	// JSON, see SearchTarget.
	val targets: String = "[]",
	// The IDs of the targets for the main button. Empty to ask.
	val defaultId: String = "",
	val productDefaultId: String = ""
) {
	val links: List<SearchTarget>
		get() = SearchTarget.fromJsonArray(targets)

	fun write(put: (String, String) -> Unit) {
		put(TARGETS, targets)
		put(DEFAULT_ID, defaultId)
		put(PRODUCT_DEFAULT_ID, productDefaultId)
	}

	companion object {
		private const val TARGETS = "search_targets"
		private const val DEFAULT_ID = "search_default"
		private const val PRODUCT_DEFAULT_ID = "search_product_default"
		const val GOOGLE = "google"

		// There were three settings before.
		private const val DEFAULT_SEARCH_URL = "default_search_url"
		private const val PRODUCT_LOOKUP_URL = "product_lookup_url"
		private const val OPEN_WITH_URL = "open_with_url"
		private const val PRODUCT_LOOKUP_ASK = "ask"

		// The links depend on the language, and changed over time.
		private val engines = mapOf(
			GOOGLE to """https://www\.google\.[a-z.]+/search\?q=""",
			"brave" to """https://search\.brave\.com/search\?q=""",
			"duckduckgo" to """https://duckduckgo\.com/\?q=""",
			"qwant" to """https://www\.qwant\.com/\?q=""",
			"bing" to """https://bing\.com/\?q=""",
			"yandex" to """https://yandex\.[a-z.]+/(search/)?\?(q|text)=""",
			"ebay" to """https://www\.ebay\.[a-z.]+/sch/i\.html\?_nkw=""",
			"amazon" to """https://www\.amazon\.[a-z.]+/s\?k="""
		).mapValues { it.value.toRegex() }
		private val databases = mapOf(
			"openfacts" to """https://world\.open(food|beauty|petfood|products)facts\.org/.*""",
			"barcodelookup" to """https://www\.barcodelookup\.com/""",
			"eansuche" to """https://ean-suche\.net/.*"""
		).mapValues { it.value.toRegex() }

		/** Reads the settings with a function that returns the value for
		 * a key, or null if there is none. */
		fun read(get: (String) -> String?): SearchSettings {
			val targets = get(TARGETS) ?: return migrate(
				get(DEFAULT_SEARCH_URL).orEmpty(),
				get(PRODUCT_LOOKUP_URL).orEmpty(),
				get(OPEN_WITH_URL).orEmpty()
			)
			return SearchSettings(
				targets,
				get(DEFAULT_ID).orEmpty(),
				get(PRODUCT_DEFAULT_ID).orEmpty()
			)
		}

		private fun migrate(
			searchUrl: String,
			productUrl: String,
			openWithUrl: String
		): SearchSettings {
			val otherUrl = migrateOpenFactsUrl(searchUrl)
			val links = listOf(otherUrl, openWithUrl)
				.filter { it.isNotEmpty() && engines.idOf(it) == null }
				.distinct()
				.map { SearchTarget.link("", it) }
			val defaultId = engines.idOf(searchUrl)
				?: links.find { it.url == otherUrl }?.id.orEmpty()
			return SearchSettings(
				SearchTarget.toJsonArray(links),
				defaultId,
				when (productUrl) {
					// Products were like any other content.
					"" -> databases.idOf(otherUrl) ?: defaultId
					PRODUCT_LOOKUP_ASK -> ""
					else -> databases.idOf(productUrl).orEmpty()
				}
			)
		}

		// The Open Facts sites redirect to each other.
		private fun migrateOpenFactsUrl(url: String) = url.replace(
			"""^https://world\.open(beauty|petfood|products)facts\.org/""".toRegex(),
			"https://world.openfoodfacts.org/"
		)

		private fun Map<String, Regex>.idOf(url: String) =
			entries.find { it.value.matches(url) }?.key
	}
}
