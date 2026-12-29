package de.markusfisch.android.binaryeye.widget

import android.view.View
import android.widget.Button
import androidx.core.view.children
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.CameraActivity
import de.markusfisch.android.binaryeye.activity.WELCOME_SHOWN
import de.markusfisch.android.binaryeye.app.prefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class ZoomViewTest {
	private fun withZoomView(block: (ZoomView) -> Unit) {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			block(it.get().findViewById(R.id.zoom))
		}
	}

	private fun ZoomView.visibleButtons() = children
		.filter { it.visibility == View.VISIBLE }
		.map { it as Button }
		.toList()

	private fun ZoomView.labels() = visibleButtons().map { it.text.toString() }

	private fun ZoomView.selected() =
		visibleButtons().single { it.isSelected }.text.toString()

	@Test
	fun setsRatioOfStep() = withZoomView { view ->
		val ratios = mutableListOf<Float>()
		view.onZoom = ratios::add
		view.maxRatio = 8f
		view.ratio = ZoomView.MIN_RATIO
		assertEquals(listOf("1×", "2×", "4×"), view.labels())
		view.visibleButtons().reversed().forEach {
			it.performClick()
			assertEquals(it.text.toString(), view.selected())
		}
		assertEquals(listOf(4f, 2f, 1f), ratios)
	}

	@Test
	fun showsRatioBetweenSteps() = withZoomView { view ->
		view.maxRatio = 8f
		view.ratio = 3.14f
		assertEquals(listOf("1×", "3.1×", "4×"), view.labels())
		assertEquals("3.1×", view.selected())
		// Shown as 2, so it's the second step.
		view.ratio = 1.98f
		assertEquals("2×", view.selected())
	}

	@Test
	fun offersOnlyWhatTheCameraSupports() = withZoomView { view ->
		val ratio = 4f
		view.ratio = ratio
		view.maxRatio = 3f
		assertEquals(listOf("1×", "3×"), view.labels())
		assertEquals(ratio, view.ratio)
		view.maxRatio = ZoomView.MIN_RATIO
		assertEquals(View.GONE, view.visibility)
	}
}
