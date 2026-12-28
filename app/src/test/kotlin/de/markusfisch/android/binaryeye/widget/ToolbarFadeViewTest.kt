package de.markusfisch.android.binaryeye.widget

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.view.View
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.DecodeActivity
import de.markusfisch.android.binaryeye.activity.PickActivity
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ToolbarFadeViewTest {
	private val app = RuntimeEnvironment.getApplication()
	private var showRecreation = false

	@Before
	fun hideBarcode() {
		// Drawing it requires the native library.
		showRecreation = prefs.showRecreation
		prefs.showRecreation = false
	}

	@After
	fun reset() {
		prefs.showRecreation = showRecreation
	}

	private fun decode(block: (Activity, ToolbarFadeView, View) -> Unit) {
		val intent = DecodeActivity.newIntent(
			app, Scan("Hi", null, BarcodeFormat.QRCode)
		)
		Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
			val activity = it.get()
			val fade = activity.findViewById<ToolbarFadeView>(R.id.toolbar_fade)
			fade.update()
			block(activity, fade, activity.findViewById(R.id.content_actions))
		}
	}

	private fun View.update() {
		viewTreeObserver.dispatchOnPreDraw()
	}

	private fun View.top(): Int = IntArray(2).also { getLocationInWindow(it) }[1]

	@Test
	fun beginsAboveToolbar() = decode { _, fade, toolbar ->
		assertEquals(toolbar.top() - fade.top() - fade.fadeHeight, fade.fadeTop)
	}

	@Test
	fun followsToolbar() = decode { _, fade, toolbar ->
		val top = fade.fadeTop
		val lift = 100
		toolbar.translationY = -lift.toFloat()
		fade.update()
		assertEquals(top - lift, fade.fadeTop)
	}

	@Test
	fun disappearsWithToolbar() = decode { _, fade, toolbar ->
		toolbar.visibility = View.GONE
		fade.update()
		assertEquals(ToolbarFadeView.NO_FADE, fade.fadeTop)
	}

	@Test
	fun keepsScannedWindowClear() = decode { _, fade, toolbar ->
		val y = toolbar.top() - fade.top()
		val left = fade.width / 4
		fade.keepClear = Rect(left, 0, left * 3, y + 1)
		fade.update()
		val bitmap = Bitmap.createBitmap(
			fade.width, fade.height, Bitmap.Config.ARGB_8888
		)
		fade.draw(Canvas(bitmap))
		assertEquals(0, Color.alpha(bitmap.getPixel(fade.width / 2, y)))
		assertTrue(Color.alpha(bitmap.getPixel(left - 1, y)) > 0)
		assertTrue(Color.alpha(bitmap.getPixel(left * 3, y)) > 0)
		assertTrue(Color.alpha(bitmap.getPixel(fade.width / 2, y + 1)) > 0)
	}

	@Test
	fun keepsWindowOfPickerClear() {
		Robolectric.buildActivity(PickActivity::class.java).create().use {
			val detector = it.get().findViewById<DetectorView>(R.id.detector_view)
			val fade = it.get().findViewById<ToolbarFadeView>(R.id.toolbar_fade)
			assertTrue(detector.roi === fade.keepClear)
		}
	}

	@Test
	fun leavesBarcodeUncovered() {
		val clearance = app.resources.getDimensionPixelSize(R.dimen.barcode_clearance)
		decode { _, _, toolbar ->
			val parent = toolbar.parent as View
			val space = parent.height - toolbar.top
			val fade = app.resources.getDimensionPixelSize(R.dimen.barcode_toolbar_fade)
			assertTrue("$space + $fade > $clearance", space + fade <= clearance)
		}
	}
}
