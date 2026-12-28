package de.markusfisch.android.binaryeye.activity

import android.graphics.Rect
import android.graphics.RectF
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PickCropTest {
	private fun crop(rotation: Float, left: Float = 1f) = Crop(
		Rect(1, 2, 3, 4),
		RectF(left, 2f, 30f, 4f),
		rotation
	)

	@Test
	fun layoutsKeepTheCrop() {
		assertTrue(crop(0f).isSameAs(crop(-0f)))
		assertTrue(crop(180f).isSameAs(crop(-179.99998f)))
		assertTrue(crop(0f).isSameAs(crop(0f, left = 1.01f)))
	}

	@Test
	fun movingAndRotatingMakesAnotherCrop() {
		assertFalse(crop(0f).isSameAs(crop(90f)))
		assertFalse(crop(0f).isSameAs(crop(0f, left = 5f)))
		assertFalse(crop(0f).isSameAs(null))
	}
}
