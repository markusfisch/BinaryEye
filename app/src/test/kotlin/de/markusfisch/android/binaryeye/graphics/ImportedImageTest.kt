package de.markusfisch.android.binaryeye.graphics

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import de.markusfisch.android.binaryeye.preference.GalleryScanResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportedImageTest {
	@Test
	fun decodesOriginalPixelsAfterPreviewWasSubsampled() {
		val context = RuntimeEnvironment.getApplication()
		val file = File.createTempFile("source-", ".png", context.cacheDir)
		try {
			val original = Bitmap.createBitmap(4096, 64, Bitmap.Config.ARGB_8888)
			try {
				original.eraseColor(Color.WHITE)
				// Adjacent one-pixel stripes are lost when subsampling.
				for (x in 1024 until 2048 step 2) {
					for (y in 0 until 64) {
						original.setPixel(x, y, Color.BLACK)
					}
				}
				file.outputStream().use {
					original.compress(Bitmap.CompressFormat.PNG, 100, it)
				}
			} finally {
				original.recycle()
			}
			fun cacheCopies() = context.cacheDir.listFiles().orEmpty()
				.filter { it.name.startsWith("image-import-") }.toSet()
			val before = cacheCopies()
			val image = checkNotNull(context.openImageUri(Uri.fromFile(file)))
			image.use {
				assertEquals(before, cacheCopies())
				assertEquals(1024, it.preview.width)
				assertEquals(16, it.preview.height)
				val roi = RectF(.25f, 0f, .5f, 1f)
				val decoded = it.decodeRegion(roi, 0f)!!
				try {
					assertEquals(1024, decoded.width)
					assertEquals(64, decoded.height)
					assertEquals(Color.BLACK, decoded.getPixel(0, 32))
					assertEquals(Color.WHITE, decoded.getPixel(1, 32))
				} finally {
					decoded.recycle()
				}
				// A second decode must work even after the first reader was recycled.
				val rotated = it.decodeRegion(RectF(0f, .25f, 1f, .5f), 90f)!!
				try {
					assertEquals(64, rotated.width)
					assertEquals(1024, rotated.height)
					assertEquals(Color.BLACK, rotated.getPixel(32, 0))
					assertEquals(Color.WHITE, rotated.getPixel(32, 1))
				} finally {
					rotated.recycle()
				}
			}
			assertNull(image.decodeRegion(RectF(.25f, 0f, .5f, 1f), 0f))
		} finally {
			file.delete()
		}
	}

	@Test
	fun userSelectedLimitRecoversEntireCameraImage() {
		val context = RuntimeEnvironment.getApplication()
		val file = File.createTempFile("source-", ".jpg", context.cacheDir)
		try {
			val original = Bitmap.createBitmap(4000, 3000, Bitmap.Config.ARGB_8888)
			try {
				original.eraseColor(Color.WHITE)
				file.outputStream().use {
					original.compress(Bitmap.CompressFormat.JPEG, 90, it)
				}
			} finally {
				original.recycle()
			}
			checkNotNull(context.openImageUri(Uri.fromFile(file))).use { image ->
				val whole = RectF(0f, 0f, 1f, 1f)
				// The default cannot improve on the 2000 x 1500 preview.
				assertEquals(2000, image.preview.width)
				assertNull(image.decodeRegion(whole, 0f))
				val limits = GalleryScanResolution.MP_12.limits(256L * 1024 * 1024)
				val decoded = checkNotNull(image.decodeRegion(whole, 0f, limits))
				try {
					assertEquals(4000, decoded.width)
					assertEquals(3000, decoded.height)
				} finally {
					decoded.recycle()
					image.preview.recycle()
				}
			}
		} finally {
			file.delete()
		}
	}
}
