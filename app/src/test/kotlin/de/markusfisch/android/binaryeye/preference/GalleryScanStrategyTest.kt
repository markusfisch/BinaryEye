package de.markusfisch.android.binaryeye.preference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryScanStrategyTest {
	@Test
	fun fastNeverDecodesHighResolution() {
		val result = GalleryScanStrategy.FAST.scan<String>(
			preview = { null },
			highResolution = { error("Should not decode the original image") }
		)
		assertNull(result)
	}

	@Test
	fun automaticStopsAfterSuccessfulPreview() {
		val result = GalleryScanStrategy.AUTOMATIC.scan(
			preview = { "preview" },
			highResolution = { error("Should not decode the original image") }
		)
		assertEquals("preview", result)
	}

	@Test
	fun automaticRetriesAfterFailedPreview() {
		val calls = mutableListOf<String>()
		val result = GalleryScanStrategy.AUTOMATIC.scan(
			preview = {
				calls.add("preview")
				null
			},
			highResolution = {
				calls.add("high")
				HighResolutionScan("original")
			}
		)
		assertEquals("original", result)
		assertEquals(listOf("preview", "high"), calls)
	}

	@Test
	fun maximumQualitySkipsPreviewWhenHigherResolutionIsAvailable() {
		val result = GalleryScanStrategy.MAXIMUM_QUALITY.scan(
			preview = { error("Should not scan the preview") },
			highResolution = { HighResolutionScan("original") }
		)
		assertEquals("original", result)
	}

	@Test
	fun maximumQualityDoesNotRetryAfterFailedHighResolutionScan() {
		val result = GalleryScanStrategy.MAXIMUM_QUALITY.scan<String>(
			preview = { error("Should not retry a lower resolution") },
			highResolution = { HighResolutionScan(null) }
		)
		assertNull(result)
	}

	@Test
	fun maximumQualityFallsBackWhenHigherResolutionIsUnavailable() {
		val calls = mutableListOf<String>()
		val result = GalleryScanStrategy.MAXIMUM_QUALITY.scan(
			preview = {
				calls.add("preview")
				"preview"
			},
			highResolution = {
				calls.add("high")
				null
			}
		)
		assertEquals("preview", result)
		assertEquals(listOf("high", "preview"), calls)
	}

	@Test
	fun missingAndUnknownValuesUseAutomatic() {
		assertEquals(GalleryScanStrategy.AUTOMATIC, GalleryScanStrategy.fromValue(null))
		assertEquals(GalleryScanStrategy.AUTOMATIC, GalleryScanStrategy.fromValue("unknown"))
		for (strategy in GalleryScanStrategy.values()) {
			assertEquals(strategy, GalleryScanStrategy.fromValue(strategy.value))
		}
	}
}
