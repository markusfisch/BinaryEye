package de.markusfisch.android.binaryeye.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream

internal const val SMALL_SCAN_IMAGE_SIZE = 1024

/** Returns the frame as an upright JPEG, at most maxSize pixels long. */
internal fun ImageProxy.encodeScanImage(maxSize: Int? = null): Result<ByteArray> = try {
	val frame = toBitmap()
	try {
		val upright = frame.upright(imageInfo.rotationDegrees, maxSize)
		try {
			val output = ByteArrayOutputStream()
			check(upright.compress(Bitmap.CompressFormat.JPEG, 90, output))
			Result.success(output.toByteArray())
		} finally {
			if (upright !== frame) {
				upright.recycle()
			}
		}
	} finally {
		frame.recycle()
	}
} catch (e: RuntimeException) {
	Result.failure(e)
} catch (e: OutOfMemoryError) {
	Result.failure(e)
}

/** Scales and rotates in one step; returns this bitmap if neither is needed. */
internal fun Bitmap.upright(rotationDegrees: Int, maxSize: Int? = null): Bitmap {
	val longest = maxOf(width, height)
	val scale = if (maxSize != null && longest > maxSize) {
		maxSize.toFloat() / longest
	} else {
		1f
	}
	if (scale == 1f && rotationDegrees % 360 == 0) {
		return this
	}
	val matrix = Matrix().apply {
		setScale(scale, scale)
		postRotate(rotationDegrees.toFloat())
	}
	return Bitmap.createBitmap(this, 0, 0, width, height, matrix, scale != 1f)
}
