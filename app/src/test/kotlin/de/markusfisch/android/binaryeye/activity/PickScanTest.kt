package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Point
import android.net.Uri
import android.os.Looper
import android.view.View
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.widget.CropImageView
import de.markusfisch.android.zxingcpp.ZxingCpp
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import de.markusfisch.android.zxingcpp.ZxingCpp.ContentType
import de.markusfisch.android.zxingcpp.ZxingCpp.Position
import de.markusfisch.android.zxingcpp.ZxingCpp.ReaderOptions
import de.markusfisch.android.zxingcpp.ZxingCpp.Result
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowToast
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(
	sdk = [35],
	shadows = [ShadowZxingCpp::class],
	instrumentedPackages = ["de.markusfisch.android.zxingcpp"]
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PickScanTest {
	private val main = shadowOf(Looper.getMainLooper())
	private val file = File.createTempFile("pick-scan-", ".png")

	@Before
	fun setUp() {
		ShadowZxingCpp.reset()
		prefs.showResultSheet = true
		val bitmap = Bitmap.createBitmap(IMAGE_SIZE, IMAGE_SIZE, Bitmap.Config.ARGB_8888)
		bitmap.eraseColor(Color.WHITE)
		file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
		bitmap.recycle()
	}

	@After
	fun tearDown() {
		ShadowZxingCpp.gate.release(ShadowZxingCpp.MANY)
		file.delete()
	}

	@Test
	fun opensResultOfCodeFoundInDetail() = pick {
		zoomIn()
		tap(R.id.scan_detail)
		waitUntil { ShadowZxingCpp.found > 0 && isDone() }
		tap(R.id.scan)
		assertOpensResult()
	}

	@Test
	fun waitsForRunningDetailScan() = pick {
		zoomIn()
		ShadowZxingCpp.gate.drainPermits()
		tap(R.id.scan_detail)
		tap(R.id.scan)
		assertNull(ShadowToast.getLatestToast())
		ShadowZxingCpp.gate.release(ShadowZxingCpp.MANY)
		assertOpensResult()
	}

	@Test
	fun scansInDetailBeforeGivingUp() = pick {
		zoomIn()
		tap(R.id.scan)
		assertOpensResult()
	}

	@Test
	fun scansAgainIfImageHasJustBeenMoved() = pick {
		zoomIn()
		tap(R.id.scan_detail)
		waitUntil { ShadowZxingCpp.found > 0 && isDone() }
		move { postTranslate(5f, 5f) }
		tap(R.id.scan)
		assertOpensResult()
	}

	@Test
	fun tellsOnceIfThereIsNoCode() = pick {
		ShadowZxingCpp.minWidth = Int.MAX_VALUE
		zoomIn()
		tap(R.id.scan)
		waitUntil { ShadowToast.shownToastCount() > 0 }
		settle()
		assertEquals(getString(R.string.no_barcode_found), ShadowToast.getTextOfLatestToast())
		assertEquals(1, ShadowToast.shownToastCount())
		assertNull(shadowOf(this).nextStartedActivity)
	}

	private fun pick(block: PickActivity.() -> Unit) {
		val intent = Intent(
			RuntimeEnvironment.getApplication(),
			PickActivity::class.java
		).apply {
			action = Intent.ACTION_VIEW
			setDataAndType(Uri.fromFile(file), "image/png")
		}
		Robolectric.buildActivity(PickActivity::class.java, intent).setup().use {
			val activity = it.get()
			activity.waitUntil { image().drawable != null }
			activity.settle()
			activity.block()
		}
	}

	private fun PickActivity.image() = findViewById<CropImageView>(R.id.image)

	private fun PickActivity.isDone() =
		findViewById<View>(R.id.detail_progress).visibility == View.GONE

	private fun PickActivity.zoomIn() {
		move {
			postScale(
				ZOOM, ZOOM,
				image().bounds.centerX(), image().bounds.centerY()
			)
		}
		settle()
	}

	private fun PickActivity.move(change: Matrix.() -> Unit) {
		image().imageMatrix = Matrix(image().imageMatrix).apply(change)
	}

	private fun PickActivity.tap(id: Int) {
		val view = findViewById<View>(id)
		assertTrue(view.isShown)
		view.performClick()
	}

	// Drawing the image schedules a scan of the preview.
	private fun PickActivity.settle() {
		repeat(3) {
			val decor = window.decorView
			val bitmap = Bitmap.createBitmap(
				decor.width, decor.height, Bitmap.Config.ARGB_8888
			)
			decor.draw(Canvas(bitmap))
			bitmap.recycle()
			main.idleFor(400, TimeUnit.MILLISECONDS)
			Thread.sleep(50)
			main.idle()
		}
	}

	private fun PickActivity.assertOpensResult() {
		var started: Intent? = null
		waitUntil {
			started = started ?: shadowOf(this).nextStartedActivity
			started != null
		}
		assertEquals(DecodeActivity::class.java.name, started?.component?.className)
		assertNull(ShadowToast.getLatestToast())
	}

	private fun PickActivity.waitUntil(condition: PickActivity.() -> Boolean) {
		val end = System.currentTimeMillis() + 3000
		while (!condition()) {
			assertTrue("Timed out", System.currentTimeMillis() < end)
			Thread.sleep(10)
			main.idle()
		}
	}

	private companion object {
		const val IMAGE_SIZE = 4096
		const val ZOOM = 4f
	}
}

// Finds a barcode in high resolution only.
@Implements(ZxingCpp::class)
class ShadowZxingCpp {
	@Implementation
	fun readBitmap(
		bitmap: Bitmap,
		left: Int,
		top: Int,
		width: Int,
		height: Int,
		rotation: Int,
		options: ReaderOptions
	): List<Result>? {
		gate.acquire()
		if (width < minWidth) {
			return null
		}
		++found
		val corner = Point(1, 1)
		val text = "Hi"
		return listOf(
			Result(
				BarcodeFormat.QRCode, ContentType.TEXT, text,
				Position(corner, corner, corner, corner, 0.0),
				0, text.toByteArray(), text, text, -1, -1, text, false, 0, 0, text,
				null, null, null
			)
		)
	}

	companion object {
		const val MANY = 1000
		val gate = Semaphore(0)

		@Volatile
		var minWidth = 0

		@Volatile
		var found = 0

		fun reset() {
			gate.drainPermits()
			gate.release(MANY)
			minWidth = 500
			found = 0
		}

		@JvmStatic
		@Implementation
		fun __staticInitializer__() {
			// The original loads the native library, too.
			ReflectionHelpers.setStaticField(
				ZxingCpp::class.java,
				"INSTANCE",
				ReflectionHelpers.callConstructor(ZxingCpp::class.java)
			)
		}
	}
}
