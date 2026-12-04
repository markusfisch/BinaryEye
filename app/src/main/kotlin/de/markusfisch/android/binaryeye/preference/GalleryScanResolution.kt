package de.markusfisch.android.binaryeye.preference

internal enum class GalleryScanResolution(
	val value: String,
	private val maxPixels: Long,
	private val maxDimension: Int
) {
	DEFAULT("4", 4L * 1024 * 1024, 4096),
	MP_8("8", 8_000_000, 8192),
	MP_12("12", 12_000_000, 8192),
	MP_24("24", 24_000_000, 8192),
	MP_50("50", 50_000_000, 16384),
	ORIGINAL("original", Long.MAX_VALUE, Int.MAX_VALUE);

	fun limits(maxMemory: Long): GalleryScanLimits {
		// Allow for two ARGB_8888 bitmaps. This is an upper bound,
		// not a guarantee that the allocation will succeed.
		val memoryPixels = maxOf(DEFAULT.maxPixels, maxMemory / 8)
		return GalleryScanLimits(
			minOf(maxPixels, memoryPixels),
			maxDimension
		)
	}

	companion object {
		fun fromValue(value: String?): GalleryScanResolution =
			values().firstOrNull { it.value == value } ?: DEFAULT
	}
}

internal data class GalleryScanLimits(val maxPixels: Long, val maxDimension: Int) {
	fun contains(width: Int, height: Int): Boolean =
		width > 0 && height > 0 && width <= maxDimension &&
				height <= maxDimension && width.toLong() * height <= maxPixels

	companion object {
		val DEFAULT = GalleryScanResolution.DEFAULT.limits(0)
	}
}
