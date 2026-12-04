package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.applyLocale
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.fragment.withLocalNetworkPermission
import de.markusfisch.android.binaryeye.graphics.ImportedImage
import de.markusfisch.android.binaryeye.graphics.crop
import de.markusfisch.android.binaryeye.graphics.mapPosition
import de.markusfisch.android.binaryeye.graphics.openImageUri
import de.markusfisch.android.binaryeye.media.releaseToneGenerators
import de.markusfisch.android.binaryeye.preference.HighResolutionScan
import de.markusfisch.android.binaryeye.preference.scan
import de.markusfisch.android.binaryeye.view.colorSystemAndToolBars
import de.markusfisch.android.binaryeye.view.initBars
import de.markusfisch.android.binaryeye.view.scanFeedback
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.widget.CropImageView
import de.markusfisch.android.binaryeye.widget.DetectorView
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp
import de.markusfisch.android.zxingcpp.ZxingCpp.Binarizer
import de.markusfisch.android.zxingcpp.ZxingCpp.ReaderOptions
import de.markusfisch.android.zxingcpp.ZxingCpp.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PickActivity : AppCompatActivity() {
	private val parentJob = Job()
	private val scope = CoroutineScope(Dispatchers.IO + parentJob)
	private val formats = prefs.barcodeFormats.toFormatSet()
	private var scanJob: Job? = null
	private val scanLock = Mutex()
	private val galleryScanStrategy = prefs.galleryScanStrategy
	private val galleryScanLimits = prefs.galleryScanResolution.limits(
		Runtime.getRuntime().maxMemory()
	)

	private var cropImageView: CropImageView? = null
	private var detectorView: DetectorView? = null
	private var freeRotationItem: MenuItem? = null
	private var result: Pair<Crop, Result>? = null

	override fun attachBaseContext(base: Context?) {
		base?.applyLocale(prefs.customLocale)
		super.attachBaseContext(base)
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setContentView(R.layout.activity_pick)

		// Necessary to get the right translation after setting a custom
		// locale.
		setTitle(R.string.pick_code_to_scan)

		initBars()
		supportFragmentManager.addOnBackStackChangedListener {
			colorSystemAndToolBars(this@PickActivity)
		}

		detectorView = (findViewById(R.id.detector_view) as DetectorView).apply {
			setPaddingFromWindowInsets()
			cropHandleName = "picker_crop_handle"
		}

		val uri = getImageUri()
		lifecycleScope.launch(Dispatchers.IO) {
			// Own the original image descriptor until the picker is destroyed.
			// This also closes it if image loading is cancelled.
			uri?.let { openImageUri(it) }.use { image ->
				withContext(Dispatchers.Main) {
					if (!isFinishing) {
						if (image == null) {
							applicationContext.toast(R.string.error_no_content)
							finish()
						} else {
							initImageViews(image)
						}
					}
				}
				if (image != null) {
					awaitCancellation()
				}
			}
		}
	}

	private fun initImageViews(image: ImportedImage) {
		val bitmap = image.preview
		cropImageView = (findViewById(R.id.image) as CropImageView).apply {
			restrictTranslation = false
			freeRotation = prefs.freeRotation
			onScan = {
				scanWithinBounds(image)
			}
			runAfterLayout = {
				minWidth = min(
					minWidth / 2f,
					max(bitmap.width, bitmap.height).toFloat()
				)
			}
			setImageBitmap(bitmap)
			requestLayout()
		}

		detectorView?.onRoiChanged = {
			scanWithinBounds(image)
		}

		findViewById<View>(R.id.scan).setOnClickListener {
			showResult()
		}
	}

	private fun getImageUri(): Uri? {
		if (intent.type?.startsWith("image/") != true) {
			return null
		}
		return when (intent.action) {
			Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(
				intent, Intent.EXTRA_STREAM, Uri::class.java
			)
			Intent.ACTION_VIEW -> intent.data
			else -> null
		}
	}

	private data class Crop(
		val roi: Rect,
		val image: RectF,
		val rotation: Float,
		val pivotX: Float,
		val pivotY: Float
	)

	private fun DetectorView.currentCrop(): Crop? {
		val civ = cropImageView ?: return null
		val image = civ.mappedRect ?: return null
		return Crop(
			if (roi.width() < 1) civ.getBoundsRect() else Rect(roi),
			RectF(image),
			civ.imageRotation,
			civ.pivotX,
			civ.pivotY
		)
	}

	private fun scanWithinBounds(image: ImportedImage) {
		val dv = detectorView ?: return
		val crop = dv.currentCrop() ?: return
		val (viewRoi, mappedRect, imageRotation, pivotX, pivotY) = crop
		result = null
		scanJob?.cancel()
		scanJob = scope.launch {
			// Cancelling a coroutine cannot interrupt a native decode.
			// Serialize scans so rapidly changing the ROI cannot accumulate
			// several large bitmaps and native readers at the same time.
			val roi = getNormalizedRoi(mappedRect, viewRoi)
			val decoded = try {
				scanLock.withLock {
					galleryScanStrategy.scan(
						preview = {
							ensureActive()
							image.preview.crop(roi, imageRotation, pivotX, pivotY)?.let { bitmap ->
								try {
									decodeCrop(bitmap)
								} finally {
									if (bitmap !== image.preview) {
										bitmap.recycle()
									}
								}
							}
						},
						highResolution = {
							ensureActive()
							image.decodeRegion(roi, imageRotation, galleryScanLimits)?.let { bitmap ->
								try {
									ensureActive()
									HighResolutionScan(decodeCrop(bitmap))
								} finally {
									bitmap.recycle()
								}
							}
						}
					)
				}
			} catch (_: OutOfMemoryError) {
				null
			} ?: return@launch
			val (scan, width, height) = decoded
			val croppedInView = Rect(
				max(viewRoi.left, mappedRect.left.roundToInt()),
				max(viewRoi.top, mappedRect.top.roundToInt()),
				min(viewRoi.right, mappedRect.right.roundToInt()),
				min(viewRoi.bottom, mappedRect.bottom.roundToInt())
			)
			val matrix = Matrix().apply {
				setScale(
					croppedInView.width().toFloat() / width,
					croppedInView.height().toFloat() / height
				)
				postTranslate(
					croppedInView.left.toFloat(),
					croppedInView.top.toFloat()
				)
			}
			withContext(Dispatchers.Main) {
				if (isFinishing || crop != dv.currentCrop()) {
					return@withContext
				}
				result = crop to scan
				scanFeedback()
				dv.update(
					matrix.mapPosition(
						scan.position,
						dv.coordinates
					)
				)
			}
		}
	}

	private data class DecodedCrop(val result: Result, val width: Int, val height: Int)

	private fun decodeCrop(bitmap: Bitmap): DecodedCrop? =
		bitmap.decode()?.let {
			DecodedCrop(it, bitmap.width, bitmap.height)
		}

	// By default, ZXing uses LOCAL_AVERAGE, but this does not work
	// well with inverted barcodes on low-contrast backgrounds.
	private fun Bitmap.decode() = run {
		val options = ReaderOptions(
			tryHarder = true,
			tryRotate = true,
			tryInvert = true,
			tryDownscale = true,
			maxNumberOfSymbols = 1,
			formats = formats
		)
		ZxingCpp.readBitmap(
			this, 0, 0, width, height, 0,
			options.apply { binarizer = Binarizer.LOCAL_AVERAGE }
		)?.firstOrNull() ?: ZxingCpp.readBitmap(
			this, 0, 0, width, height, 0,
			options.apply { binarizer = Binarizer.GLOBAL_HISTOGRAM }
		)?.firstOrNull()
	}

	override fun onDestroy() {
		super.onDestroy()
		detectorView?.storeCropHandlePos()
		parentJob.cancel()
		releaseToneGenerators()
	}

	override fun onCreateOptionsMenu(menu: Menu): Boolean {
		menuInflater.inflate(R.menu.activity_pick, menu)
		freeRotationItem = menu.findItem(R.id.toggle_free).apply {
			updateFreeRotationIcon()
		}
		return true
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		return when (item.itemId) {
			R.id.rotate -> {
				rotateClockwise()
				true
			}

			R.id.toggle_free -> {
				prefs.freeRotation = prefs.freeRotation xor true
				cropImageView?.freeRotation = prefs.freeRotation
				freeRotationItem?.updateFreeRotationIcon()
				true
			}

			else -> super.onOptionsItemSelected(item)
		}
	}

	private fun MenuItem.updateFreeRotationIcon() {
		setIcon(
			if (prefs.freeRotation) {
				R.drawable.ic_action_rotation_unlocked
			} else {
				R.drawable.ic_action_rotation_locked
			}
		)
	}

	private fun rotateClockwise() {
		val civ = cropImageView ?: return
		civ.imageRotation = (civ.imageRotation + 90) % 360
	}

	private fun showResult() {
		val r = result?.takeIf { (crop, _) -> crop == detectorView?.currentCrop() }?.second
		// Keep this activity alive while permission is requested, so the
		// pending scan can be forwarded before finishing.
		if (r != null && prefs.sendScanActive &&
			prefs.sendScanUrl.isNotEmpty() && prefs.sendScanType != "4"
		) {
			withLocalNetworkPermission {
				showResult(r)
				finish()
			}
			return
		}
		if (r != null) {
			showResult(r)
			finish()
		} else {
			applicationContext.toast(R.string.no_barcode_found)
		}
	}
}

private fun getNormalizedRoi(imageRect: RectF, roi: Rect): RectF {
	val w = imageRect.width()
	val h = imageRect.height()
	return RectF(
		(roi.left - imageRect.left) / w,
		(roi.top - imageRect.top) / h,
		(roi.right - imageRect.left) / w,
		(roi.bottom - imageRect.top) / h
	)
}
