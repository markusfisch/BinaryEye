package de.markusfisch.android.binaryeye.content

import android.os.Build
import java.util.Currency
import java.util.Locale

// Returns the code of a currency for its number in ISO 4217, or the number
// if there's none. Android doesn't know the numbers before Nougat.
internal fun currencyCode(number: String, country: String = ""): String {
	if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
		return number
	}
	val numericCode = number.toIntOrNull()?.takeIf { it > 0 }
	val currencies = Currency.getAvailableCurrencies().filter {
		it.numericCode == numericCode
	}
	// A currency may share its number with the one it replaced.
	val currency = currencies.singleOrNull() ?: currencies.find {
		it == currencyOf(country)
	}
	return currency?.currencyCode ?: number
}

private fun currencyOf(country: String): Currency? = try {
	Currency.getInstance(Locale("", country))
} catch (_: IllegalArgumentException) {
	null
}
