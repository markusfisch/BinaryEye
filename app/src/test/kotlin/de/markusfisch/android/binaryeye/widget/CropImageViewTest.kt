package de.markusfisch.android.binaryeye.widget

import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.RectF
import android.view.View.MeasureSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class CropImageViewTest {
	@Test
	fun fitsWideImagesIntoTheCrop() = checkFits(show(900, 200))

	@Test
	fun fitsWideImagesIntoTheCropInLandscape() =
		checkFits(show(900, 300, LONG, SHORT))

	@Test
	fun fitsRotatedImagesIntoTheCrop() = checkFits(show(200, 900, rotation = 90f))

	private fun checkFits(view: CropImageView) {
		val image = view.mappedRect
		val crop = view.crop()
		assertEquals(crop.width(), image.width(), TOLERANCE)
		assertEquals(crop.centerX(), image.centerX(), TOLERANCE)
		assertEquals(crop.centerY(), image.centerY(), TOLERANCE)
		assertTrue(view.minWidth <= image.width())
	}

	@Test
	fun keepsTallImagesAsLargeAsPossible() {
		assertEquals(LONG.toFloat(), show(450, 900).mappedRect.height(), TOLERANCE)
	}

	@Test
	fun keepsImagesAsLargeAsPossibleWithoutCrop() {
		val view = show(900, 200, crop = Rect())
		assertEquals(SHORT.toFloat(), view.mappedRect.width(), TOLERANCE)
	}

	@Test
	fun keepsImagesAsLargeAsPossibleWithTinyCrop() {
		val view = show(900, 200, crop = Rect(190, 390, 210, 410))
		assertEquals(SHORT.toFloat(), view.mappedRect.width(), TOLERANCE)
	}

	// The default crop is a centered square.
	private fun CropImageView.crop() = squareIn(width, height).let(::RectF)

	private fun squareIn(width: Int, height: Int): Rect {
		val radius = minOf(width, height) * 2 / 5
		return Rect(
			width / 2 - radius,
			height / 2 - radius,
			width / 2 + radius,
			height / 2 + radius
		)
	}

	private fun show(
		bitmapWidth: Int,
		bitmapHeight: Int,
		width: Int = SHORT,
		height: Int = LONG,
		rotation: Float = 0f,
		crop: Rect = squareIn(width, height)
	) = CropImageView(
		RuntimeEnvironment.getApplication(),
		Robolectric.buildAttributeSet().build()
	).apply {
		restrictTranslation = false
		setImageBitmap(
			Bitmap.createBitmap(
				bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888
			)
		)
		imageRotation = rotation
		// Layouts happen repeatedly.
		repeat(2) {
			measure(
				MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
				MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
			)
			layout(0, 0, width, height)
			fitIntoCrop(crop)
		}
	}

	private companion object {
		private const val SHORT = 400
		private const val LONG = 800
		private const val TOLERANCE = 1f
	}
}
