package de.markusfisch.android.binaryeye.graphics

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ImportedImageTest {
	@Test
	fun readsOriginalPixelsFromRotatedSelection() {
		val context = RuntimeEnvironment.getApplication()
		val file = File.createTempFile("detail-scan-", ".png", context.cacheDir)
		try {
			val original = Bitmap.createBitmap(4096, 32, Bitmap.Config.ARGB_8888)
			try {
				original.eraseColor(Color.WHITE)
				for (y in 0 until original.height) {
					original.setPixel(1024, y, Color.BLACK)
				}
				file.outputStream().use { original.compress(Bitmap.CompressFormat.PNG, 100, it) }
			} finally {
				original.recycle()
			}
			checkNotNull(context.openImageUri(Uri.fromFile(file))).use { image ->
				assertEquals(1024, image.preview.width)
				assertFalse(image.hasMoreDetail(RectF(1f, 0f, 2f, 1f), 0f))
				val selection = RectF(0f, .25f, 1f, .5f)
				assertTrue(image.hasMoreDetail(selection, 90f))
				// Repeat the scan to exercise reuse of the original descriptor.
				repeat(2) {
					val region = checkNotNull(image.decodeRegion(selection, 90f))
					try {
						assertEquals(32, region.width)
						assertEquals(1024, region.height)
						assertEquals(Color.BLACK, region.getPixel(16, 0))
						assertEquals(Color.WHITE, region.getPixel(16, 1))
					} finally {
						region.recycle()
					}
				}
			}
		} finally {
			file.delete()
		}
	}
}
