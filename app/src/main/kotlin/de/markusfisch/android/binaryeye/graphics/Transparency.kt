package de.markusfisch.android.binaryeye.graphics

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.createBitmap

fun Bitmap.fixTransparency(): Bitmap {
	if (!hasAlpha()) {
		return this
	}
	val result = analyzeTransparency()
	val cfg = config
	return if (cfg != null && result.hasTransparentPixels) {
		val copy = createBitmap(
			width,
			height,
			cfg
		)
		Canvas(copy).apply {
			drawColor(result.backgroundColor)
			drawBitmap(this@fixTransparency, 0f, 0f, null)
		}
		copy
	} else {
		this
	}
}

private fun Bitmap.analyzeTransparency(): Result {
	// Read one row at a time instead of allocating another image-sized buffer.
	val pixels = IntArray(width)
	var transparent = 0
	var visible = 0
	var bright = 0
	for (y in 0 until height) {
		getPixels(pixels, 0, width, 0, y, width, 1)
		for (pixel in pixels) {
			val alpha = (pixel shr 24) and 0xff
			if (alpha < 0xff) {
				++transparent
			}
			if (alpha > 0) {
				++visible
				if (
					((pixel shr 16) and 0xff) +
					((pixel shr 8) and 0xff) +
					(pixel and 0xff) > 128
				) ++bright
			}
		}
	}
	return Result(
		transparent > 0,
		if (bright > 0 && visible / bright < 2) {
			COLOR_BLACK
		} else {
			COLOR_WHITE
		}
	)
}

private data class Result(
	val hasTransparentPixels: Boolean,
	val backgroundColor: Int
)
