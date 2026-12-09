package de.markusfisch.android.binaryeye.graphics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val IMAGE_TARGET_SIZE = 1024
private const val MAX_IMAGE_FILE_SIZE = 64 * 1024 * 1024

// Formats BitmapRegionDecoder supports. HEIF needs API 28, like decoding it at all.
private val REGION_IMAGE_TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/heif")

internal fun Context.openImageUri(uri: Uri): ImportedImage? = try {
	val file = File.createTempFile("image-import-", null, cacheDir)
	try {
		if (copyImageUri(uri, file)) file.decodeSampledImage() else null
	} finally {
		file.delete()
	}
} catch (_: IOException) {
	null
} catch (_: SecurityException) {
	null
} catch (_: IllegalArgumentException) {
	null
} catch (_: OutOfMemoryError) {
	null
}

private fun Context.copyImageUri(uri: Uri, file: File): Boolean {
	val stream = contentResolver.openInputStream(uri) ?: return false
	return stream.use { input ->
		file.outputStream().use { output ->
			val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
			var remaining = MAX_IMAGE_FILE_SIZE
			while (remaining > 0) {
				val count = input.read(buffer, 0, min(buffer.size, remaining))
				if (count < 0) {
					return true
				}
				output.write(buffer, 0, count)
				remaining -= count
			}
			input.read() < 0
		}
	}
}

private fun File.decodeSampledImage(): ImportedImage? {
	val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
	BitmapFactory.decodeFile(path, options)
	if (options.outWidth <= 0 || options.outHeight <= 0) {
		return null
	}
	val width = options.outWidth
	val height = options.outHeight
	val mimeType = options.outMimeType
	val sample = calculateInSampleSize(width, height)
	options.inSampleSize = sample
	options.inJustDecodeBounds = false
	val preview = BitmapFactory.decodeFile(path, options)?.fixTransparency() ?: return null
	val source = if (sample > 1 && mimeType in REGION_IMAGE_TYPES) {
		try {
			ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_ONLY)
		} catch (_: IOException) {
			null
		}
	} else {
		null
	}
	// The descriptor keeps the source available after the temp file is unlinked.
	return ImportedImage(preview, source, width, height, sample)
}

private fun calculateInSampleSize(
	width: Int,
	height: Int,
	reqWidth: Int = IMAGE_TARGET_SIZE,
	reqHeight: Int = IMAGE_TARGET_SIZE
): Int {
	var inSampleSize = 1
	if (height > reqHeight || width > reqWidth) {
		val halfHeight = height / 2
		val halfWidth = width / 2
		while (
			halfHeight / inSampleSize >= reqHeight ||
			halfWidth / inSampleSize >= reqWidth
		) {
			inSampleSize *= 2
		}
	}
	return inSampleSize
}

fun Bitmap.crop(
	rect: RectF,
	rotation: Float,
	pivotX: Float,
	pivotY: Float
) = try {
	val b = rotate(rotation, pivotX, pivotY)
	val w = b.width
	val h = b.height
	val x = max(0, (rect.left * w).roundToInt())
	val y = max(0, (rect.top * h).roundToInt())
	Bitmap.createBitmap(
		b,
		x,
		y,
		min(w, (rect.right * w).roundToInt()) - x,
		min(h, (rect.bottom * h).roundToInt()) - y
	)
} catch (e: OutOfMemoryError) {
	null
} catch (e: IllegalArgumentException) {
	null
}

private fun Bitmap.rotate(
	rotation: Float,
	pivotX: Float,
	pivotY: Float
): Bitmap = if (rotation % 360f != 0f) {
	Bitmap.createBitmap(
		this,
		0,
		0,
		width,
		height,
		Matrix().apply {
			setRotate(rotation, pivotX, pivotY)
		},
		true
	)
} else {
	this
}

internal class ImportedImage(
	val preview: Bitmap,
	private val source: ParcelFileDescriptor?,
	private val width: Int,
	private val height: Int,
	private val previewSample: Int
) : Closeable {
	// Leave room for the decoded region, its rotated copy and transparency compositing.
	private val maxPixels = min(4L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 24)

	fun hasMoreDetail(roi: RectF, rotation: Float): Boolean =
		source != null && getRegion(roi, rotation) != null

	@Synchronized
	@Suppress("DEPRECATION") // The descriptor overload with isShareable supports API 21.
	fun decodeRegion(roi: RectF, rotation: Float): Bitmap? {
		val fd = source?.fileDescriptor ?: return null
		val region = getRegion(roi, rotation) ?: return null
		return try {
			val decoder = BitmapRegionDecoder.newInstance(fd, false)
			try {
				val bitmap = decoder.decodeRegion(region.source, BitmapFactory.Options().apply {
					inSampleSize = region.sample
					inPreferredConfig = Bitmap.Config.ARGB_8888
				}) ?: return null
				var result: Bitmap? = null
				try {
					result = renderRegion(bitmap, region)
					result
				} finally {
					if (result !== bitmap) bitmap.recycle()
				}
			} finally {
				decoder.recycle()
			}
		} catch (_: IOException) {
			null
		} catch (_: IllegalArgumentException) {
			null
		} catch (_: OutOfMemoryError) {
			null
		}
	}

	private fun renderRegion(bitmap: Bitmap, region: Region): Bitmap {
		if (region.rotation.isIdentity && region.selection == RectF(region.source) &&
			bitmap.width == region.width && bitmap.height == region.height
		) {
			return bitmap.fixTransparency()
		}
		val matrix = Matrix().apply {
			setRectToRect(
				RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()),
				RectF(region.source),
				Matrix.ScaleToFit.FILL
			)
			postConcat(region.rotation)
			postTranslate(-region.selection.left, -region.selection.top)
			postScale(
				region.width / region.selection.width(),
				region.height / region.selection.height()
			)
		}
		val output = createBitmap(region.width, region.height)
		var result: Bitmap? = null
		try {
			Canvas(output).drawBitmap(bitmap, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
			result = output.fixTransparency()
			return result
		} finally {
			if (output !== result) output.recycle()
		}
	}

	private fun getRegion(roi: RectF, angle: Float): Region? {
		val original = RectF(0f, 0f, width.toFloat(), height.toFloat())
		val rotation = Matrix().apply { setRotate(angle) }
		val rotated = RectF()
		rotation.mapRect(rotated, original)
		rotation.postTranslate(-rotated.left, -rotated.top)
		val selection = RectF(
			roi.left * rotated.width(),
			roi.top * rotated.height(),
			roi.right * rotated.width(),
			roi.bottom * rotated.height()
		)
		if (!selection.intersect(0f, 0f, rotated.width(), rotated.height())) return null

		// Inverse-map the selection and decode only its enclosing source rectangle.
		val inverse = Matrix()
		if (!rotation.invert(inverse)) return null
		val sourceBounds = RectF()
		inverse.mapRect(sourceBounds, selection)
		if (!sourceBounds.intersect(original)) return null
		val source = Rect().also(sourceBounds::roundOut)

		var sample = 1
		while (sample < previewSample) {
			val w = ceil(selection.width() / sample).toInt()
			val h = ceil(selection.height() / sample).toInt()
			if (fits(w, h) && fits(
					ceil(source.width().toDouble() / sample).toInt(),
					ceil(source.height().toDouble() / sample).toInt()
				)
			) {
				return Region(source, selection, rotation, sample, w, h)
			}
			sample *= 2
		}
		return null
	}

	private fun fits(width: Int, height: Int) =
		width in 1..4096 && height in 1..4096 && width.toLong() * height <= maxPixels

	@Synchronized
	override fun close() {
		try {
			source?.close()
		} catch (_: IOException) {
			// The source is no longer needed.
		}
	}

	private data class Region(
		val source: Rect,
		val selection: RectF,
		val rotation: Matrix,
		val sample: Int,
		val width: Int,
		val height: Int
	)
}
