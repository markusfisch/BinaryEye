package de.markusfisch.android.binaryeye.actions.product

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.search.search
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat

internal val productFormats = setOf(
	BarcodeFormat.EAN8,
	BarcodeFormat.EAN13,
	BarcodeFormat.UPCA,
	BarcodeFormat.UPCE
).map { it.name }

object ProductAction : Action() {
	override val iconResId: Int = R.drawable.ic_action_product
	override val titleResId: Int = R.string.product_lookup_show

	override fun canExecuteOn(data: ByteArray): Boolean =
		canExecuteOn(data, null)

	override fun canExecuteOn(data: ByteArray, format: String?): Boolean =
		// The digits of other codes just may happen to be a GTIN, which
		// only matters if products are looked up somewhere else.
		(format in productFormats || prefs.searchSettings.run {
			productDefaultId != defaultId
		}) && gtinOf(String(data), format) != null

	override suspend fun execute(context: Context, data: ByteArray) =
		execute(context, data, null)

	override suspend fun execute(
		context: Context,
		data: ByteArray,
		format: String?
	): Boolean = context.search(
		String(data),
		format,
		prefs.searchSettings.productDefaultId
	)
}

// Returns the GTIN to look up if the content is a GTIN-8, -12, -13 or
// -14 with a valid check digit, or a UPC-E code, which is expanded to
// its UPC-A form. Eight digits can be either, so the format decides
// if it's known.
internal fun gtinOf(content: String, format: String? = null): String? {
	val code = content.trim()
	if (!code.all { it in '0'..'9' }) {
		return null
	}
	return when (code.length) {
		8 -> when {
			format == BarcodeFormat.UPCE.name -> code.expandUpcE()
				?.takeIf { it.hasValidCheckDigit() }

			format == BarcodeFormat.EAN8.name || code.hasValidCheckDigit() ->
				code.takeIf { it.hasValidCheckDigit() }

			else -> code.expandUpcE()?.takeIf { it.hasValidCheckDigit() }
		}

		12, 13, 14 -> code.takeIf { it.hasValidCheckDigit() }
		else -> null
	}
}

// Expects digits only.
internal fun String.hasValidCheckDigit(): Boolean {
	var sum = 0
	// Weights alternate 3, 1, 3, … from the right, starting left of the
	// check digit.
	for (i in 0 until length - 1) {
		val digit = this[length - 2 - i] - '0'
		sum += if (i % 2 == 0) digit * 3 else digit
	}
	return (10 - sum % 10) % 10 == last() - '0'
}

private fun String.expandUpcE(): String? {
	val system = this[0]
	if (system != '0' && system != '1') {
		return null
	}
	val d = substring(1, 7)
	val check = this[7]
	val body = when (d[5]) {
		'0', '1', '2' -> "${d[0]}${d[1]}${d[5]}0000${d[2]}${d[3]}${d[4]}"
		'3' -> "${d[0]}${d[1]}${d[2]}00000${d[3]}${d[4]}"
		'4' -> "${d[0]}${d[1]}${d[2]}${d[3]}00000${d[4]}"
		else -> "${d[0]}${d[1]}${d[2]}${d[3]}${d[4]}0000${d[5]}"
	}
	return "$system$body$check"
}
