package de.markusfisch.android.binaryeye.zxingcpp

import android.util.Log

/**
 * Returns null if the native decoder throws. It does so for some
 * patterns it mistakes for a barcode, which must not stop the app.
 */
internal inline fun <T> readOrNull(read: () -> T?): T? = try {
	read()
} catch (e: RuntimeException) {
	Log.w("ZxingCpp", "Decoding failed: ${e.message}")
	null
}
