package de.markusfisch.android.binaryeye.widget

import android.graphics.Point
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.CameraActivity
import de.markusfisch.android.binaryeye.activity.WELCOME_SHOWN
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.view.textView
import de.markusfisch.android.binaryeye.view.wrapTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val HANDLE = "camera_crop_handle"

@RunWith(RobolectricTestRunner::class)
class DetectorViewTest {
	private fun withActivity(block: (CameraActivity) -> Unit) {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			block(it.get())
		}
	}

	private fun CameraActivity.detector(): DetectorView =
		findViewById(R.id.detector_view)

	private fun DetectorView.stored() =
		prefs.restoreCropHandle(HANDLE, width, height)

	private fun DetectorView.touch(action: Int, p: Point) {
		val event = MotionEvent.obtain(0, 0, action, p.x.toFloat(), p.y.toFloat(), 0)
		onTouchEvent(event)
		event.recycle()
	}

	private fun DetectorView.drag(from: Point, to: Point) {
		touch(MotionEvent.ACTION_DOWN, from)
		touch(MotionEvent.ACTION_MOVE, to)
		touch(MotionEvent.ACTION_UP, to)
		storeCropHandlePos()
	}

	// Stores the handle where it was in previous versions.
	private fun DetectorView.restore(dx: Int, dy: Int) {
		prefs.storeCropHandle(
			HANDLE, width, height, Point(width / 2 + dx, height / 2 + dy)
		)
		updateCropHandlePos()
	}

	private fun checkCorner(sign: Int) = withActivity { activity ->
		val view = activity.detector()
		val cx = view.width / 2
		val cy = view.height / 2
		val dx = cx / 2
		val dy = cy / 2
		view.restore(dx, dy)
		assertEquals(Rect(cx - dx, cy - dy, cx + dx, cy + dy), view.roi)
		view.storeCropHandlePos()
		val corner = Point(cx + dx * sign, cy - dy)
		assertEquals(corner, view.stored())

		// Released in the opposite corner, it returns to its own.
		view.drag(corner, Point(cx - (dx - 10) * sign, cy + dy + 10))
		assertEquals(Point(cx + (dx - 10) * sign, cy - dy - 10), view.stored())
		assertEquals(
			Rect(cx - dx + 10, cy - dy - 10, cx + dx - 10, cy + dy + 10),
			view.roi
		)
	}

	@Test
	fun keepsHandleInTopLeftCorner() = checkCorner(-1)

	@Test
	@Config(qualifiers = "ar-ldrtl")
	fun keepsHandleInTopRightCornerInRtl() = checkCorner(1)

	@Test
	fun keepsHandleOffIfItWasOff() = withActivity { activity ->
		val view = activity.detector()
		prefs.storeCropHandle(HANDLE, view.width, view.height, Point(-1, -1))
		view.updateCropHandlePos()
		assertTrue(view.roi.isEmpty)
	}

	@Test
	@Config(qualifiers = "w320dp-h480dp-port")
	fun clearsControlsOnSmallScreens() = checkHome()

	@Test
	@Config(qualifiers = "w568dp-h320dp-land")
	fun clearsControlsInLandscape() = checkHome()

	@Test
	@Config(qualifiers = "ar-ldrtl-w320dp-h480dp-port")
	fun clearsControlsInRtl() = checkHome()

	@Test
	@Config(qualifiers = "w1280dp-h800dp-land")
	fun clearsControlsOnTablets() = checkHome()

	// Without a crop window and with the default one.
	private fun checkHome() = withActivity { activity ->
		val view = activity.detector()
		val flash = activity.findViewById<View>(R.id.flash)
		val controls = listOf(
			flash,
			activity.findViewById(R.id.scan_controls)
		).onEach { it.isVisible = true }
		// Tells what the scan is restricted to, which may be long.
		activity.title = "Restricted ".repeat(20)
		val title = activity.findViewById<Toolbar>(R.id.toolbar).run {
			wrapTitle()
			textView(title)!!
		}
		(view.parent as View).let {
			it.measure(
				View.MeasureSpec.makeMeasureSpec(it.width, View.MeasureSpec.EXACTLY),
				View.MeasureSpec.makeMeasureSpec(it.height, View.MeasureSpec.EXACTLY)
			)
			it.layout(it.left, it.top, it.right, it.bottom)
		}
		val radius = (28 * view.resources.displayMetrics.density).toInt()
		fun boundsOf(control: View) = Rect(0, 0, control.width, control.height).also {
			(view.parent as FrameLayout).offsetDescendantRectToMyCoords(control, it)
		}
		fun check(p: Point, controls: List<View>) {
			val handle = Rect(p.x - radius, p.y - radius, p.x + radius, p.y + radius)
			controls.map(::boundsOf).forEach { bounds ->
				assertFalse("$handle overlaps $bounds", Rect.intersects(handle, bounds))
			}
		}
		prefs.storeCropHandle(HANDLE, view.width, view.height, Point(-1, -1))
		view.updateCropHandlePos()
		check(view.handlePosition, controls + title)
		assertEquals(boundsOf(flash).centerX(), view.handlePosition.x)
		// The default window.
		view.touch(MotionEvent.ACTION_DOWN, view.handlePosition)
		view.touch(MotionEvent.ACTION_UP, view.handlePosition)
		assertFalse(view.roi.isEmpty)
		check(view.handlePosition, controls)
	}
}
