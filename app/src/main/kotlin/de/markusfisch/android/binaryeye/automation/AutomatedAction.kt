package de.markusfisch.android.binaryeye.automation

import android.net.Uri
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.net.urlEncode
import de.markusfisch.android.binaryeye.text.toRegexOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

const val RESULT_PLACEHOLDER = "{RESULT}"

data class AutomatedAction(
	val pattern: String,
	val type: Type,
	val format: String? = null,
	val urlTemplate: String? = null,
	val intentUriTemplate: String? = null,
	val enabled: Boolean = true
) {
	enum class Type {
		Intent, CustomIntent
	}

	private val compiledRegex: Regex? by lazy { pattern.toRegexOrNull() }

	fun matches(content: String, format: String): Boolean =
		(this.format == null || this.format == format) &&
				compiledRegex?.matches(content) == true

	fun toJson(): JSONObject = JSONObject().apply {
		put(KEY_PATTERN, pattern)
		if (!enabled) {
			put(KEY_ENABLED, false)
		}
		put(KEY_TYPE, type.name.lowercase(Locale.ROOT))
		put(KEY_FORMAT, format ?: "")
		put(KEY_URL_TEMPLATE, urlTemplate ?: "")
		put(KEY_INTENT_URI_TEMPLATE, intentUriTemplate ?: "")
	}

	companion object {
		private const val KEY_ENABLED = "enabled"
		private const val KEY_PATTERN = "pattern"
		private const val KEY_TYPE = "type"
		private const val KEY_FORMAT = "format"
		private const val KEY_URL_TEMPLATE = "url_template"
		private const val KEY_INTENT_URI_TEMPLATE = "intent_uri_template"

		fun fromJson(obj: JSONObject): AutomatedAction? {
			val pattern = obj.optString(KEY_PATTERN, "").trim()
			if (pattern.isEmpty()) {
				return null
			}
			val type = when (obj.optString(KEY_TYPE, "")) {
				"customintent" -> Type.CustomIntent
				"intent" -> Type.Intent
				"html" -> return null
				else -> Type.Intent
			}
			val format = obj.optString(KEY_FORMAT, "").trim()
			val urlTemplate = obj.optString(KEY_URL_TEMPLATE, "").trim()
			val intentUriTemplate = obj.optString(
				KEY_INTENT_URI_TEMPLATE,
				""
			).trim()
			return AutomatedAction(
				pattern = pattern,
				type = type,
				format = format.ifEmpty { null },
				urlTemplate = urlTemplate.ifEmpty { null },
				intentUriTemplate = intentUriTemplate.ifEmpty { null },
				enabled = obj.optBoolean(KEY_ENABLED, true)
			)
		}

		fun fromJsonArray(json: String): MutableList<AutomatedAction> {
			val actions = ArrayList<AutomatedAction>()
			val array = try {
				JSONArray(json)
			} catch (_: Exception) {
				JSONArray()
			}
			for (i in 0 until array.length()) {
				val obj = array.optJSONObject(i) ?: continue
				fromJson(obj)?.let { actions.add(it) }
			}
			return actions
		}

		fun toJsonArray(actions: List<AutomatedAction>): String {
			val array = JSONArray()
			actions.forEach { array.put(it.toJson()) }
			return array.toString()
		}
	}
}

fun String.buildUrl(
	scan: Scan,
	text: String = scan.text
) = buildTemplate(scan, text) { it.urlEncode() }

internal fun String.buildIntentUri(scan: Scan) =
	buildTemplate(scan, scan.text) { Uri.encode(it) }

private fun String.buildTemplate(
	scan: Scan,
	text: String,
	encode: (String) -> String
): String {
	val raw = scan.raw ?: text.toByteArray()
	return this
		.replace(RESULT_PLACEHOLDER, encode(text))
		.replace("{RESULT_BYTES}", raw.toHexString())
		.replace("{FORMAT}", encode(scan.format.name))
		// And support {CODE} from the old ZXing app, too.
		.replace("{CODE}", encode(text))
}
