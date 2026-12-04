package de.markusfisch.android.binaryeye.preference

internal enum class GalleryScanStrategy(val value: String) {
	FAST("fast"),
	AUTOMATIC("automatic"),
	MAXIMUM_QUALITY("maximum_quality");

	companion object {
		fun fromValue(value: String?): GalleryScanStrategy =
			values().firstOrNull { it.value == value } ?: AUTOMATIC
	}
}

// A non-null attempt with a null result means the bitmap was decoded but
// no barcode was found. A null attempt means higher resolution was unavailable.
internal data class HighResolutionScan<T>(val result: T?)

internal fun <T : Any> GalleryScanStrategy.scan(
	preview: () -> T?,
	highResolution: () -> HighResolutionScan<T>?
): T? = when (this) {
	GalleryScanStrategy.FAST -> preview()
	GalleryScanStrategy.AUTOMATIC -> preview() ?: highResolution()?.result
	GalleryScanStrategy.MAXIMUM_QUALITY -> {
		val attempt = highResolution()
		if (attempt == null) preview() else attempt.result
	}
}
