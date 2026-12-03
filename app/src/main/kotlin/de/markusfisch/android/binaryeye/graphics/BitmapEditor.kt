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
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import de.markusfisch.android.binaryeye.preference.GalleryScanLimits
import java.io.Closeable
import java.io.File
import java.io.IOException
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val IMAGE_TARGET_SIZE = 1024
private const val MAX_IMAGE_FILE_SIZE = 64 * 1024 * 1024

internal class ImportedImage(
	private var source: ParcelFileDescriptor?,
	val preview: Bitmap,
	private val sourceWidth: Int,
	private val sourceHeight: Int,
	private val previewSampleSize: Int
) : Closeable {
	@Synchronized
	@Suppress("DEPRECATION") // Keep the isShareable overload for API 21.
	fun decodeRegion(
		rect: RectF,
		rotation: Float,
		limits: GalleryScanLimits = GalleryScanLimits.DEFAULT
	): Bitmap? {
		return try {
			val fd = source?.fileDescriptor ?: return null
			val region = getImageRegion(sourceWidth, sourceHeight, rect, rotation)
				?: return null
			val sample = max(
				regionSampleSize(region.source.width(), region.source.height(), limits),
				regionSampleSize(
					ceil(region.rotated.width()).toInt(),
					ceil(region.rotated.height()).toInt(),
					limits
				)
			)
			// Opening a region decoder is unnecessary if the preview already
			// contains as much detail as the bounded region would.
			if (sample >= previewSampleSize) {
				return null
			}
			Os.lseek(fd, 0L, OsConstants.SEEK_SET)
			val decoder = BitmapRegionDecoder.newInstance(fd, false) ?: return null
			try {
				val options = BitmapFactory.Options().apply {
					inSampleSize = sample
					inPreferredConfig = Bitmap.Config.ARGB_8888
				}
				val bitmap = decoder.decodeRegion(region.source, options)
					?: return null
				var result: Bitmap? = null
				try {
					val width = ceil(region.rotated.width() / sample).toInt()
					val height = ceil(region.rotated.height() / sample).toInt()
					// The bounding box of a rotated region can include empty corners.
					if (!limits.contains(width, height) ||
						!limits.contains(bitmap.width, bitmap.height)
					) {
						return null
					}
					// Avoid allocating a second large bitmap for an exact,
					// unrotated crop (including a whole-image scan).
					if (region.sourceToRotated.isIdentity &&
						region.rotated == RectF(region.source) &&
						bitmap.width == width && bitmap.height == height
					) {
						result = bitmap.fixTransparency()
						return result
					}
					val transform = Matrix().apply {
						setRectToRect(
							RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()),
							RectF(region.source),
							Matrix.ScaleToFit.FILL
						)
						postConcat(region.sourceToRotated)
						postTranslate(-region.rotated.left, -region.rotated.top)
						postScale(width / region.rotated.width(), height / region.rotated.height())
					}
					val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
					try {
						Canvas(output).drawBitmap(bitmap, transform, Paint(Paint.FILTER_BITMAP_FLAG))
						bitmap.recycle()
						result = output.fixTransparency()
						result
					} finally {
						if (result !== output) {
							output.recycle()
						}
					}
				} finally {
					if (result !== bitmap && !bitmap.isRecycled) {
						bitmap.recycle()
					}
				}
			} finally {
				decoder.recycle()
			}
		} catch (_: IOException) {
			null
		} catch (_: ErrnoException) {
			null
		} catch (_: SecurityException) {
			null
		} catch (_: IllegalArgumentException) {
			null
		} catch (_: OutOfMemoryError) {
			null
		}
	}

	@Synchronized
	override fun close() {
		try {
			source?.close()
		} catch (_: IOException) {
			// The source is no longer needed.
		} finally {
			source = null
		}
	}
}

internal fun Context.openImageUri(uri: Uri): ImportedImage? = try {
	val file = File.createTempFile("image-import-", null, cacheDir)
	try {
		if (copyImageUri(uri, file)) file.decodeSampledImage() else null
	} finally {
		// An open descriptor retains the data without leaving the original
		// image in the cache, even if the picker process is killed.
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

internal data class ImageRegion(
	val source: Rect,
	val rotated: RectF,
	val sourceToRotated: Matrix
)

// The preview's rotated bounds are normalized to the original image's
// rotated bounds. Rotation about any pivot has the same normalized bounds.
internal fun getImageRegion(
	width: Int,
	height: Int,
	rect: RectF,
	rotation: Float
): ImageRegion? {
	if (width <= 0 || height <= 0 || !rotation.isFinite() ||
		!rect.left.isFinite() || !rect.top.isFinite() ||
		!rect.right.isFinite() || !rect.bottom.isFinite() || rect.isEmpty
	) {
		return null
	}
	val bounds = RectF(0f, 0f, width.toFloat(), height.toFloat())
	val transform = Matrix().apply { setRotate(rotation) }
	val rotatedBounds = RectF()
	transform.mapRect(rotatedBounds, bounds)
	transform.postTranslate(-rotatedBounds.left, -rotatedBounds.top)
	val selected = RectF(
		rect.left * rotatedBounds.width(),
		rect.top * rotatedBounds.height(),
		rect.right * rotatedBounds.width(),
		rect.bottom * rotatedBounds.height()
	)
	if (!selected.intersect(0f, 0f, rotatedBounds.width(), rotatedBounds.height())) {
		return null
	}
	val inverse = Matrix()
	if (!transform.invert(inverse)) {
		return null
	}
	val sourceBounds = RectF()
	inverse.mapRect(sourceBounds, selected)
	if (!sourceBounds.intersect(bounds)) {
		return null
	}
	val source = Rect()
	sourceBounds.roundOut(source)
	if (!source.intersect(0, 0, width, height)) {
		return null
	}
	return ImageRegion(source, selected, transform)
}

internal fun regionSampleSize(
	width: Int,
	height: Int,
	limits: GalleryScanLimits = GalleryScanLimits.DEFAULT
): Int {
	var sample = 1
	while (true) {
		val w = (width.toLong() + sample - 1) / sample
		val h = (height.toLong() + sample - 1) / sample
		if (w <= limits.maxDimension && h <= limits.maxDimension && w * h <= limits.maxPixels) {
			return sample
		}
		sample *= 2
	}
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
	options.inSampleSize = calculateInSampleSize(width, height)
	options.inJustDecodeBounds = false
	val bitmap = BitmapFactory.decodeFile(path, options)?.fixTransparency() ?: return null
	val source = if (options.inSampleSize > 1) {
		try {
			ParcelFileDescriptor.open(this, ParcelFileDescriptor.MODE_READ_ONLY)
		} catch (_: IOException) {
			null
		}
	} else {
		null
	}
	return ImportedImage(source, bitmap, width, height, options.inSampleSize)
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
