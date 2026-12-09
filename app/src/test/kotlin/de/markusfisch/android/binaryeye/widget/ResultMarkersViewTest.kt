package de.markusfisch.android.binaryeye.widget

import android.app.Activity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ResultMarkersViewTest {
	private fun view(): ResultMarkersView {
		val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
		activity.setTheme(de.markusfisch.android.binaryeye.R.style.AppTheme)
		return ResultMarkersView(activity, Robolectric.buildAttributeSet().build())
	}

	private fun square(left: Float, top: Float, size: Float) = floatArrayOf(
		left, top,
		left + size, top,
		left + size, top + size,
		left, top + size
	)

	@Test
	fun findsMarkerAtPoint() {
		val view = view()
		view.setMarkers(listOf(square(0f, 0f, 200f), square(400f, 0f, 200f)), -1)
		assertEquals(0, view.indexAt(100f, 100f))
		assertEquals(1, view.indexAt(500f, 100f))
		assertEquals(-1, view.indexAt(300f, 100f))
	}

	@Test
	fun prefersSmallerOverlappingMarker() {
		val view = view()
		view.setMarkers(listOf(square(0f, 0f, 400f), square(150f, 150f, 100f)), -1)
		assertEquals(1, view.indexAt(200f, 200f))
		assertEquals(0, view.indexAt(50f, 50f))
	}

	@Test
	fun growsTouchTargetOfThinLinearBarcodes() {
		val view = view()
		// A linear barcode may only have two distinct corners.
		view.setMarkers(listOf(floatArrayOf(100f, 100f, 300f, 100f)), 0)
		assertEquals(0, view.indexAt(200f, 110f))
		assertEquals(-1, view.indexAt(200f, 300f))
	}

	@Test
	fun clearsMarkers() {
		val view = view()
		view.setMarkers(listOf(square(0f, 0f, 200f)), 0)
		view.clear()
		assertEquals(-1, view.selected)
		assertEquals(-1, view.indexAt(100f, 100f))
	}
}
