package de.markusfisch.android.binaryeye.activity

import android.graphics.Bitmap
import android.view.View.MeasureSpec
import de.markusfisch.android.binaryeye.widget.ConfinedScalingImageView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class BarcodeScaleTest {
	@Test
	fun restoresASmallerScale() {
		val scale = .5f
		val view = show(SHORT, SHORT, SHORT, LONG, scale)
		assertEquals(SHORT * scale, view.mappedRect.width(), TOLERANCE)
		assertTrue(view.isInBounds())
	}

	@Test
	fun fitsScaleOfPortraitInLandscape() {
		val height = SHORT / 2
		val view = show(SHORT, SHORT, LONG, height, 1f)
		assertEquals(height.toFloat(), view.mappedRect.height(), TOLERANCE)
		assertTrue(view.isInBounds())
	}

	@Test
	fun fitsWideCodes() {
		val view = show(LONG, SHORT, SHORT, LONG, 1f)
		assertEquals(SHORT.toFloat(), view.mappedRect.width(), TOLERANCE)
		assertTrue(view.isInBounds())
	}

	private fun show(
		bitmapWidth: Int,
		bitmapHeight: Int,
		width: Int,
		height: Int,
		scale: Float
	) = ConfinedScalingImageView(
		RuntimeEnvironment.getApplication(),
		Robolectric.buildAttributeSet().build()
	).apply {
		setImageBitmap(
			Bitmap.createBitmap(
				bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888
			)
		)
		runAfterLayout = { restoreScale(scale) }
		measure(
			MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
			MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
		)
		layout(0, 0, width, height)
	}

	private companion object {
		private const val SHORT = 400
		private const val LONG = 900
		private const val TOLERANCE = 1f
	}
}
