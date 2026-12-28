package de.markusfisch.android.binaryeye.search

import android.content.Context
import android.net.Uri
import androidx.annotation.ArrayRes
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.automation.RESULT_PLACEHOLDER
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class SearchKind(
	@StringRes val titleResId: Int,
	@DrawableRes val iconResId: Int
) {
	PRODUCT(R.string.search_product_databases, R.drawable.ic_action_product),
	LINK(R.string.search_links, R.drawable.ic_action_link),
	ENGINE(R.string.search_engines, R.drawable.ic_action_search),
	AI(R.string.search_ai, R.drawable.ic_action_ai)
}

/** Where the content of a barcode can be looked up. */
data class SearchTarget(
	val id: String,
	val kind: SearchKind,
	val name: String,
	val url: String,
	val productsOnly: Boolean = false,
	val enabled: Boolean = true
) {
	fun urlFor(content: String): String {
		// Unlike "+", "%20" is a space everywhere in a URL.
		val encoded = Uri.encode(content)
		return if (RESULT_PLACEHOLDER in url) {
			url.replace(RESULT_PLACEHOLDER, encoded)
		} else {
			url + encoded
		}
	}

	// The names and links of the others come from the resources.
	fun toJson(): JSONObject = JSONObject().apply {
		put(KEY_ID, id)
		put(KEY_ENABLED, enabled)
		if (kind == SearchKind.LINK) {
			put(KEY_NAME, name)
			put(KEY_URL, url)
			put(KEY_PRODUCTS_ONLY, productsOnly)
		}
	}

	companion object {
		private const val KEY_ID = "id"
		private const val KEY_ENABLED = "enabled"
		private const val KEY_NAME = "name"
		private const val KEY_URL = "url"
		private const val KEY_PRODUCTS_ONLY = "products_only"

		fun link(
			name: String,
			url: String,
			productsOnly: Boolean = false
		) = SearchTarget(
			UUID.randomUUID().toString(),
			SearchKind.LINK,
			name.ifEmpty { url.toUri().host ?: url },
			url,
			productsOnly
		)

		fun toJsonArray(targets: List<SearchTarget>): String =
			JSONArray(targets.map { it.toJson() }).toString()

		/** Returns the saved targets in the saved order, followed by the
		 * built-in ones that haven't been saved yet. */
		fun fromJsonArray(
			json: String,
			builtIn: List<SearchTarget> = emptyList()
		): List<SearchTarget> {
			val array = try {
				JSONArray(json)
			} catch (_: Exception) {
				JSONArray()
			}
			val saved = (0 until array.length())
				.mapNotNull { array.optJSONObject(it) }
				.mapNotNull { fromJson(it, builtIn) }
				.distinctBy { it.id }
			val ids = saved.map { it.id }
			return saved + builtIn.filterNot { it.id in ids }
		}

		private fun fromJson(
			obj: JSONObject,
			builtIn: List<SearchTarget>
		): SearchTarget? {
			val id = obj.optString(KEY_ID)
			val url = obj.optString(KEY_URL)
			val target = builtIn.find { it.id == id } ?: if (
				id.isEmpty() || url.isEmpty()
			) {
				return null
			} else {
				link(
					obj.optString(KEY_NAME),
					url,
					obj.optBoolean(KEY_PRODUCTS_ONLY)
				).copy(id = id)
			}
			return target.copy(enabled = obj.optBoolean(KEY_ENABLED, true))
		}
	}
}

fun Context.searchTargets(): List<SearchTarget> = SearchTarget.fromJsonArray(
	prefs.searchSettings.targets,
	builtInTargets(
		SearchKind.PRODUCT,
		R.array.product_lookup_ids,
		R.array.product_lookup_names,
		R.array.product_lookup_values
	) + builtInTargets(
		SearchKind.ENGINE,
		R.array.search_engines_ids,
		R.array.search_engines_names,
		R.array.search_engines_values
	) + builtInTargets(
		SearchKind.AI,
		R.array.search_ai_ids,
		R.array.search_ai_names,
		R.array.search_ai_values
	)
)

fun saveSearchTargets(targets: List<SearchTarget>) {
	prefs.searchSettings = prefs.searchSettings.copy(
		targets = SearchTarget.toJsonArray(targets)
	)
}

private fun Context.builtInTargets(
	kind: SearchKind,
	@ArrayRes ids: Int,
	@ArrayRes names: Int,
	@ArrayRes urls: Int
): List<SearchTarget> {
	val nameList = resources.getStringArray(names)
	val urlList = resources.getStringArray(urls)
	return resources.getStringArray(ids).mapIndexed { index, id ->
		SearchTarget(
			id,
			kind,
			nameList[index],
			urlList[index],
			productsOnly = kind == SearchKind.PRODUCT
		)
	}
}

/** What the main button uses, or null to ask. */
fun List<SearchTarget>.findDefault(id: String, forProducts: Boolean) = find {
	it.id == id && it.enabled && (forProducts || !it.productsOnly)
}
