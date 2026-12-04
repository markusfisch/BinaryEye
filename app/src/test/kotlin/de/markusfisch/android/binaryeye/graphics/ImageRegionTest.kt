package de.markusfisch.android.binaryeye.graphics

import android.app.Application
import android.graphics.Rect
import android.graphics.RectF
import de.markusfisch.android.binaryeye.preference.GalleryScanResolution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ImageRegionTest {
	@Test
	fun selectedRegionUsesOriginalPixels() {
		val region = getImageRegion(8000, 6000, RectF(.25f, .25f, .5f, .5f), 0f)!!
		assertEquals(Rect(2000, 1500, 4000, 3000), region.source)
		assertEquals(1, regionSampleSize(region.source.width(), region.source.height()))
		assertEquals(4, regionSampleSize(8000, 6000))
	}

	@Test
	fun clipsSelectionToImageBounds() {
		val region = getImageRegion(4000, 3000, RectF(-.5f, .5f, .25f, 2f), 0f)!!
		assertEquals(Rect(0, 1500, 1000, 3000), region.source)
		assertNull(getImageRegion(4000, 3000, RectF(1.1f, 0f, 2f, 1f), 0f))
		assertNull(getImageRegion(4000, 3000, RectF(.5f, .5f, .5f, .7f), 0f))
	}

	@Test
	fun mapsClockwiseRotationToOriginalRegion() {
		val region = getImageRegion(4000, 3000, RectF(.25f, .25f, .5f, .5f), 90f)!!
		assertEquals(Rect(1000, 1500, 2000, 2250), region.source)
		val points = floatArrayOf(1000f, 2250f, 2000f, 1500f)
		region.sourceToRotated.mapPoints(points)
		assertEquals(region.rotated.left, points[0], .01f)
		assertEquals(region.rotated.top, points[1], .01f)
		assertEquals(region.rotated.right, points[2], .01f)
		assertEquals(region.rotated.bottom, points[3], .01f)
	}

	@Test
	fun mapsHalfAndCounterclockwiseRotations() {
		val roi = RectF(.25f, .25f, .5f, .5f)
		assertEquals(
			Rect(2000, 1500, 3000, 2250),
			getImageRegion(4000, 3000, roi, 180f)!!.source
		)
		assertEquals(
			Rect(2000, 750, 3000, 1500),
			getImageRegion(4000, 3000, roi, 270f)!!.source
		)
	}

	@Test
	fun freeRotationIncludesAllSelectedCorners() {
		val region = getImageRegion(4000, 3000, RectF(.4f, .4f, .6f, .6f), 37f)
		assertNotNull(region)
		val r = region!!
		val inverse = android.graphics.Matrix()
		assertTrue(r.sourceToRotated.invert(inverse))
		val selected = r.rotated
		val points = floatArrayOf(
			selected.left, selected.top, selected.right, selected.top,
			selected.right, selected.bottom, selected.left, selected.bottom
		)
		inverse.mapPoints(points)
		for (i in points.indices step 2) {
			assertTrue(points[i] >= r.source.left && points[i] <= r.source.right)
			assertTrue(points[i + 1] >= r.source.top && points[i + 1] <= r.source.bottom)
		}
		val center = floatArrayOf(2000f, 1500f)
		r.sourceToRotated.mapPoints(center)
		assertTrue(abs(center[0] - selected.centerX()) < .01f)
		assertTrue(abs(center[1] - selected.centerY()) < .01f)
	}

	@Test
	fun samplingLimitsPixelCountAndLongEdges() {
		assertEquals(1, regionSampleSize(2048, 2048))
		assertEquals(2, regionSampleSize(2049, 2048))
		assertEquals(2, regionSampleSize(5000, 10))
		assertEquals(2, regionSampleSize(4096, 4096))
		assertEquals(4, regionSampleSize(8160, 6120))
		assertEquals(1, regionSampleSize(4096, 1024))
		assertEquals(2, regionSampleSize(4096, 1025))
	}

	@Test
	fun higherLimitAllowsWholeCameraImages() {
		val heap = 1024L * 1024 * 1024
		assertEquals(2, regionSampleSize(4000, 3000))
		assertEquals(1, regionSampleSize(4000, 3000, GalleryScanResolution.MP_12.limits(heap)))
		assertEquals(2, regionSampleSize(4000, 3000, GalleryScanResolution.MP_8.limits(heap)))
		assertEquals(1, regionSampleSize(8160, 6120, GalleryScanResolution.MP_50.limits(heap)))
		assertEquals(1, regionSampleSize(12000, 9000, GalleryScanResolution.ORIGINAL.limits(heap)))
	}

	@Test
	fun largeResolutionChoicesRespectMemoryBudget() {
		val heap = 64L * 1024 * 1024
		for (resolution in GalleryScanResolution.values()) {
			val limits = resolution.limits(heap)
			val sample = regionSampleSize(8160, 6120, limits)
			assertTrue(sample >= 4)
			assertTrue(limits.contains((8160 + sample - 1) / sample, (6120 + sample - 1) / sample))
			assertTrue(limits.maxPixels <= heap / 8)
		}
	}
}
