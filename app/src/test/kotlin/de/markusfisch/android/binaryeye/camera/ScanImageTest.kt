package de.markusfisch.android.binaryeye.camera

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScanImageTest {
	private fun landscape() = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
		eraseColor(Color.WHITE)
		// Mark the top left corner to see where it ends up.
		for (y in 0 until 20) {
			for (x in 0 until 20) {
				setPixel(x, y, Color.BLACK)
			}
		}
	}

	@Test
	fun keepsUprightFrameAsIs() {
		val frame = landscape()
		assertSame(frame, frame.upright(0))
		assertSame(frame, frame.upright(0, 1024))
	}

	@Test
	fun rotatesClockwise() {
		val upright = landscape().upright(90)
		assertEquals(200, upright.width)
		assertEquals(400, upright.height)
		// The top left corner moves to the top right.
		assertEquals(Color.BLACK, upright.getPixel(upright.width - 5, 5))
		assertEquals(Color.WHITE, upright.getPixel(5, 5))
	}

	@Test
	fun scalesLongestSideDown() {
		val upright = landscape().upright(270, 100)
		assertEquals(50, upright.width)
		assertEquals(100, upright.height)
	}

	@Test
	fun scalesWithoutRotation() {
		val upright = landscape().upright(0, 100)
		assertEquals(100, upright.width)
		assertEquals(50, upright.height)
	}
}
