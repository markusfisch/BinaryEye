package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.applyLocale
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.checkUrl
import de.markusfisch.android.binaryeye.content.getContentPreview
import de.markusfisch.android.binaryeye.content.parseData
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.database.contentBytes
import de.markusfisch.android.binaryeye.database.resultText
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.fragment.withLocalNetworkPermission
import de.markusfisch.android.binaryeye.graphics.ImportedImage
import de.markusfisch.android.binaryeye.graphics.crop
import de.markusfisch.android.binaryeye.graphics.mapPosition
import de.markusfisch.android.binaryeye.graphics.openImageUri
import de.markusfisch.android.binaryeye.media.releaseToneGenerators
import de.markusfisch.android.binaryeye.net.isExternalBrowserSendType
import de.markusfisch.android.binaryeye.view.colorSystemAndToolBars
import de.markusfisch.android.binaryeye.view.initBars
import de.markusfisch.android.binaryeye.view.initToolbarTooltips
import de.markusfisch.android.binaryeye.view.scanFeedback
import de.markusfisch.android.binaryeye.view.setTopBarPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.wrapTitle
import de.markusfisch.android.binaryeye.widget.CropImageView
import de.markusfisch.android.binaryeye.widget.DetectorView
import de.markusfisch.android.binaryeye.widget.ResultMarkersView
import de.markusfisch.android.binaryeye.widget.ToolbarFadeView
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.binaryeye.zxingcpp.readOrNull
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
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PickActivity : AppCompatActivity() {
	private val formats = prefs.barcodeFormats.toFormatSet()
	private var scanJob: Job? = null
	private val scanLock = Mutex()
	private var scanCrop: Crop? = null
	private var detailCrop: Crop? = null
	private var openWhenDone = false
	private var detailScanButton: View? = null
	private var importedImage: ImportedImage? = null

	private var cropImageView: CropImageView? = null
	private var detectorView: DetectorView? = null
	private var detailProgress: View? = null
	private var markersView: ResultMarkersView? = null
	private var freeRotationButton: TextView? = null
	private var found: Found? = null
	private var snackbar: Snackbar? = null
	private val tapDown = PointF()
	private var tapDownTime = 0L
	private var tapCandidate = false

	override fun attachBaseContext(base: Context?) {
		base?.applyLocale(prefs.customLocale)
		super.attachBaseContext(base)
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setContentView(R.layout.activity_pick)
		initToolbarTooltips()

		// Necessary to get the right translation after setting a custom
		// locale.
		setTitle(R.string.pick_code_to_scan)

		initBars()
		findViewById<Toolbar>(R.id.toolbar).apply {
			wrapTitle()
			// Next to the way back.
			setContentInsetsRelative(
				contentInsetStart + resources.getDimensionPixelSize(R.dimen.back_space),
				contentInsetEnd
			)
		}
		findViewById<View>(R.id.top_controls).setTopBarPaddingFromWindowInsets()
		initActions()
		supportFragmentManager.addOnBackStackChangedListener {
			colorSystemAndToolBars(this@PickActivity)
		}

		detectorView = (findViewById(R.id.detector_view) as DetectorView).apply {
			setTopBarPaddingFromWindowInsets()
			// The way back is on the other side.
			cropHandleAtEnd = true
			cropHandleName = "picker_crop_handle"
			this@PickActivity.findViewById<ToolbarFadeView>(
				R.id.toolbar_fade
			).keepClear = roi
		}
		detailProgress = findViewById(R.id.detail_progress)
		markersView = findViewById(R.id.result_markers)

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
			onMove = {
				clearMarkers()
			}
			runAfterLayout = {
				minWidth = min(
					minWidth / 2f,
					max(bitmap.width, bitmap.height).toFloat()
				)
				// The crop is known after the layout of its view only.
				detectorView?.apply {
					doOnLayout { fitIntoCrop(roi) }
				}
			}
			setImageBitmap(bitmap)
			requestLayout()
		}

		detectorView?.onRoiChange = {
			clearMarkers()
		}
		detectorView?.onRoiChanged = {
			scanWithinBounds()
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

	// The barcodes found in a crop, with their corners in view
	// coordinates for the markers.
	private class Found(
		val crop: Crop,
		val results: List<Result>,
		val markers: List<FloatArray>,
		var selected: Int
	)

	// Detect taps without getting in the way of panning, zooming and
	// moving the crop handle.
	override fun dispatchTouchEvent(event: MotionEvent): Boolean {
		when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				tapDown.set(event.x, event.y)
				tapDownTime = event.eventTime
				tapCandidate = true
			}

			MotionEvent.ACTION_POINTER_DOWN,
			MotionEvent.ACTION_CANCEL -> tapCandidate = false

			MotionEvent.ACTION_MOVE -> if (tapCandidate) {
				val slop = ViewConfiguration.get(this).scaledTouchSlop
				val dx = event.x - tapDown.x
				val dy = event.y - tapDown.y
				if (dx * dx + dy * dy > slop * slop) {
					tapCandidate = false
				}
			}

			MotionEvent.ACTION_UP -> if (tapCandidate &&
				event.eventTime - tapDownTime < ViewConfiguration.getLongPressTimeout()
			) {
				tapCandidate = false
				val handled = super.dispatchTouchEvent(event)
				selectMarkerAt(event.x, event.y)
				return handled
			}
		}
		return super.dispatchTouchEvent(event)
	}

	private fun selectMarkerAt(windowX: Float, windowY: Float) {
		val mv = markersView ?: return
		val f = found ?: return
		if (f.markers.isEmpty() || isOverControls(windowX, windowY)) {
			return
		}
		val location = IntArray(2)
		mv.getLocationInWindow(location)
		val index = mv.indexAt(windowX - location[0], windowY - location[1])
		if (index > -1) {
			f.selected = index
			mv.selected = index
			showSummary(f.results[index])
		}
	}

	// Tell what's in the tapped barcode and offer to open it.
	private fun showSummary(r: Result) {
		snackbar?.dismiss()
		snackbar = Snackbar.make(
			findViewById(R.id.main),
			scanSummary(this, r.toScan()),
			Snackbar.LENGTH_INDEFINITE
		).setAction(R.string.open) {
			openResult(r)
		}.setAnchorView(R.id.pick_actions).setTextMaxLines(4).also { it.show() }
	}

	private fun clearMarkers() {
		markersView?.clear()
		snackbar?.dismiss()
		snackbar = null
	}

	private fun isOverControls(windowX: Float, windowY: Float): Boolean {
		val rect = Rect()
		val location = IntArray(2)
		return listOf(R.id.back, R.id.pick_actions).any { id ->
			val view = findViewById<View>(id) ?: return@any false
			view.getLocationInWindow(location)
			rect.set(
				location[0],
				location[1],
				location[0] + view.width,
				location[1] + view.height
			)
			view.isShown && rect.contains(windowX.toInt(), windowY.toInt())
		}
	}

	private fun DetectorView.currentCrop(): Crop? {
		val civ = cropImageView ?: return null
		val image = civ.mappedRect ?: return null
		return Crop(
			if (roi.width() < 1) civ.getBoundsRect() else Rect(roi),
			RectF(image),
			civ.imageRotation
		)
	}

	private fun updateDetailScanItem() {
		val crop = detectorView?.currentCrop()
		detailScanButton?.isVisible = crop != null && canScanDetail(crop)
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
			if (!canScanDetail(crop) || (crop.isSameAs(detailCrop) && isScanning(crop))) return
		} else if (crop.isSameAs(detailCrop) || isScanning(crop)) {
			// A delayed preview callback must not supersede a scan of the same selection.
			return
		}
		scanJob?.cancel()
		scanCrop = crop
		openWhenDone = false
		detailCrop = if (detail) crop else null
		detailScanButton?.isEnabled = !detail
		detailProgress?.visibility = if (detail) View.VISIBLE else View.GONE
		val previous = found?.takeIf { detail && it.crop.isSameAs(crop) }
		found = previous
		if (previous == null) {
			clearMarkers()
		}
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
							image.preview.crop(roi, crop.rotation)
						}
						if (bitmap == null) {
							loadFailed = detail
							return@withLock null
						}
						try {
							ensureActive()
							bitmap.decode { ensureActive() }?.takeIf {
								it.isNotEmpty()
							}?.let { results ->
								results to resultMatrix(crop, bitmap.width, bitmap.height)
							}
						} catch (_: OutOfMemoryError) {
							loadFailed = detail
							null
						} finally {
							if (bitmap !== image.preview) bitmap.recycle()
						}
					}
				}
				if (isFinishing || !crop.isSameAs(dv.currentCrop())) return@launch
				// Don't open anything if the app is no longer in front.
				val open = openWhenDone &&
						lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
				if (decoded != null &&
					// Keep the preview's results if it found more.
					decoded.first.size >= (previous?.results?.size ?: 0)
				) {
					val (results, matrix) = decoded
					val markers = results.map { result ->
						// Corners of linear barcodes may coincide.
						val corners = FloatArray(8)
						corners.copyOf(matrix.mapPosition(result.position, corners))
					}
					// A single barcode needs no choice.
					val selected = if (results.size == 1) 0 else -1
					val f = Found(crop, results, markers, selected)
					found = f
					snackbar?.dismiss()
					markersView?.setMarkers(markers, selected)
					scanFeedback()
					if (open) {
						openFound(f)
					}
				} else if (loadFailed) {
					applicationContext.toast(R.string.error_loading_detail)
				} else if (detail && previous == null) {
					// Keep quiet if the preview already found a barcode here.
					applicationContext.toast(R.string.no_barcode_found)
				} else if (open) {
					scanDetailAndOpen(crop)
				}
			} finally {
				if (detailCrop === crop) {
					detailScanButton?.isEnabled = true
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
			maxNumberOfSymbols = MAX_SYMBOLS,
			formats = formats
		)
		readOrNull {
			ZxingCpp.readBitmap(
				this, 0, 0, width, height, 0,
				options.apply { binarizer = Binarizer.LOCAL_AVERAGE }
			)
		}?.takeIf { it.isNotEmpty() } ?: run {
			checkCancelled()
			readOrNull {
				ZxingCpp.readBitmap(
					this, 0, 0, width, height, 0,
					options.apply { binarizer = Binarizer.GLOBAL_HISTOGRAM }
				)
			}
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		detectorView?.storeCropHandlePos()
		releaseToneGenerators()
	}

	private fun initActions() {
		fun <T : View> onClick(id: Int, action: () -> Unit): T =
			findViewById<T>(id).apply { setOnClickListener { action() } }
		onClick<View>(R.id.back, ::finish)
		onClick<View>(R.id.rotate, ::rotateClockwise)
		freeRotationButton = onClick(R.id.toggle_free) {
			prefs.freeRotation = prefs.freeRotation xor true
			cropImageView?.freeRotation = prefs.freeRotation
			updateFreeRotationButton()
		}
		updateFreeRotationButton()
		detailScanButton = onClick(R.id.scan_detail) {
			scanWithinBounds(detail = true)
		}
		onClick<View>(R.id.scan, ::showResult)
	}

	private fun updateFreeRotationButton() {
		freeRotationButton?.apply {
			isSelected = prefs.freeRotation
			setCompoundDrawablesRelativeWithIntrinsicBounds(
				0,
				if (prefs.freeRotation) {
					R.drawable.ic_action_rotation_unlocked
				} else {
					R.drawable.ic_action_rotation_locked
				},
				0,
				0
			)
			TextViewCompat.setCompoundDrawableTintList(
				this,
				ContextCompat.getColorStateList(context, R.color.control)
			)
		}
	}

	private fun rotateClockwise() {
		val civ = cropImageView ?: return
		civ.imageRotation = (civ.imageRotation + 90) % 360
	}

	private fun isScanning(crop: Crop) =
		crop.isSameAs(scanCrop) && scanJob?.isActive == true

	private fun showResult() {
		val crop = detectorView?.currentCrop()
		val f = found?.takeIf { it.crop.isSameAs(crop) }
		when {
			f != null -> openFound(f)
			crop == null -> applicationContext.toast(R.string.no_barcode_found)
			isScanning(crop) -> openWhenDone = true
			crop.isSameAs(scanCrop) -> scanDetailAndOpen(crop)
			else -> {
				// The image has just been moved.
				scanWithinBounds()
				openWhenDone = true
			}
		}
	}

	// The preview may be too coarse for a small barcode.
	private fun scanDetailAndOpen(crop: Crop) {
		if (crop.isSameAs(detailCrop) || !canScanDetail(crop)) {
			applicationContext.toast(R.string.no_barcode_found)
			return
		}
		scanWithinBounds(detail = true)
		openWhenDone = true
	}

	private fun openFound(f: Found) {
		if (f.selected in f.results.indices) {
			openResult(f.results[f.selected])
		} else {
			pickResult(f)
		}
	}

	private fun pickResult(f: Found) {
		MaterialAlertDialogBuilder(this)
			.setTitle(R.string.pick_code_to_scan)
			.setItems(
				f.results.map {
					"${it.format.name.prettifyFormatName()}: ${it.resultText.take(64)}"
				}.toTypedArray()
			) { _, which ->
				f.selected = which
				markersView?.selected = which
				openResult(f.results[which])
			}
			.show()
	}

	private fun openResult(r: Result) {
		// The sheet would open above the camera, not above the image.
		fun open() {
			showResult(r, showSheet = false)
			finish()
		}
		// Keep this activity alive while permission is requested, so the
		// pending scan can be forwarded before finishing.
		if (prefs.sendScanActive &&
			prefs.sendScanUrl.isNotEmpty() &&
			!isExternalBrowserSendType(prefs.sendScanType)
		) {
			withLocalNetworkPermission { open() }
			return
		}
		open()
	}
}

internal data class Crop(
	val roi: Rect,
	val image: RectF,
	val rotation: Float
) {
	// Every layout calculates the image anew, what may turn 180 into -180
	// degrees and move the image by a fraction of a pixel.
	fun isSameAs(other: Crop?) = other != null &&
			roi == other.roi &&
			abs(image.left - other.image.left) < 1f &&
			abs(image.top - other.image.top) < 1f &&
			abs(image.right - other.image.right) < 1f &&
			abs(image.bottom - other.image.bottom) < 1f &&
			abs((rotation - other.rotation).IEEErem(360f)) < .1f
}

private const val MAX_SYMBOLS = 32

// Format and content type, a short preview of the content and a
// warning for deceptive links.
internal fun scanSummary(context: Context, scan: Scan): String {
	val bytes = contentBytes(scan.text, scan.raw)
	val format = scan.format.name
	val parsedData = parseData(context, scan.text, bytes, format)
	val type = parsedData.type
	val title = format.prettifyFormatName().let {
		if (type == ParsedContentType.UNKNOWN) {
			it
		} else {
			context.getString(R.string.scan_meta_data, it, context.getString(type.resId))
		}
	}
	val lines = mutableListOf<CharSequence>(
		title,
		parsedData.getContentPreview(scan.text, bytes)
	)
	if (checkUrl(scan.text)?.warnings?.any { it.blocksOpeningImmediately } == true) {
		lines.add("⚠ " + context.getString(R.string.url_warning_title))
	}
	return lines.joinToString("\n")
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
