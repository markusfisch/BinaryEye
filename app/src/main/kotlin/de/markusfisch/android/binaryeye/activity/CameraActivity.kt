package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.EditText
import android.widget.Spinner
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.Toolbar
import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.TorchState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.core.view.children
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.setupFormatSpinner
import de.markusfisch.android.binaryeye.app.ActionSheetOptions
import de.markusfisch.android.binaryeye.app.FormAction
import de.markusfisch.android.binaryeye.app.PERMISSION_CAMERA
import de.markusfisch.android.binaryeye.app.applyLocale
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.hasBluetoothPermission
import de.markusfisch.android.binaryeye.app.hasCameraPermission
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.shortcutProfile
import de.markusfisch.android.binaryeye.app.showActionSheet
import de.markusfisch.android.binaryeye.app.showFormSheet
import de.markusfisch.android.binaryeye.automation.buildUrl
import de.markusfisch.android.binaryeye.automation.runAutomatedActions
import de.markusfisch.android.binaryeye.bluetooth.sendBluetoothAsync
import de.markusfisch.android.binaryeye.camera.availableDefaultCameras
import de.markusfisch.android.binaryeye.camera.cameraSelector
import de.markusfisch.android.binaryeye.camera.encodeScanImage
import de.markusfisch.android.binaryeye.content.ScanSequence
import de.markusfisch.android.binaryeye.content.copyToClipboard
import de.markusfisch.android.binaryeye.content.isSequencePart
import de.markusfisch.android.binaryeye.content.startIntentOrToast
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.database.ScanContent
import de.markusfisch.android.binaryeye.database.resultText
import de.markusfisch.android.binaryeye.database.scanText
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.fragment.withLocalNetworkPermission
import de.markusfisch.android.binaryeye.graphics.FrameMetrics
import de.markusfisch.android.binaryeye.graphics.mapPosition
import de.markusfisch.android.binaryeye.graphics.mapViewYToFrame
import de.markusfisch.android.binaryeye.graphics.setCovered
import de.markusfisch.android.binaryeye.graphics.setFrameRoi
import de.markusfisch.android.binaryeye.graphics.setFrameToView
import de.markusfisch.android.binaryeye.kdeconnect.sendToKdeConnect
import de.markusfisch.android.binaryeye.media.releaseToneGenerators
import de.markusfisch.android.binaryeye.net.ContinuousScanSession
import de.markusfisch.android.binaryeye.net.isContinuousScanDeeplink
import de.markusfisch.android.binaryeye.net.isHttpCallback
import de.markusfisch.android.binaryeye.net.isScanDeeplink
import de.markusfisch.android.binaryeye.net.returnTargetLabel
import de.markusfisch.android.binaryeye.net.scanImageMaxSize
import de.markusfisch.android.binaryeye.net.sendAsync
import de.markusfisch.android.binaryeye.net.shouldSendScanImage
import de.markusfisch.android.binaryeye.os.isLocked
import de.markusfisch.android.binaryeye.os.showWhenLocked
import de.markusfisch.android.binaryeye.preference.Preferences
import de.markusfisch.android.binaryeye.text.toRegexOrNull
import de.markusfisch.android.binaryeye.view.errorFeedback
import de.markusfisch.android.binaryeye.view.initBars
import de.markusfisch.android.binaryeye.view.initToolbarTooltips
import de.markusfisch.android.binaryeye.view.scanFeedback
import de.markusfisch.android.binaryeye.view.setTopBarPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.textView
import de.markusfisch.android.binaryeye.view.wrapTitle
import de.markusfisch.android.binaryeye.widget.CropHandleView
import de.markusfisch.android.binaryeye.widget.DetectorView
import de.markusfisch.android.binaryeye.widget.ToolbarFadeView
import de.markusfisch.android.binaryeye.widget.ZoomView
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.binaryeye.zxingcpp.readOrNull
import de.markusfisch.android.binaryeye.zxingcpp.toBarcodeFormatOrNull
import de.markusfisch.android.zxingcpp.ZxingCpp
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import de.markusfisch.android.zxingcpp.ZxingCpp.Binarizer
import de.markusfisch.android.zxingcpp.ZxingCpp.ReaderOptions
import de.markusfisch.android.zxingcpp.ZxingCpp.Result
import de.markusfisch.android.zxingcpp.ZxingCpp.TextMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.min

class CameraActivity : AppCompatActivity() {
	private val analyzerExecutor: ExecutorService =
		Executors.newSingleThreadExecutor()

	// analyzeImage() sets the options that can change for every frame.
	private val readerOptions = ReaderOptions(
		tryInvert = true,
		tryDownscale = true,
		textMode = TextMode.PLAIN
	)

	private lateinit var cameraView: PreviewView
	private lateinit var detectorView: DetectorView
	private lateinit var zoomView: ZoomView
	private lateinit var flashButton: View
	private lateinit var cancelSequenceFab: FloatingActionButton

	private var cameraProvider: ProcessCameraProvider? = null
	private var camera: Camera? = null
	private var preview: Preview? = null
	private var imageAnalysis: ImageAnalysis? = null
	private var sharedTextImport: Job? = null
	private var currentProfile = prefs.profile
	private var shouldStoreSettings = true
	private var formatsToRead = setOf<BarcodeFormat>()

	@Volatile
	private var decoding = true
	private val framePending = AtomicBoolean()
	private var returnResult = false
	private var returnUrlTemplate: String? = null
	private var continuousScan = false
	private var callbackUrl: String? = null
	private lateinit var callbackSession: ContinuousScanSession
	private var callbackDialog: AlertDialog? = null

	@Volatile
	private var callbackDelay = false
	private val continuousBack = object : OnBackPressedCallback(false) {
		override fun handleOnBackPressed() {
			finishContinuousScan()
		}
	}
	private var finishAfterShowingResult = false
	private var selectedCamera = prefs.defaultCamera
	private var bulkMode = prefs.bulkMode
	private var restrictFormat: String? = null
	private var searchTerm: Regex? = null

	@Volatile
	private var ignoreNext: ScanContent? = null

	// The last code that didn't match the search term, so its error
	// isn't repeated for every frame. Kept apart from ignoreNext, so it
	// can't replace the code that was just accepted.
	private var ignoreMismatch: ScanContent? = null
	private var requestCameraPermission = true
	private var useLocalAverage = false

	private var activeSequence: ScanSequence? = null

	// Suppress repeated parts until a different scan is accepted.
	private var completedSequence: ScanSequence? = null

	@Volatile
	private var cameraViewSnapshot = CameraViewSnapshot()

	private data class CameraViewSnapshot(
		val viewWidth: Int = 0,
		val viewHeight: Int = 0,
		val roiLeft: Int = 0,
		val roiTop: Int = 0,
		val roiRight: Int = 0,
		val roiBottom: Int = 0,
		val horizontalCrosshairY: Float = 0f
	) {
		fun isValid() = viewWidth > 0 && viewHeight > 0

		fun toViewRoi() = Rect(roiLeft, roiTop, roiRight, roiBottom)
	}

	private data class CameraFrameMapping(
		val frameRoi: Rect,
		val matrix: Matrix,
		val horizontalCrosshairY: Float
	)

	private val torchObserver = Observer<Int> {
		flashButton.isSelected = it == TorchState.ON
	}

	override fun onRequestPermissionsResult(
		requestCode: Int,
		permissions: Array<String>,
		grantResults: IntArray
	) {
		super.onRequestPermissionsResult(
			requestCode,
			permissions,
			grantResults
		)
		when (requestCode) {
			PERMISSION_CAMERA -> {
				if (grantResults.isNotEmpty() &&
					grantResults[0] != PackageManager.PERMISSION_GRANTED
				) {
					toast(R.string.camera_error)
				} else if (grantResults.isNotEmpty()) {
					bindCameraUseCases()
				}
			}
		}
	}

	override fun onActivityResult(
		requestCode: Int,
		resultCode: Int,
		resultData: Intent?
	) {
		super.onActivityResult(requestCode, resultCode, resultData)
		when (requestCode) {
			PICK_FILE_RESULT_CODE -> {
				if (resultCode == RESULT_OK && resultData != null) {
					val pick = Intent(this, PickActivity::class.java)
					pick.action = Intent.ACTION_VIEW
					pick.setDataAndType(resultData.data, "image/*")
					startActivity(pick)
				}
			}
		}
	}

	override fun attachBaseContext(base: Context?) {
		base?.applyLocale(prefs.customLocale)
		super.attachBaseContext(base)
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		showWhenLocked()
		setContentView(R.layout.activity_camera)
		initToolbarTooltips()

		// Necessary to get the right translation after setting a
		// custom locale.
		setTitle(R.string.scan_code)

		initBars()

		cameraView = findViewById(R.id.camera_view)
		detectorView = findViewById(R.id.detector_view)
		findViewById<CropHandleView>(R.id.crop_handle_view).detectorView = detectorView
		findViewById<ToolbarFadeView>(R.id.toolbar_fade).keepClear = detectorView.roi
		zoomView = findViewById(R.id.zoom)
		flashButton = findViewById(R.id.flash)
		cancelSequenceFab = findViewById(R.id.cancel_sequence)

		initPreviewView()
		initZoom()
		initDetectorView()
		initScanActions()
		initFlash()
		cancelSequenceFab.setOnClickListener {
			cancelActiveSequence()
		}
		callbackSession = ViewModelProvider(this)[ContinuousScanSession::class.java]
		setReturnTarget(intent)
		if (!callbackSession.configured) {
			callbackSession.configure(callbackUrl, state?.getBundle(CALLBACK_STATE))
		}
		onBackPressedDispatcher.addCallback(this, continuousBack)
		callbackSession.state.observe(this) { updateCallbackState() }

		handleSendText(intent)
		if (state == null) {
			// onResume() recreates the activity if the profile changed.
			intent?.shortcutProfile()?.let { name ->
				if (isKnownProfile(name) && canChangeProfile()) {
					prefs.load(this, name)
				}
			}
		}
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		if (callbackSession.blocked) {
			toast(R.string.background_request_failed)
			return
		}
		sharedTextImport?.cancel()
		setIntent(intent)
		setReturnTarget(intent)
		callbackSession.configure(callbackUrl)
		handleSendText(intent)
		intent.shortcutProfile()?.let { name ->
			if (isKnownProfile(name) && name != (currentProfile ?: "")) {
				switchProfile(name)
			}
		}
	}

	private fun isKnownProfile(name: String) = name.isEmpty() ||
			name in prefs.profiles

	override fun onDestroy() {
		super.onDestroy()
		callbackDialog?.dismiss()
		analyzerExecutor.shutdown()
		releaseToneGenerators()
	}

	override fun onResume() {
		super.onResume()
		if (isFinishing || sharedTextImport?.isActive == true) {
			return
		}
		if (firstStart()) {
			startActivity(Intent(this, WelcomeActivity::class.java))
			return
		}
		loadPreferences()
		if (refreshIfProfileChanged()) {
			return
		}
		System.gc()
		setReturnTarget(intent)
		updateCallbackState()
		// Avoid asking multiple times when the user has denied access
		// for this session. Otherwise ActivityCompat.requestPermissions()
		// will trigger onResume() again and again.
		if (hasCameraPermission(requestCameraPermission)) {
			bindCameraUseCases()
		}
		requestCameraPermission = false
	}

	private fun Context.firstStart(): Boolean {
		if (prefs.defaultPreferences.getBoolean(WELCOME_SHOWN, false)) {
			return false
		}
		prefs.defaultPreferences.edit {
			putBoolean(WELCOME_SHOWN, true)
		}
		val packageInfo = packageManager.getPackageInfo(packageName, 0)
		val installedSince = System.currentTimeMillis() -
				packageInfo.firstInstallTime
		return installedSince < 86400000
	}

	private fun refreshIfProfileChanged(): Boolean {
		if (currentProfile == prefs.profile) {
			return false
		}
		shouldStoreSettings = false
		zoomView.ratio = ZoomView.MIN_RATIO
		currentProfile = prefs.profile
		recreate()
		return true
	}

	private fun loadPreferences() {
		detectorView.updateCropHandlePos()
		detectorView.invalidate()
		updateHintsAndTitle()
		if (prefs.bulkMode && bulkMode != prefs.bulkMode) {
			bulkMode = prefs.bulkMode
			invalidateOptionsMenu()
			ignoreNext = null
		}
	}

	private fun updateHintsAndTitle() {
		val restriction = restrictFormat
		formatsToRead = if (restriction != null) {
			setOf(restriction)
		} else {
			prefs.barcodeFormats
		}.toFormatSet()
		updateTitle()
	}

	private fun updateTitle() {
		updateTitleText()
		findViewById<Toolbar>(R.id.toolbar).wrapTitle()
	}

	private fun updateTitleText() {
		activeSequence?.let { sequence ->
			title = getString(
				R.string.read_sequence,
				sequence.count,
				sequence.size
			)
			return
		}
		if (searchTerm != null || restrictFormat != null) {
			title = getString(
				R.string.scan_for,
				listOfNotNull(
					searchTerm?.let { "\"$it\"" },
					restrictFormat?.prettifyFormatName(),
				).joinToString(" ")
			)
		} else {
			setTitle(R.string.scan_code)
		}
	}

	private fun setReturnTarget(intent: Intent?) {
		returnResult = false
		returnUrlTemplate = null
		finishAfterShowingResult = false
		val wasContinuous = continuousScan
		continuousScan = false
		callbackUrl = null
		when {
			intent?.action == "com.google.zxing.client.android.SCAN" -> {
				returnResult = true
			}

			intent?.dataString?.let(::isScanDeeplink) == true -> {
				if (intent.dataString?.let(::isContinuousScanDeeplink) == true) {
					continuousScan = true
					bulkMode = true
					callbackUrl = intent.data?.getQueryParameter("callback")
					returnUrlTemplate = intent.data?.getQueryParameter("ret")
					invalidateOptionsMenu()
				} else {
					finishAfterShowingResult = true
					returnUrlTemplate = intent.data?.getQueryParameter("ret")
				}
			}
		}
		if (wasContinuous && !continuousScan) {
			bulkMode = prefs.bulkMode
		}
		// In continuous mode, scans aren't sent to the return URL.
		showReturnTarget(
			returnUrlTemplate?.takeUnless { continuousScan }
				?.let(::returnTargetLabel)
		)
	}

	private fun showReturnTarget(label: String?) {
		supportActionBar?.subtitle = label
		findViewById<Toolbar>(R.id.toolbar).wrapTitle()
		if (label == null) {
			return
		}
		val view = findViewById<Toolbar>(R.id.toolbar).textView(label) ?: return
		// The end of a host name tells who owns it.
		view.ellipsize = TextUtils.TruncateAt.START
		val size = view.textSize.toInt()
		val icon = ContextCompat.getDrawable(this, R.drawable.ic_action_forward)
		icon?.setBounds(0, 0, size, size)
		view.compoundDrawablePadding = size / 4
		view.setCompoundDrawablesRelative(icon, null, null, null)
	}

	private fun finishContinuousScan() {
		if (callbackSession.state.value == ContinuousScanSession.State.SENDING) {
			return
		}
		returnUrlTemplate?.let {
			startIntentOrToast(Intent(Intent.ACTION_VIEW, it.toUri()))
		}
		finish()
	}

	private fun updateCallbackState() {
		continuousBack.isEnabled = continuousScan
		invalidateOptionsMenu()
		if (callbackDialog?.isShowing == true || callbackUrl == null || isFinishing) {
			return
		}
		when (callbackSession.state.value) {
			ContinuousScanSession.State.APPROVAL -> {
				val valid = isHttpCallback(callbackUrl!!)
				callbackDialog = MaterialAlertDialogBuilder(this)
					.setTitle(
						if (valid) {
							R.string.send_scan_active
						} else {
							R.string.background_request_failed
						}
					)
					.setMessage(callbackUrl)
					.setCancelable(false)
					.setPositiveButton(android.R.string.ok) { _, _ ->
						if (valid) {
							withLocalNetworkPermission { callbackSession.approve() }
						} else {
							finishContinuousScan()
						}
					}
					.setNegativeButton(android.R.string.cancel) { _, _ -> finishContinuousScan() }
					.show()
			}

			ContinuousScanSession.State.FAILED -> {
				errorFeedback()
				callbackDialog = MaterialAlertDialogBuilder(this)
					.setTitle(R.string.background_request_failed)
					.setMessage(
						listOfNotNull(
							callbackSession.lastText,
							callbackSession.error
						).joinToString("\n\n")
					)
					.setCancelable(false)
					.setPositiveButton(R.string.send_again) { _, _ -> callbackSession.retry() }
					.setNegativeButton(android.R.string.cancel) { _, _ -> finishContinuousScan() }
					.show()
			}

			ContinuousScanSession.State.READY -> {
				if (prefs.ignoreDuplicates().skipsRepeatedScans) {
					ignoreNext = callbackSession.lastScan
				}
				callbackDelay = true
				detectorView.postDelayed({
					callbackDelay = false
					decoding = true
				}, prefs.bulkModeDelay.toLong())
			}

			else -> {}
		}
	}

	override fun onPause() {
		super.onPause()
		resetActiveSequence()
		completedSequence = null
		unbindCameraUseCases()
		if (shouldStoreSettings) {
			storeSettings()
		}
		shouldStoreSettings = true
	}

	private fun unbindCameraUseCases() {
		decoding = false
		imageAnalysis?.clearAnalyzer()
		imageAnalysis = null
		preview?.surfaceProvider = null
		preview = null
		cameraProvider?.unbindAll()
		camera = null
	}

	private fun storeSettings() {
		storeZoom()
		detectorView.storeCropHandlePos()
	}

	override fun onRestoreInstanceState(savedState: Bundle) {
		super.onRestoreInstanceState(savedState)
		zoomView.ratio = savedState.getFloat(ZOOM_RATIO, zoomView.ratio)
		selectedCamera = savedState.getString(SELECTED_CAMERA, selectedCamera)
		bulkMode = savedState.getBoolean(BULK_MODE)
		restrictFormat = savedState.getString(RESTRICT_FORMAT)
		searchTerm = savedState.getString(SEARCH_TERM)?.toSearchTerm()
	}

	override fun onSaveInstanceState(outState: Bundle) {
		outState.putBundle(CALLBACK_STATE, callbackSession.saveState())
		outState.putFloat(ZOOM_RATIO, zoomView.ratio)
		outState.putString(SELECTED_CAMERA, selectedCamera)
		outState.putBoolean(BULK_MODE, bulkMode)
		outState.putString(RESTRICT_FORMAT, restrictFormat)
		outState.putString(SEARCH_TERM, searchTerm?.toString())
		super.onSaveInstanceState(outState)
	}

	override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
		// Always give crop handle precedence over other controls
		// because it can easily overlap and would then be inaccessible.
		if (detectorView.onTouchEvent(ev)) {
			return true
		}
		return super.dispatchTouchEvent(ev)
	}

	private fun initScanActions() {
		mapOf(
			R.id.action_history to R.id.history,
			R.id.action_create to R.id.create,
			R.id.action_image to R.id.pick_file
		).forEach { (buttonId, itemId) ->
			findViewById<View>(buttonId).setOnClickListener {
				onOptionsItemSelected(createActions().findItem(itemId))
			}
		}
		findViewById<View>(R.id.action_more).setOnClickListener {
			showActionSheet(
				createActions().children
					.filter { it.itemId !in toolbarActions }
					.toList(),
				ActionSheetOptions(
					headlines = mapOf(
						R.id.group_scan to R.string.settings_camera,
						R.id.group_app to R.string.settings_general
					),
					summaries = mapOf(
						R.id.restrict_format to (
								restrictFormat?.prettifyFormatName()
									?: getString(R.string.all_formats)
								),
						R.id.find_code to (
								searchTerm?.toString()
									?: getString(R.string.find_code_hint)
								),
						R.id.profile to prefs.profileLabel(this, prefs.profile)
					)
				)
			) { onOptionsItemSelected(it) }
		}
	}

	private fun createActions(): Menu {
		val menu = PopupMenu(this, cameraView).menu
		menuInflater.inflate(R.menu.activity_camera, menu)
		menu.findItem(R.id.bulk_mode).isChecked = bulkMode
		menu.findItem(R.id.bulk_mode).isEnabled = !continuousScan
		return menu
	}

	override fun onCreateOptionsMenu(menu: Menu): Boolean {
		if (continuousScan) {
			menu.add(Menu.NONE, DONE, Menu.NONE, R.string.finish_scanning)
				.apply {
					isEnabled = callbackSession.state.value != ContinuousScanSession.State.SENDING
					setIcon(R.drawable.ic_action_done)
					setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
				}
		}
		return true
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		return when (item.itemId) {
			DONE -> {
				finishContinuousScan()
				true
			}

			R.id.create -> {
				createBarcode()
				true
			}

			R.id.history -> {
				startActivity(Intent(this, HistoryActivity::class.java))
				true
			}

			R.id.pick_file -> {
				startActivityForResult(
					Intent.createChooser(
						Intent(Intent.ACTION_GET_CONTENT).apply {
							type = "image/*"
						},
						getString(R.string.pick_image_file)
					),
					PICK_FILE_RESULT_CODE
				)
				true
			}

			R.id.switch_camera -> {
				switchCamera()
				true
			}

			R.id.bulk_mode -> {
				bulkMode = bulkMode xor true
				ignoreNext = null
				true
			}

			R.id.restrict_format -> {
				showRestrictionDialog()
				true
			}

			R.id.find_code -> {
				askForSearchTerm()
				true
			}

			R.id.preferences -> {
				startActivity(Intent(this, PreferencesActivity::class.java))
				true
			}

			R.id.info -> {
				openReadme()
				true
			}

			R.id.profile -> {
				pickProfile()
				true
			}

			else -> {
				super.onOptionsItemSelected(item)
			}
		}
	}

	private fun createBarcode() {
		startActivity(EncodeActivity.newIntent<String>(this))
	}

	private fun switchCamera() {
		val cameras = availableDefaultCameras(this)
		selectedCamera = cameras[
			(cameras.indexOf(selectedCamera) + 1).mod(cameras.size)
		]
		bindCameraUseCases()
	}

	private fun showRestrictionDialog() {
		val names = resources.getStringArray(
			R.array.barcode_formats_names
		).toMutableList()
		val formats = resources.getStringArray(
			R.array.barcode_formats_values
		).toMutableList()
		if (restrictFormat != null) {
			names.add(0, getString(R.string.remove_restriction))
			formats.add(0, null)
		}
		MaterialAlertDialogBuilder(this).apply {
			setTitle(R.string.restrict_format)
			setItems(names.toTypedArray()) { _, which ->
				restrictFormat = formats[which]
				updateHintsAndTitle()
			}
			show()
		}
	}

	private fun askForSearchTerm() {
		showFormSheet(
			R.string.find_code,
			R.layout.dialog_search_term,
			FormAction.FIND
		) { view ->
			val editText = view.findViewById<EditText>(R.id.term)
			val formatView = view.findViewById<Spinner>(R.id.format)
			val values = setupFormatSpinner(formatView)
			searchTerm?.let {
				editText.setText(it.toString())
			}
			formatView.setSelection(
				values.indexOf(restrictFormat ?: "").coerceAtLeast(0)
			)
			fun find(): Boolean {
				restrictFormat = values[formatView.selectedItemPosition].ifEmpty {
					null
				}
				searchTerm = editText.text.toString().trim().ifEmpty {
					null
				}?.toSearchTerm()
				ignoreNext = null
				ignoreMismatch = null
				updateHintsAndTitle()
				return true
			}
			::find
		}
	}


	private fun openReadme() {
		val intent = Intent(
			Intent.ACTION_VIEW,
			getString(R.string.project_url).toUri()
		)
		startIntentOrToast(intent)
	}

	private fun canChangeProfile(): Boolean {
		if (isLocked()) {
			toast(R.string.profile_unlock)
			return false
		}
		return true
	}

	private fun pickProfile() {
		if (!canChangeProfile()) {
			return
		}
		val profiles = arrayOf<String?>(null) + prefs.profiles
		val labels = profiles.map {
			prefs.profileLabel(this, it)
		}.toTypedArray()
		MaterialAlertDialogBuilder(this)
			.setTitle(R.string.profile)
			.setItems(labels) { _, which ->
				val newProfile = profiles[which]
				if (currentProfile != newProfile) {
					switchProfile(newProfile)
				}
			}
			.show()
	}

	private fun switchProfile(name: String?) {
		if (!canChangeProfile()) {
			return
		}
		storeSettings()
		prefs.load(this, name)
		loadPreferences()
		refreshIfProfileChanged()
	}

	private fun handleSendText(intent: Intent?) {
		if (intent?.action != Intent.ACTION_SEND ||
			intent.type?.startsWith("text/") != true
		) {
			return
		}
		val text = intent.getStringExtra(Intent.EXTRA_TEXT)
		if (!text.isNullOrEmpty()) {
			composeSharedText(text)
			return
		}

		val uri = IntentCompat.getParcelableExtra(
			intent, Intent.EXTRA_STREAM, Uri::class.java
		) ?: return
		sharedTextImport = lifecycleScope.launch {
			val imported = withContext(Dispatchers.IO) { readSharedText(uri) }
			lifecycle.withResumed {
				if (isFinishing) {
					return@withResumed
				}
				if (imported.isNullOrEmpty()) {
					toast(R.string.error_no_content)
					finish()
				} else {
					composeSharedText(imported)
				}
			}
		}
	}

	private fun readSharedText(uri: Uri): String? = try {
		contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
			val buffer = CharArray(MAX_SHARED_TEXT_LENGTH + 1)
			var length = 0
			while (length < buffer.size) {
				val count = reader.read(buffer, length, buffer.size - length)
				if (count < 0) {
					break
				}
				length += count
			}
			if (length <= MAX_SHARED_TEXT_LENGTH) String(buffer, 0, length) else null
		}
	} catch (_: IOException) {
		null
	} catch (_: SecurityException) {
		null
	} catch (_: IllegalArgumentException) {
		null
	}

	private fun composeSharedText(text: String) {
		startActivity(EncodeActivity.newIntent(this, text).apply {
			addFlags(
				Intent.FLAG_ACTIVITY_NO_HISTORY or
						Intent.FLAG_ACTIVITY_CLEAR_TASK or
						Intent.FLAG_ACTIVITY_NEW_TASK
			)
		})
		finish()
	}

	private fun initPreviewView() {
		cameraView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
			updateCameraViewSnapshot()
		}
		@Suppress("ClickableViewAccessibility")
		val touchSlop = ViewConfiguration.get(this).scaledTouchSlop
		cameraView.setOnTouchListener(object : View.OnTouchListener {
			var downY = -1f
			var offset = -1f
			var ratio = ZoomView.MIN_RATIO
			var hasSwiped = false

			override fun onTouch(v: View?, event: MotionEvent?): Boolean {
				event ?: return false
				val pos = event.y
				when (event.actionMasked) {
					MotionEvent.ACTION_DOWN -> {
						downY = pos
						offset = pos
						ratio = min(zoomView.ratio, zoomView.maxRatio)
						hasSwiped = false
						return true
					}

					MotionEvent.ACTION_MOVE -> {
						if (prefs.zoomBySwiping) {
							v ?: return false
							val dist = offset - pos
							val minRatio = ZoomView.MIN_RATIO
							val maxRatio = zoomView.maxRatio
							// Doesn't touch the ratio without a camera.
							if (maxRatio > minRatio) {
								val change = (maxRatio - minRatio) /
										v.height.toFloat() * 2f * dist
								zoomView.ratio = (ratio + change)
									.coerceIn(minRatio, maxRatio)
								applyZoom()
							}
							if (abs(pos - downY) > touchSlop) {
								hasSwiped = true
							}
							return true
						}
					}

					MotionEvent.ACTION_UP -> {
						if (!hasSwiped) {
							camera?.cameraControl?.apply {
								cancelFocusAndMetering()
								startFocusAndMetering(
									FocusMeteringAction.Builder(
										cameraView.meteringPointFactory.createPoint(
											event.x,
											event.y
										)
									).build()
								)
							}
						}
						v?.performClick()
						return true
					}
				}
				return false
			}
		})
	}

	private fun initZoom() {
		restoreZoom()
		zoomView.onZoom = {
			applyZoom()
			storeZoom()
		}
	}

	private fun restoreZoom() {
		zoomView.ratio = prefs.preferences.getFloat(
			ZOOM_RATIO,
			zoomView.ratio
		)
	}

	private fun storeZoom() {
		val preferences = prefs.preferences
		// Not converted before there was a camera.
		if (!preferences.contains(ZOOM_PERCENT)) {
			preferences.edit {
				putFloat(ZOOM_RATIO, zoomView.ratio)
			}
		}
	}

	private fun applyZoom() {
		val ratio = min(zoomView.ratio, zoomView.maxRatio)
		camera?.cameraControl?.setZoomRatio(ratio)
	}

	private fun initFlash() {
		flashButton.setOnClickListener { toggleTorchMode() }
		if (!packageManager.hasSystemFeature(
				PackageManager.FEATURE_CAMERA_FLASH
			)
		) {
			flashButton.visibility = View.GONE
		}
	}

	private fun initDetectorView() {
		detectorView.onRoiChange = {
			decoding = false
		}
		detectorView.onRoiChanged = {
			decoding = true
			updateCameraViewSnapshot()
		}
		detectorView.setTopBarPaddingFromWindowInsets()
		findViewById<View>(R.id.top_controls).setTopBarPaddingFromWindowInsets()
		detectorView.cropHandleName = "camera_crop_handle"
	}

	private fun bindCameraUseCases() {
		val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
		cameraProviderFuture.addListener({
			// When the activity was paused in the meantime, nothing would
			// unbind the camera and CameraX would leak the preview view.
			// The camera is bound again in `onResume()`.
			if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
				return@addListener
			}
			val provider = try {
				cameraProviderFuture.get()
			} catch (_: Exception) {
				toast(R.string.camera_error)
				return@addListener
			}
			cameraProvider = provider
			val resolutionSelector = ResolutionSelector.Builder()
				.setResolutionStrategy(
					ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY
				)
				.setAspectRatioStrategy(
					AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
				)
				.setAllowedResolutionMode(
					ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE
				)
				.build()
			val preview = Preview.Builder()
				.setResolutionSelector(resolutionSelector)
				.build()
			val imageAnalysis = ImageAnalysis.Builder()
				.setResolutionSelector(resolutionSelector)
				.setBackpressureStrategy(
					ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
				)
				.build()

			imageAnalysis.setAnalyzer(analyzerExecutor) { image ->
				analyzeImage(image, imageAnalysis)
			}

			var cameraSelector = cameraSelector(selectedCamera)
			if (!provider.hasCamera(cameraSelector)) {
				selectedCamera = prefs.defaultCamera
				cameraSelector = cameraSelector(selectedCamera)
			}
			if (!provider.hasCamera(cameraSelector)) {
				selectedCamera = availableDefaultCameras(this)
					.firstOrNull { provider.hasCamera(cameraSelector(it)) }
					?: selectedCamera
				cameraSelector = cameraSelector(selectedCamera)
			}

			try {
				provider.unbindAll()
				camera = provider.bindToLifecycle(
					this,
					cameraSelector,
					preview,
					imageAnalysis
				)
				preview.surfaceProvider = cameraView.surfaceProvider
				this.preview = preview
				this.imageAnalysis = imageAnalysis
				ignoreNext = if (callbackUrl != null &&
					prefs.ignoreDuplicates().skipsRepeatedScans
				) {
					callbackSession.lastScan
				} else {
					null
				}
				decoding = true
				useLocalAverage = false
				updateZoomState()
				applyZoom()
				updateFlash()
				updateCameraViewSnapshot()
			} catch (_: Exception) {
				camera = null
				toast(R.string.camera_error)
			}
		}, ContextCompat.getMainExecutor(this))
	}

	private fun analyzeImage(image: ImageProxy, analysis: ImageAnalysis) {
		try {
			if (!decoding || callbackSession.blocked || callbackDelay || framePending.get()) {
				return
			}
			val frameMetrics = FrameMetrics(
				image.width,
				image.height,
				image.imageInfo.rotationDegrees
			)
			val frameMapping = getFrameMapping(frameMetrics) ?: return
			useLocalAverage = useLocalAverage xor true
			val yPlane = image.planes[0]
			val options = readerOptions.apply {
				binarizer = if (useLocalAverage) {
					Binarizer.LOCAL_AVERAGE
				} else {
					Binarizer.GLOBAL_HISTOGRAM
				}
				formats = formatsToRead
				tryHarder = prefs.tryHarder
				tryRotate = prefs.autoRotate
				// Stopping at the first code is faster, so only ask
				// for more if the first one may be rejected.
				maxNumberOfSymbols = if (mayRejectResults()) {
					MAX_SYMBOLS_PER_FRAME
				} else {
					1
				}
			}
			val results = readOrNull {
				ZxingCpp.readYBuffer(
					yPlane.buffer,
					yPlane.rowStride,
					frameMapping.frameRoi,
					frameMetrics.orientation,
					options
				)
			}.orEmpty()
			if (results.isNotEmpty()) {
				val term = searchTerm
				val scanImage = if (shouldSendScanImage() && activeSequence == null &&
					results.any { result ->
						!result.isSequencePart() &&
								(term == null || result.resultText.matchesSearchTerm(term)) &&
								passesScanFilters(result, frameMapping)
					}
				) {
					image.encodeScanImage(scanImageMaxSize())
				} else {
					null
				}
				framePending.set(true)
				ContextCompat.getMainExecutor(this).execute {
					try {
						if (analysis === imageAnalysis && decoding && !isFinishing &&
							!isDestroyed && !callbackSession.blocked && !callbackDelay
						) {
							handleFrameResults(results.asIterable(), frameMapping, scanImage)
						}
					} finally {
						framePending.set(false)
					}
				}
			}
		} finally {
			image.close()
		}
	}

	// Read from the analyzer thread without synchronization, which at
	// worst reads one frame with a different number of symbols.
	private fun mayRejectResults() = ignoreNext != null ||
			searchTerm != null ||
			prefs.showCrosshairs ||
			activeSequence != null ||
			completedSequence != null

	private fun handleFrameResults(
		results: Iterable<Result>,
		frameMapping: CameraFrameMapping,
		scanImage: kotlin.Result<ByteArray>?
	) {
		val term = searchTerm
		var mismatch: Result? = null
		for (result in results) {
			// Parts of a sequence only hold a piece of the text, so the
			// search term is checked once the sequence is complete.
			if (term != null && !result.isSequencePart() &&
				!result.resultText.matchesSearchTerm(term)
			) {
				mismatch = mismatch ?: result
			} else if (handleDecodeResult(result, frameMapping, scanImage)) {
				return
			}
		}
		mismatch?.let { result ->
			if (ignoreMismatch?.matches(
					result.scanText,
					result.format.name,
					result.rawBytes
				) != true
			) {
				ignoreMismatch = result.scanContent()
				errorFeedback()
				toast(R.string.does_not_match_search_term)
			}
		}
	}

	private fun passesScanFilters(result: Result, frameMapping: CameraFrameMapping) =
		ignoreNext?.matches(result.scanText, result.format.name, result.rawBytes) != true &&
				(!prefs.showCrosshairs || resultTouchesHorizontalCrosshair(result, frameMapping))

	private fun handleDecodeResult(
		result: Result,
		frameMapping: CameraFrameMapping,
		scanImage: kotlin.Result<ByteArray>?
	): Boolean {
		if (!passesScanFilters(result, frameMapping)) {
			return false
		}
		if (activeSequence != null || result.isSequencePart()) {
			return addSequencePart(result.toScan(), result, frameMapping)
		}
		completedSequence = null
		decoding = false
		detectorView.update(
			frameMapping.matrix.mapPosition(result.position, detectorView.coordinates)
		)
		scanFeedback()
		// The filters can change between analysis and delivery, so there
		// may be no image for this scan. Forward it without one then.
		deliverScan(result.toScan(), result.resultText, result.orientation, scanImage = scanImage)
		return true
	}

	private fun addSequencePart(
		scan: Scan,
		result: Result,
		frameMapping: CameraFrameMapping
	): Boolean {
		if (completedSequence?.containsPart(scan) == true) {
			return false
		}
		val current = activeSequence
		val sequence = if (current == null) {
			ScanSequence.startWith(scan)?.also { activeSequence = it } ?: return false
		} else {
			if (!current.add(scan)) {
				return false
			}
			current
		}
		completedSequence = null
		detectorView.update(
			frameMapping.matrix.mapPosition(
				result.position,
				detectorView.coordinates
			)
		)
		scanFeedback()
		if (sequence.isComplete) {
			completedSequence = sequence
			resetActiveSequence()
			val merged = sequence.merge()
			val term = searchTerm
			if (term != null && !merged.text.matchesSearchTerm(term)) {
				errorFeedback()
				toast(R.string.does_not_match_search_term)
				return true
			}
			decoding = false
			deliverScan(
				merged,
				orientation = result.orientation,
				replayScans = sequence.orderedParts()
			)
		} else {
			updateSequenceUi()
		}
		return true
	}

	private fun cancelActiveSequence() {
		val scan = activeSequence?.lastPart ?: return
		resetActiveSequence()
		decoding = false
		deliverScan(scan, orientation = 0)
	}

	private fun resetActiveSequence() {
		if (activeSequence == null) {
			return
		}
		activeSequence = null
		updateSequenceUi()
	}

	private fun updateSequenceUi() {
		cancelSequenceFab.visibility = if (activeSequence != null) {
			View.VISIBLE
		} else {
			View.GONE
		}
		updateTitle()
	}

	private fun resultTouchesHorizontalCrosshair(
		result: Result,
		frameMapping: CameraFrameMapping
	): Boolean {
		val crosshairY = frameMapping.matrix.mapViewYToFrame(
			frameMapping.horizontalCrosshairY
		)
		val pos = result.position
		val minY = minOf(pos.topLeft.y, pos.topRight.y, pos.bottomLeft.y, pos.bottomRight.y)
		val maxY = maxOf(pos.topLeft.y, pos.topRight.y, pos.bottomLeft.y, pos.bottomRight.y)
		val centerY = (minY + maxY) / 2f
		val halfHeight = (maxY - minY) / 2f
		val halfWidth = abs(pos.topRight.x - pos.topLeft.x) / 2f
		return abs(centerY - crosshairY) <= maxOf(halfHeight, halfWidth / 3f)
	}

	private fun updateZoomState() {
		val maxRatio = camera?.cameraInfo?.zoomState?.value?.maxZoomRatio
		if (maxRatio != null && prefs.preferences.convertZoom(maxRatio)) {
			restoreZoom()
		}
		zoomView.maxRatio = maxRatio ?: ZoomView.MIN_RATIO
	}

	private fun updateCameraViewSnapshot() {
		val viewRoi = if (
			detectorView.roi.width() < 1 ||
			detectorView.roi.height() < 1
		) {
			Rect(0, 0, cameraView.width, cameraView.height)
		} else {
			detectorView.roi
		}
		cameraViewSnapshot = CameraViewSnapshot(
			cameraView.width,
			cameraView.height,
			viewRoi.left,
			viewRoi.top,
			viewRoi.right,
			viewRoi.bottom,
			detectorView.getHorizontalCrosshairY()
		)
	}

	private fun getFrameMapping(
		frameMetrics: FrameMetrics
	): CameraFrameMapping? {
		val snapshot = cameraViewSnapshot
		if (!snapshot.isValid() || !frameMetrics.isValid()) {
			return null
		}
		val previewRect = Rect().apply {
			setCovered(
				snapshot.viewWidth,
				snapshot.viewHeight,
				frameMetrics
			)
		}
		val viewRoi = snapshot.toViewRoi()
		val frameRoi = Rect().apply {
			setFrameRoi(frameMetrics, previewRect, viewRoi)
		}
		if (frameRoi.width() < 1 || frameRoi.height() < 1) {
			return null
		}
		val matrix = Matrix().apply {
			setFrameToView(frameMetrics, previewRect, viewRoi)
		}
		return CameraFrameMapping(
			frameRoi,
			matrix,
			snapshot.horizontalCrosshairY
		)
	}

	private fun updateFlash() {
		val info = camera?.cameraInfo
		// Keep its place, so the other actions stay where they are.
		flashButton.isEnabled = info?.hasFlashUnit() ?: false
		info?.torchState?.observe(this, torchObserver)
	}

	private fun toggleTorchMode() {
		val currentState = camera?.cameraInfo?.torchState?.value ?: return
		camera?.cameraControl?.enableTorch(
			currentState != TorchState.ON
		)
	}

	private fun deliverScan(
		scan: Scan,
		text: String = scan.text,
		orientation: Int,
		replayScans: List<Scan> = emptyList(),
		scanImage: kotlin.Result<ByteArray>? = null
	) {
		if (continuousScan && callbackUrl != null) {
			showResult(scan, text, true, scanImage = scanImage)
			if (prefs.showToastInBulkMode) {
				toast(bulkToastText(scan, text))
			}
			callbackSession.submit(scan)
			return
		}
		val returnUri = returnUrlTemplate?.takeUnless { continuousScan }?.let {
			try {
				completeUrl(it, scan, text)
			} catch (e: Exception) {
				e.message?.let { message ->
					toast(message)
				}
				null
			}
		}
		when {
			returnResult -> {
				setResult(RESULT_OK, getReturnIntent(scan, text, orientation))
				finish()
			}

			returnUri != null -> {
				startIntentOrToast(
					Intent(Intent.ACTION_VIEW, returnUri)
				)
			}

			else -> {
				if (importProfile(text)) {
					return
				}
				showResult(scan, text, bulkMode, replayScans, scanImage)
				// If this app was invoked via a deep link but without
				// a return URI, we probably don't want to return to
				// the camera screen after scanning, but to the caller.
				if (finishAfterShowingResult) {
					finish()
				}
			}
		}
		if (bulkMode) {
			when (prefs.ignoreDuplicates()) {
				Preferences.Companion.IgnoreDuplicates.Consecutive,
				Preferences.Companion.IgnoreDuplicates.Any -> {
					ignoreNext = scan.scanContent()
				}

				else -> {
				}
			}
			if (prefs.showToastInBulkMode) {
				toast(bulkToastText(scan, text))
			}
			detectorView.postDelayed({
				decoding = true
			}, prefs.bulkModeDelay.toLong())
		}
	}

	// Show how often a code was counted so far.
	private fun bulkToastText(scan: Scan, text: String): String {
		if (scan.id < 1 ||
			prefs.ignoreDuplicates() != Preferences.Companion.IgnoreDuplicates.Count
		) {
			return text
		}
		val quantity = db.getQuantity(scan.id)
		return if (quantity > 1) {
			getString(R.string.bulk_toast_quantity, text, quantity)
		} else {
			text
		}
	}

	internal fun importProfile(text: String): Boolean {
		val profile = prefs.parseProfileImport(text) ?: return false
		if (isLocked()) {
			MaterialAlertDialogBuilder(this)
				.setMessage(R.string.profile_unlock)
				.setPositiveButton(android.R.string.ok, null)
				.setOnDismissListener { decoding = true }
				.show()
			return true
		}
		val preview = buildList {
			add(getString(R.string.profile_import_set_default))
			profile.searchSettings.links.forEach {
				add(getString(R.string.profile_import_open_with, it.url))
			}
			if (profile.opensImmediately || profile.usesKdeConnect || profile.actions.isNotEmpty()) {
				add(getString(R.string.profile_import_disabled_options))
			}
		}.joinToString("\n\n")

		fun save(allowUrl: Boolean, allowBluetooth: Boolean) {
			decoding = true
			if (prefs.importProfile(this, profile, allowUrl, allowBluetooth)) {
				switchProfile(profile.name)
			} else {
				toast(R.string.profile_invalid_name)
			}
		}

		fun confirmBluetooth(allowUrl: Boolean) {
			val host = profile.bluetoothHost
			if (host == null) {
				save(allowUrl, false)
			} else {
				confirmImportedForwarding(
					getString(R.string.send_scan_bluetooth),
					getString(R.string.profile_import_bluetooth, host)
				) { allowBluetooth -> save(allowUrl, allowBluetooth) }
			}
		}

		var accepted = false
		MaterialAlertDialogBuilder(this)
			.setTitle(getString(R.string.current_profile, profile.name))
			.setMessage(preview)
			.setPositiveButton(android.R.string.ok) { _, _ -> accepted = true }
			.setNegativeButton(android.R.string.cancel, null)
			.setOnDismissListener {
				if (!accepted || !canChangeProfile()) {
					decoding = true
				} else {
					val url = profile.forwardingUrl
					if (url == null) {
						confirmBluetooth(false)
					} else {
						var message = getString(R.string.profile_import_forward_url, url)
						if (profile.sendsCameraImages) {
							message += "\n\n" + getString(R.string.profile_import_forward_images)
						}
						confirmImportedForwarding(
							getString(R.string.send_scan_active),
							message
						) { allowUrl -> confirmBluetooth(allowUrl) }
					}
				}
			}
			.show()
		return true
	}

	private fun confirmImportedForwarding(
		title: String,
		message: String,
		onDecision: (Boolean) -> Unit
	) {
		var decision: Boolean? = null
		MaterialAlertDialogBuilder(this)
			.setTitle(title)
			.setMessage(message)
			.setPositiveButton(R.string.profile_import_allow_forwarding) { _, _ ->
				decision = true
			}
			.setNegativeButton(R.string.profile_import_skip_forwarding) { _, _ ->
				decision = false
			}
			.setOnDismissListener {
				val answer = decision
				if (answer != null && canChangeProfile()) {
					onDecision(answer)
				} else {
					decoding = true
				}
			}
			.show()
	}

	companion object {
		private const val DONE = -1

		// These have their own buttons.
		private val toolbarActions = setOf(
			R.id.history,
			R.id.create,
			R.id.pick_file
		)

		private const val MAX_SHARED_TEXT_LENGTH = 64 * 1024
		private const val CALLBACK_STATE = "callback_state"
		private const val PICK_FILE_RESULT_CODE = 1
		private const val MAX_SYMBOLS_PER_FRAME = 32
		private const val SELECTED_CAMERA = "selected_camera"
		private const val BULK_MODE = "bulk_mode"
		private const val RESTRICT_FORMAT = "restrict_format"
		private const val SEARCH_TERM = "search_term"
	}
}

internal const val WELCOME_SHOWN = "welcome_shown"
internal const val ZOOM_RATIO = "zoom_ratio"

// What was stored by the zoom bar.
internal const val ZOOM_PERCENT = "zoom"

// The percentage depends on the camera, so it can't be converted without.
internal fun SharedPreferences.convertZoom(maxRatio: Float): Boolean {
	if (!contains(ZOOM_PERCENT)) {
		return false
	}
	val percent = getInt(ZOOM_PERCENT, 0)
	edit {
		putFloat(ZOOM_RATIO, 1f + percent / 100f * (maxRatio - 1f))
		remove(ZOOM_PERCENT)
	}
	return true
}

// Unknown names are skipped.
fun Set<String>.toFormatSet(): Set<BarcodeFormat> = mapNotNull {
	it.toBarcodeFormatOrNull()
}.toSet()

fun FragmentActivity.showResult(
	result: Result,
	bulkMode: Boolean = false,
	showSheet: Boolean = true,
) = showResult(
	result.toScan(),
	result.resultText,
	bulkMode,
	showSheet = showSheet
)

internal fun FragmentActivity.showResult(
	scan: Scan,
	text: String,
	bulkMode: Boolean = false,
	replayScans: List<Scan> = emptyList(),
	scanImage: kotlin.Result<ByteArray>? = null,
	showSheet: Boolean = true,
) {
	if (prefs.copyImmediately) {
		copyToClipboard(text)
	}
	if (prefs.useHistory &&
		!prefs.shouldIgnoreHistoryContent(scan.text, scan.format.name)
	) {
		scan.id = db.insertScan(scan)
	}
	var openedInBrowser = false
	val image = scanImage.takeIf { shouldSendScanImage() }
	if (image?.isFailure == true) {
		errorFeedback()
		toast(R.string.send_scan_image_failed)
	} else if (prefs.sendScanActive && prefs.sendScanUrl.isNotEmpty()) {
		openedInBrowser = sendAsync(
			scan,
			image = image?.getOrNull()
		) { code, body ->
			if (code == null || code < 200 || code > 299) {
				errorFeedback()
			}
			if (!body.isNullOrEmpty()) {
				toast(body)
			} else if (code == null || code > 299) {
				toast(R.string.background_request_failed)
			}
		}
	}
	if (prefs.sendScanBluetooth &&
		prefs.sendScanBluetoothHost.isNotEmpty() &&
		hasBluetoothPermission()
	) {
		scan.sendBluetoothAsync(
			prefs.sendScanBluetoothHost
		) { connected, sent ->
			toast(
				when {
					!connected -> {
						errorFeedback()
						R.string.bluetooth_connect_fail
					}

					!sent -> {
						errorFeedback()
						R.string.bluetooth_send_fail
					}

					else -> {
						R.string.bluetooth_send_success
					}
				}
			)
		}
	}
	if (prefs.sendScanKdeConnect &&
		!bulkMode &&
		sendToKdeConnect(scan)
	) {
		return
	}
	// Don't cover the browser with another activity.
	if (openedInBrowser) {
		return
	}
	if (runAutomatedActions(scan)) {
		return
	}
	if (!bulkMode) {
		val intent = DecodeActivity.newIntent(
			this,
			scan,
			showWhenLocked = true,
			replayScans = replayScans
		)
		// Skip the sheet if the content should open immediately.
		if (showSheet && prefs.showResultSheet && !prefs.openImmediately) {
			intent.setClass(this, ResultSheetActivity::class.java)
		}
		startActivity(intent)
	}
}

private fun Result.scanContent() = ScanContent(scanText, format.name, rawBytes)

private fun Scan.scanContent() = ScanContent(text, format.name, raw)

// The term is searched for as it is if it isn't a valid regular
// expression, like "*" or "(".
internal fun String.toSearchTerm() = toRegexOrNull() ?: Regex(this, RegexOption.LITERAL)

internal fun String.matchesSearchTerm(term: Regex) = contains(term)

private fun Result.isSequencePart() = isSequencePart(sequenceSize, sequenceIndex)

private fun getReturnIntent(
	scan: Scan,
	text: String,
	orientation: Int
) = Intent().apply {
	putExtra("SCAN_RESULT", text)
	putExtra("SCAN_RESULT_FORMAT", scan.format.toString())
	putExtra("SCAN_RESULT_ORIENTATION", orientation)
	putExtra("SCAN_RESULT_ERROR_CORRECTION_LEVEL", scan.errorCorrectionLevel)
	scan.raw?.takeIf { it.isNotEmpty() }?.let {
		putExtra("SCAN_RESULT_BYTES", it)
	}
}

private fun completeUrl(urlTemplate: String, scan: Scan, text: String) =
	urlTemplate.buildUrl(scan, text).toUri()
