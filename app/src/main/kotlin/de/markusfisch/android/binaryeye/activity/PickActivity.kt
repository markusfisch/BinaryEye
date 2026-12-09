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
	private val formats = prefs.barcodeFormats.toFormatSet()
	private var scanJob: Job? = null
	private val scanLock = Mutex()
	private var detailCrop: Crop? = null
	private var detailScanItem: MenuItem? = null
	private var importedImage: ImportedImage? = null

	private var cropImageView: CropImageView? = null
	private var detectorView: DetectorView? = null
	private var detailProgress: View? = null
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
		detailProgress = findViewById(R.id.detail_progress)

		val uri = getImageUri()
		lifecycleScope.launch(Dispatchers.IO) {
			uri?.let { openImageUri(it) }.use { image ->
				withContext(Dispatchers.Main) {
					if (isFinishing) return@withContext
					if (image == null) {
						applicationContext.toast(R.string.error_no_content)
						finish()
					} else {
						importedImage = image
						initImageViews(image.preview)
					}
				}
				if (image != null) awaitCancellation()
			}
		}
	}

	private fun initImageViews(bitmap: Bitmap) {
		cropImageView = (findViewById(R.id.image) as CropImageView).apply {
			restrictTranslation = false
			freeRotation = prefs.freeRotation
			onScan = {
				scanWithinBounds()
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
			scanWithinBounds()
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

	private fun updateDetailScanItem() {
		val crop = detectorView?.currentCrop()
		detailScanItem?.isVisible = crop != null && canScanDetail(crop)
	}

	private fun canScanDetail(crop: Crop): Boolean {
		val bounds = cropImageView?.getBoundsRect() ?: return false
		val zoomed = crop.image.width() > bounds.width() + 1f ||
			crop.image.height() > bounds.height() + 1f
		return zoomed && importedImage?.hasMoreDetail(
			getNormalizedRoi(crop.image, crop.roi), crop.rotation
		) == true
	}

	private fun scanWithinBounds(detail: Boolean = false) {
		val image = importedImage ?: return
		val dv = detectorView ?: return
		val crop = dv.currentCrop() ?: return
		updateDetailScanItem()
		if (detail) {
			if (!canScanDetail(crop) || (detailCrop == crop && scanJob?.isActive == true)) return
		} else if (detailCrop == crop) {
			// A delayed preview callback must not supersede a scan of the same selection.
			return
		}
		scanJob?.cancel()
		detailCrop = if (detail) crop else null
		detailScanItem?.isEnabled = !detail
		detailProgress?.visibility = if (detail) View.VISIBLE else View.GONE
		val previousResult = result?.takeIf { detail && it.first == crop }
		result = previousResult
		scanJob = lifecycleScope.launch {
			var loadFailed = false
			try {
				val decoded = withContext(Dispatchers.IO) {
					// Cancellation cannot interrupt a native decode.
					scanLock.withLock {
						val roi = getNormalizedRoi(crop.image, crop.roi)
						val bitmap = if (detail) {
							image.decodeRegion(roi, crop.rotation)
						} else {
							image.preview.crop(roi, crop.rotation, crop.pivotX, crop.pivotY)
						}
						if (bitmap == null) {
							loadFailed = detail
							return@withLock null
						}
						try {
							ensureActive()
							bitmap.decode { ensureActive() }?.firstOrNull()?.let { scan ->
								scan to resultMatrix(crop, bitmap.width, bitmap.height)
							}
						} catch (_: OutOfMemoryError) {
							loadFailed = detail
							null
						} finally {
							if (bitmap !== image.preview) bitmap.recycle()
						}
					}
				}
				if (isFinishing || crop != dv.currentCrop()) return@launch
				if (decoded != null) {
					val (scan, matrix) = decoded
					result = crop to scan
					scanFeedback()
					dv.update(matrix.mapPosition(scan.position, dv.coordinates))
				} else if (loadFailed) {
					applicationContext.toast(R.string.error_loading_detail)
				} else if (detail && previousResult == null) {
					// Keep quiet if the preview already found a barcode here.
					applicationContext.toast(R.string.no_barcode_found)
				}
			} finally {
				if (detailCrop === crop) {
					detailScanItem?.isEnabled = true
					detailProgress?.visibility = View.GONE
				}
			}
		}
	}

	private fun resultMatrix(crop: Crop, width: Int, height: Int): Matrix {
		val (roi, image) = crop
		val left = max(roi.left, image.left.roundToInt())
		val top = max(roi.top, image.top.roundToInt())
		val right = min(roi.right, image.right.roundToInt())
		val bottom = min(roi.bottom, image.bottom.roundToInt())
		return Matrix().apply {
			setScale((right - left).toFloat() / width, (bottom - top).toFloat() / height)
			postTranslate(left.toFloat(), top.toFloat())
		}
	}

	// By default, ZXing uses LOCAL_AVERAGE, but this does not work
	// well with inverted barcodes on low-contrast backgrounds.
	// Check for cancellation between the two passes, since a native
	// decode of a full resolution region can take a while.
	private inline fun Bitmap.decode(checkCancelled: () -> Unit) = run {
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
		) ?: run {
			checkCancelled()
			ZxingCpp.readBitmap(
				this, 0, 0, width, height, 0,
				options.apply { binarizer = Binarizer.GLOBAL_HISTOGRAM }
			)
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		detectorView?.storeCropHandlePos()
		releaseToneGenerators()
	}

	override fun onCreateOptionsMenu(menu: Menu): Boolean {
		menuInflater.inflate(R.menu.activity_pick, menu)
		detailScanItem = menu.findItem(R.id.scan_detail).apply {
			isEnabled = detailCrop == null || scanJob?.isActive != true
		}
		updateDetailScanItem()
		freeRotationItem = menu.findItem(R.id.toggle_free).apply {
			updateFreeRotationIcon()
		}
		return true
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		return when (item.itemId) {
			R.id.scan_detail -> {
				scanWithinBounds(detail = true)
				true
			}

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
