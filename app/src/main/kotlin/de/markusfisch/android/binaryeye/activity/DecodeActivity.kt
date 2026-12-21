package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.floatingactionbutton.FloatingActionButton
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.wifi.ADD_WIFI_NETWORK_REQUEST
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.toFormatDescriptionResId
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.hasLocationPermission
import de.markusfisch.android.binaryeye.app.hasWritePermission
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ContentBarcode
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.ReplayScans
import de.markusfisch.android.binaryeye.content.UrlCheck
import de.markusfisch.android.binaryeye.content.UrlWarning
import de.markusfisch.android.binaryeye.content.addField
import de.markusfisch.android.binaryeye.content.checkUrl
import de.markusfisch.android.binaryeye.content.copyToClipboard
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.content.parseData
import de.markusfisch.android.binaryeye.content.shareAsFile
import de.markusfisch.android.binaryeye.content.shareText
import de.markusfisch.android.binaryeye.content.toBarcode
import de.markusfisch.android.binaryeye.content.toErrorCorrectionInt
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.database.contentBytes
import de.markusfisch.android.binaryeye.database.toBundle
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.io.askForFileName
import de.markusfisch.android.binaryeye.io.toSaveResult
import de.markusfisch.android.binaryeye.io.writeExternalFile
import de.markusfisch.android.binaryeye.net.createEncodeDeeplink
import de.markusfisch.android.binaryeye.os.showWhenLocked
import de.markusfisch.android.binaryeye.text.toTextOrNull
import de.markusfisch.android.binaryeye.view.hideSoftKeyboard
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.binaryeye.widget.formatHexDigits
import de.markusfisch.android.binaryeye.widget.toHexDigits
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToInt
import de.markusfisch.android.binaryeye.content.ParsedField as Field

class DecodeActivity : AbstractBaseActivity() {
	private lateinit var labelHeadlineView: TextView
	private lateinit var contentView: EditText
	private lateinit var contentHeadlineView: TextView
	private lateinit var characterCountView: TextView
	private lateinit var dataHeadlineView: TextView
	private lateinit var formatHeadlineView: TextView
	private lateinit var dataView: LinearLayout
	private lateinit var metaHeadlineView: TextView
	private lateinit var metaView: TableLayout
	private lateinit var hexHeadlineView: TextView
	private lateinit var hexView: HexEditorView
	private lateinit var hexScrollView: View
	private lateinit var formatDescriptionView: TextView
	private lateinit var recreationView: ImageView
	private lateinit var labelView: EditText
	private lateinit var fab: FloatingActionButton
	private lateinit var urlWarningView: TextView
	private lateinit var scan: Scan
	private lateinit var format: String
	private var replayScans: List<Scan> = emptyList()
	private var replayJob: Job? = null
	private var replayIndex = 0

	private val parentJob = Job()
	private val scope: CoroutineScope = CoroutineScope(
		Dispatchers.Main + parentJob
	)
	private val dp: Float
		get() = resources.displayMetrics.density
	private val content: String
		get() = contentView.text.toString()

	private var closeAutomatically = false
	private var action = ActionRegistry.DEFAULT_ACTION
	private var actionExecuted = false
	private var isBinary = false
	private var originalBytes: ByteArray = ByteArray(0)

	// The bytes as they are now, after editing the text or hex dump.
	private var currentBytes: ByteArray = ByteArray(0)

	// Set while one view updates the other.
	private var syncing = false
	private var lastParsedDataItems: List<Field> = emptyList()
	private var showingDimmed = false
	private var label: String? = null
	private var recreationSize = 0

	override fun onActivityResult(
		requestCode: Int,
		resultCode: Int,
		resultData: Intent?
	) {
		super.onActivityResult(requestCode, resultCode, resultData)
		when (requestCode) {
			ADD_WIFI_NETWORK_REQUEST -> {
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && resultCode == Activity.RESULT_OK) {
					val status = resultData?.getIntegerArrayListExtra(
						Settings.EXTRA_WIFI_NETWORK_RESULT_LIST
					)?.singleOrNull()
					when (status) {
						Settings.ADD_WIFI_RESULT_SUCCESS -> {
							toast(R.string.wifi_added)
							maybeFinish()
						}

						Settings.ADD_WIFI_RESULT_ALREADY_EXISTS -> Unit
						else -> toast(R.string.wifi_config_failed)
					}
				}
			}

			OPEN_DOCUMENT -> {
				if (resultCode == Activity.RESULT_OK) {
					val uri = resultData?.data ?: return
					openPickedFile(uri)
				}
			}
		}
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		if (intent.getBooleanExtra(SHOW_WHEN_LOCKED, false)) {
			showWhenLocked()
		}
		setScreenContentView(R.layout.activity_decode)
		setTitle(R.string.content)

		val justScanned = intent.hasExtra(DECODED) || intent.hasExtra(DECODED_SCAN)
		closeAutomatically = prefs.closeAutomatically && justScanned

		scan = intent?.extras?.getBundle(SCAN_BUNDLE)?.toScan()
			?: throw IllegalArgumentException("DecodeActivity needs a Scan")
		replayScans = ReplayScans.get(intent?.getStringExtra(SEQUENCE_SCANS))

		isBinary = scan.text.isEmpty()
		originalBytes = scan.raw ?: scan.text.toByteArray()
		currentBytes = originalBytes
		format = scan.format.name
		recreationSize = (200f * dp).roundToInt()

		labelHeadlineView = findViewById(R.id.label_headline)
		contentView = findViewById(R.id.content)
		// The edited bytes are restored below. Android would restore
		// the text only, which is a folded preview for binary content.
		contentView.isSaveEnabled = false
		contentHeadlineView = findViewById(R.id.content_headline)
		characterCountView = findViewById(R.id.character_count)
		dataHeadlineView = findViewById(R.id.data_headline)
		formatHeadlineView = findViewById(R.id.format_headline)
		dataView = findViewById(R.id.data)
		metaHeadlineView = findViewById(R.id.meta_headline)
		metaView = findViewById(R.id.meta)
		hexHeadlineView = findViewById(R.id.hex_headline)
		hexView = findViewById(R.id.hex)
		hexScrollView = findViewById(R.id.hex_scroll)
		formatDescriptionView = findViewById(R.id.format_description)
		recreationView = findViewById(R.id.recreation)
		labelView = findViewById(R.id.label)
		fab = findViewById(R.id.open)
		urlWarningView = findViewById(R.id.url_warning)

		updateContentHeadline()

		if (prefs.showMetaData) {
			val descResId = format.toFormatDescriptionResId()
			formatHeadlineView.text = getString(
				R.string.section_format_details,
				format.prettifyFormatName()
			)
			formatHeadlineView.visibility = View.VISIBLE
			if (descResId != 0) {
				formatDescriptionView.setText(descResId)
			} else {
				formatDescriptionView.visibility = View.GONE
			}
			metaView.fillMetaView(scan)
		} else {
			formatHeadlineView.visibility = View.GONE
			formatDescriptionView.visibility = View.GONE
			metaHeadlineView.visibility = View.GONE
			metaView.visibility = View.GONE
		}

		if (scan.id > 0) {
			labelHeadlineView.visibility = View.VISIBLE
			scan.label?.let {
				labelView.setText(it)
				label = it
			}
		} else {
			labelHeadlineView.visibility = View.GONE
			labelView.visibility = View.GONE
		}

		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		findViewById<View>(R.id.scroll_view).setPaddingFromWindowInsets()

		// Open the content only once, not again when the screen is
		// recreated, for example after rotating the device.
		initContentAndFab(justScanned && state == null)
		updateViewsAndFab(scan.text, originalBytes)
		state?.getByteArray(CURRENT_BYTES)?.let { bytes ->
			if (!bytes.contentEquals(originalBytes)) {
				// Don't classify the bytes again, because edited text
				// may contain control characters, like the GS separators
				// of GS1 codes, that toTextOrNull() doesn't accept.
				showContent(bytes, state.getString(CURRENT_TEXT))
			}
		}
		// The icon only changes with the action, so set the first one.
		if (!isBinary) {
			fab.setImageResource(action.iconResId)
		}
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
		outState.putByteArray(CURRENT_BYTES, currentBytes)
		if (!isBinary) {
			outState.putString(CURRENT_TEXT, content)
		}
	}

	override fun onResume() {
		super.onResume()
		// onPause() stops the replay of a sequence, so restart it.
		if (replayJob == null &&
			replayScans.size > 1 &&
			prefs.showRecreation &&
			isUnmodified()
		) {
			showReplay(recreationView)
		}
	}

	override fun onPause() {
		super.onPause()
		stopReplay()
		val id = scan.id
		if (id > 0) {
			val newLabel = labelView.text.toString().trim()
			if (newLabel != (label ?: "")) {
				db.renameScan(id, newLabel)
				label = newLabel
			}
		}
		if (actionExecuted) {
			maybeFinish()
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		parentJob.cancel()
		// Keep the parts while the screen is only recreated.
		if (isFinishing) {
			ReplayScans.remove(intent?.getStringExtra(SEQUENCE_SCANS))
		}
	}

	private fun initContentAndFab(mayOpenImmediately: Boolean) {
		hexView.onBytesChanged = { bytes -> onHexChanged(bytes) }
		fab.setOnClickListener {
			if (!hasCompleteBytes()) {
				return@setOnClickListener
			}
			if (isBinary) {
				askForFileNameAndSave(currentBytes)
			} else {
				executeAction(content)
			}
		}
		contentView.addTextChangedListener(object : TextWatcher {
			override fun afterTextChanged(s: Editable?) {
				if (syncing || isBinary) {
					return
				}
				val text = s?.toString() ?: ""
				currentBytes = text.toByteArray()
				updateViewsAndFab(text, currentBytes)
			}

			override fun beforeTextChanged(
				s: CharSequence?,
				start: Int,
				count: Int,
				after: Int
			) = Unit

			override fun onTextChanged(
				s: CharSequence?,
				start: Int,
				before: Int,
				count: Int
			) = Unit
		})
		syncing = true
		if (isBinary) {
			contentView.setText(String(originalBytes).foldNonAlNum())
			contentView.isEnabled = false
			fab.setImageResource(R.drawable.ic_action_save)
		} else {
			contentView.setText(scan.text)
		}
		syncing = false
		if (!isBinary) {
			if (mayOpenImmediately && prefs.openImmediately &&
				checkUrl(content)?.warnings?.any {
					it.blocksOpeningImmediately
				} != true
			) {
				closeAutomatically = true
				executeAction(content)
			}
		}
	}

	// Bytes from the hex editor may or may not be text.
	private fun onHexChanged(bytes: ByteArray) {
		// Restore the original classification for the original bytes.
		val text = if (bytes.contentEquals(originalBytes)) {
			scan.text.ifEmpty { null }
		} else {
			bytes.toTextOrNull()
		}
		showContent(bytes, text)
	}

	// Shows the bytes as text, or as binary content if text is null.
	private fun showContent(bytes: ByteArray, text: String?) {
		currentBytes = bytes
		setBinary(text == null)
		syncing = true
		contentView.setText(text ?: String(bytes).foldNonAlNum())
		syncing = false
		updateViewsAndFab(text ?: "", bytes)
	}

	private fun setBinary(binary: Boolean) {
		if (binary == isBinary) {
			return
		}
		isBinary = binary
		contentView.isEnabled = !binary
		updateContentHeadline()
		fab.setImageResource(
			if (binary) R.drawable.ic_action_save else action.iconResId
		)
	}

	private fun updateContentHeadline() {
		contentHeadlineView.setText(
			if (isBinary) {
				R.string.section_raw_barcode_content
			} else {
				R.string.section_raw_barcode_content_editable
			}
		)
	}

	private fun isUnmodified(
		text: String = content,
		bytes: ByteArray = currentBytes
	) = if (isBinary) {
		bytes.contentEquals(originalBytes)
	} else {
		text == scan.text
	}

	private fun updateViewsAndFab(text: String, bytes: ByteArray? = null) {
		val b = bytes ?: text.toByteArray()
		resolveActionAndUpdateFab(contentBytes(text, b))
		updateViews(text, b)
	}

	private fun resolveActionAndUpdateFab(bytes: ByteArray) {
		val tooltipText = if (isBinary) {
			getString(R.string.save_in_downloads)
		} else {
			val prevAction = action
			if (!prevAction.canExecuteOn(bytes, format)) {
				action = ActionRegistry.getAction(bytes, format)
			}
			if (prevAction !== action) {
				fab.setImageResource(action.iconResId)
			}
			getString(action.titleResId)
		}
		// Screen readers announce what the button does now, not the
		// description from the layout.
		fab.contentDescription = tooltipText
		// Run this for the initial action too.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
			fab.setOnLongClickListener { v ->
				v.context.toast(tooltipText)
				true
			}
		} else {
			fab.tooltipText = tooltipText
		}
	}

	private fun updateViews(text: String, bytes: ByteArray) {
		updateUrlWarning(text)
		dataView.fillDataView(text, bytes, text != scan.text)
		val unmodified = isUnmodified(text, bytes)
		characterCountView.text = resources.contentSize(
			text,
			bytes,
			isBinary,
			!unmodified
		)
		recreationView.showIf(prefs.showRecreation) { v ->
			val content = if (isBinary) {
				if (bytes.isEmpty()) {
					clearRecreation()
					return@showIf
				}
				bytes
			} else {
				if (text.isEmpty()) {
					clearRecreation()
					return@showIf
				}
				text
			}
			val barcode = if (unmodified) {
				scan.toBarcode()
			} else {
				ContentBarcode(
					content,
					scan.format,
					scan.errorCorrectionLevel.toErrorCorrectionInt(),
					addQuietZone = true
				)
			}
			if (unmodified && replayScans.size > 1) {
				showReplay(v)
				return@showIf
			}
			stopReplay()
			try {
				v.setImageBitmap(barcode.bitmap(recreationSize))
				v.setOnClickListener {
					v.context.hideSoftKeyboard(contentView)
					v.post {
						startActivity(
							BarcodeActivity.newIntent(this, barcode)
						)
					}
				}
			} catch (_: RuntimeException) {
				clearRecreation()
			}
		}
		if (!prefs.showRecreation) {
			stopReplay()
		}
		hexScrollView.showIf(prefs.showHexDump) {
			hexHeadlineView.visibility = View.VISIBLE
			hexView.setBytes(bytes)
		}
		if (!prefs.showHexDump) {
			hexHeadlineView.visibility = View.GONE
		}
	}

	private fun updateUrlWarning(text: String) {
		val check = if (isBinary) null else checkUrl(text)
		if (check == null || check.warnings.isEmpty()) {
			urlWarningView.visibility = View.GONE
			return
		}
		val title = getString(R.string.url_warning_title)
		urlWarningView.text = SpannableStringBuilder(title).apply {
			setSpan(
				StyleSpan(Typeface.BOLD),
				0,
				title.length,
				Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
			)
			for (warning in check.warnings) {
				append("\n• ")
				append(warning.describe(check))
			}
		}
		urlWarningView.visibility = View.VISIBLE
	}

	private fun UrlWarning.describe(check: UrlCheck): String = when (this) {
		UrlWarning.INTERNATIONAL_DOMAIN -> getString(
			R.string.url_warning_international_domain,
			check.host
		)

		UrlWarning.USER_INFO -> getString(
			R.string.url_warning_user_info,
			check.host
		)

		UrlWarning.BACKSLASH -> getString(
			R.string.url_warning_backslash,
			check.host
		)

		UrlWarning.IP_ADDRESS -> getString(
			R.string.url_warning_ip_address,
			check.host
		)

		UrlWarning.SHORTENER -> getString(R.string.url_warning_shortener)
		UrlWarning.INSECURE -> getString(R.string.url_warning_insecure)
	}

	private fun clearRecreation() {
		stopReplay()
		recreationView.apply {
			setImageBitmap(null)
			setOnClickListener(null)
		}
	}

	private fun showReplay(view: ImageView) {
		stopReplay()
		replayIndex = 0
		showReplayFrame(view)
		replayJob = scope.launch {
			while (true) {
				delay(500)
				replayIndex = (replayIndex + 1) % replayScans.size
				showReplayFrame(view)
			}
		}
	}

	private fun showReplayFrame(view: ImageView) {
		val replayScan = replayScans.getOrNull(replayIndex) ?: return
		try {
			val barcode = replayScan.toBarcode()
			view.setImageBitmap(barcode.bitmap(recreationSize))
			view.setOnClickListener {
				view.context.hideSoftKeyboard(contentView)
				view.post {
					startActivity(
						BarcodeActivity.newIntent(this, barcode)
					)
				}
			}
		} catch (_: RuntimeException) {
			clearRecreation()
		}
	}

	private fun stopReplay() {
		replayJob?.cancel()
		replayJob = null
	}

	private fun LinearLayout.fillDataView(
		text: String,
		bytes: ByteArray,
		isEditing: Boolean
	) {
		val items = mutableListOf<Field>()
		val parsedData = parseData(this@DecodeActivity, text, bytes, format, action)
		items.addAll(parsedData.fields)
		when (prefs.showChecksum) {
			"CRC4" -> items.addField(R.string.crc4, String.format("%X", crc4(bytes)))
			"MD5" -> items.addField(R.string.md5, bytes.digest("MD5"))
			"SHA1" -> items.addField(R.string.sha1, bytes.digest("SHA-1"))
			"SHA256" -> items.addField(R.string.sha256, bytes.digest("SHA-256"))
		}
		if (parsedData.type != ParsedContentType.UNKNOWN) {
			items.add(
				0,
				Field(
					R.string.parsed_type,
					getString(parsedData.type.resId)
				)
			)
			lastParsedDataItems = items
			fillDataItems(items, false)
			return
		}
		if (isEditing && lastParsedDataItems.isNotEmpty()) {
			if (!showingDimmed) {
				fillDataItems(lastParsedDataItems, true)
			}
			return
		}
		fillDataItems(items, false)
	}

	private fun TableLayout.fillMetaView(scan: Scan) {
		val items = mutableListOf(
			Field(R.string.quantity, scan.quantity.takeIf { it > 1 }?.toString()),
			Field(R.string.error_correction_level, scan.errorCorrectionLevel),
			Field(R.string.sequence_size, scan.sequenceSize.positiveToString()),
			Field(R.string.sequence_index, scan.sequenceIndex.positiveToString()),
			Field(R.string.sequence_id, scan.sequenceId),
			Field(R.string.gtin_country, scan.country),
			Field(R.string.gtin_add_on, scan.addOn),
			Field(R.string.gtin_price, scan.price),
			Field(R.string.gtin_issue_number, scan.issueNumber),
		)
		if (!scan.version.isNullOrBlank()) {
			val versionString = if (scan.format == ZxingCpp.BarcodeFormat.QRCode) {
				getString(
					R.string.qr_version_and_modules,
					scan.version,
					(scan.version.toIntOrNull() ?: 0) * 4 + 17
				)
			} else {
				scan.version
			}
			items.addField(R.string.barcode_version_number, versionString)
		}
		if (scan.format == ZxingCpp.BarcodeFormat.QRCode &&
			scan.dataMask > -1
		) {
			items.addField(R.string.qr_data_mask, scan.dataMask.toString())
		}
		val itemsWithValues = items.filter { !it.value.isNullOrBlank() }
		if (!itemsWithValues.isEmpty()) {
			metaHeadlineView.visibility = View.VISIBLE
			fillTable(itemsWithValues)
		}
	}

	private fun TableLayout.fillTable(items: List<Field>) {
		removeAllViews()
		visibility = if (items.isEmpty()) View.GONE else {
			val ctx = context
			val spaceBetween = (16f * dp).roundToInt()
			items.forEach { item ->
				val text = item.value
				val tr = TableRow(ctx)
				val keyView = TextView(ctx).apply {
					setKey(item.key)
				}
				val valueView = TextView(ctx).apply {
					setPadding(spaceBetween, 0, 0, 0)
					this.text = text
					setOnClickListener {
						copyToClipboard(text.toString())
					}
				}
				tr.addView(keyView)
				tr.addView(valueView)
				addView(tr)
			}
			View.VISIBLE
		}
	}

	private fun LinearLayout.fillDataItems(
		items: List<Field>,
		dimmed: Boolean
	) {
		showingDimmed = dimmed
		removeAllViews()
		if (items.isEmpty()) {
			dataHeadlineView.visibility = View.GONE
			visibility = View.GONE
			return
		}
		dataHeadlineView.visibility = View.VISIBLE
		val ctx = context
		val spaceBetween = (16f * dp).roundToInt()
		for (item in items) {
			val text = item.value
			if (text.isNullOrBlank()) {
				continue
			}
			val link = item.link

			val rowView = LinearLayout(ctx).apply {
				orientation = LinearLayout.VERTICAL
				layoutParams = LinearLayout.LayoutParams(
					LinearLayout.LayoutParams.MATCH_PARENT,
					LinearLayout.LayoutParams.WRAP_CONTENT
				).apply {
					bottomMargin = spaceBetween
				}
				setBackgroundResource(R.drawable.list_selector)
				setOnClickListener {
					if (link == null) {
						copyToClipboard(text.toString())
					} else {
						MaterialAlertDialogBuilder(ctx)
							.setItems(
								arrayOf(
									getString(R.string.copy_to_clipboard),
									getString(R.string.open_url)
								)
							) { _, which ->
								if (which == 0) {
									copyToClipboard(text.toString())
								} else {
									openUrl(link)
								}
							}
							.show()
					}
				}
			}

			val keyView = TextView(ctx).apply {
				TextViewCompat.setTextAppearance(
					this,
					R.style.SecondaryText
				)
				setKey(item.key)
			}

			val valueView = TextView(ctx).apply {
				TextViewCompat.setTextAppearance(
					this,
					android.R.style.TextAppearance_Medium
				)
				setTextColor(
					ColorStateList.valueOf(
						ctx.obtainStyledAttributes(
							intArrayOf(android.R.attr.textColorPrimary)
						).run {
							try {
								getColor(0, currentTextColor)
							} finally {
								recycle()
							}
						}
					)
				)
				this.text = text
			}

			val alpha = if (dimmed) 0.5f else 1f
			keyView.alpha = alpha
			valueView.alpha = alpha

			rowView.addView(keyView)
			rowView.addView(valueView)
			addView(rowView)
		}
		visibility = View.VISIBLE
	}

	override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
		inflater.inflate(R.menu.fragment_decode, menu)
		if (scan.id > 0L) {
			menu.findItem(R.id.remove).isVisible = true
		}
		if (action is WifiAction) {
			menu.findItem(R.id.copy_password).isVisible = true
		}
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		if (item.itemId in contentMenuItems && !hasCompleteBytes()) {
			return true
		}
		return when (item.itemId) {
			R.id.copy_password -> {
				copyPasswordToClipboard()
				maybeFinish()
				true
			}

			R.id.copy_to_clipboard -> {
				copyToClipboard(textOrHex())
				maybeFinish()
				true
			}

			R.id.copy_hex -> {
				copyToClipboard(formatHexDigits(currentBytes.toHexDigits()).replace('\n', ' '))
				maybeFinish()
				true
			}

			R.id.copy_as_deeplink -> {
				copyToClipboard(deeplinkToCopy())
				maybeFinish()
				true
			}

			R.id.share -> {
				shareText(textOrHex())
				maybeFinish()
				true
			}

			R.id.share_file -> {
				val (data, name) = if (isBinary) {
					Pair(currentBytes, "barcode_content.bin")
				} else {
					Pair(content, "barcode_content.txt")
				}
				scope.launch {
					shareAsFile(data, name)
					maybeFinish()
				}
				true
			}

			R.id.create -> {
				startActivity(
					EncodeActivity.newIntent(
						this,
						if (isBinary) currentBytes else content,
						format
					)
				)
				true
			}

			R.id.remove -> {
				askToRemoveScan(scan.id)
				true
			}

			else -> super.onOptionsItemSelected(item)
		}
	}

	// Don't use the last complete bytes while the hex dump shows others.
	private fun hasCompleteBytes(): Boolean {
		if (hexView.isComplete) {
			return true
		}
		toast(R.string.error_incomplete_byte)
		return false
	}

	private fun askToRemoveScan(id: Long) {
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.really_remove_scan)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				db.removeScan(id)
				finish()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ ->
			}
			.show()
	}

	private fun textOrHex() = if (isBinary) {
		currentBytes.toHexString()
	} else {
		content
	}

	private fun deeplinkToCopy() = if (isBinary) {
		createEncodeDeeplink(format, currentBytes)
	} else {
		createEncodeDeeplink(format, content)
	}

	private fun copyPasswordToClipboard() {
		WifiAction.getPassword(content)?.let { password ->
			copyToClipboard(password, isSensitive = true)
		}
	}

	private fun copyToClipboard(text: String, isSensitive: Boolean = false) {
		(this as android.content.Context).copyToClipboard(text, isSensitive)
		// There's a clipboard popup from Android 13 on.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
			toast(R.string.copied_to_clipboard)
		}
	}

	private fun maybeFinish() {
		if (closeAutomatically) {
			finish()
		}
	}

	private fun executeAction(str: String) {
		if (str.isEmpty() || openLocalDocument(str)) {
			return
		}
		if (action is WifiAction &&
			Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
			!hasLocationPermission { executeAction(str) }
		) {
			return
		}
		scope.launch {
			actionExecuted = action.execute(
				this@DecodeActivity,
				str.toByteArray(),
				format
			)
		}
	}

	private fun openLocalDocument(str: String): Boolean {
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N ||
			!str.startsWith(SCHEME_FILE)
		) {
			return false
		}
		// Needs to be disabled so we get the result.
		closeAutomatically = false
		// file:// can't be used with Scoped Storage anymore.
		startActivityForResult(
			Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
				addCategory(Intent.CATEGORY_OPENABLE)
				type = "*/*"
				if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
					val primary = str.substring(
						SCHEME_FILE.length
					).localDirName() ?: Environment.getExternalStorageDirectory().path
					putExtra(
						DocumentsContract.EXTRA_INITIAL_URI,
						DocumentsContract.buildDocumentUri(
							"com.android.externalstorage.documents",
							"primary:$primary"
						)
					)
				}
			},
			OPEN_DOCUMENT
		)
		return true
	}

	private fun askForFileNameAndSave(raw: ByteArray) {
		// Write permission is only required before Android Q.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
			!hasWritePermission { askForFileNameAndSave(raw) }
		) {
			return
		}
		scope.launch(Dispatchers.Main) {
			val name = askForFileName() ?: return@launch
			withContext(Dispatchers.IO) {
				val message = writeExternalFile(
					name,
					"application/octet-stream"
				) {
					it.write(raw)
				}.toSaveResult()
				withContext(Dispatchers.Main) {
					toast(message)
				}
			}
		}
	}

	companion object {
		const val DECODED_SCAN = "decoded_scan"
		const val DECODED = "decoded"
		private const val SCAN_BUNDLE = "scan_bundle"
		const val SEQUENCE_SCANS = "sequence_scans"
		private const val OPEN_DOCUMENT = 1
		private const val SCHEME_FILE = "file://"
		private const val SHOW_WHEN_LOCKED = "show_when_locked"
		private const val CURRENT_BYTES = "current_bytes"
		private const val CURRENT_TEXT = "current_text"

		// Menu items that use the content.
		private val contentMenuItems = setOf(
			R.id.copy_password,
			R.id.copy_to_clipboard,
			R.id.copy_hex,
			R.id.copy_as_deeplink,
			R.id.share,
			R.id.share_file,
			R.id.create
		)

		fun newIntent(
			context: Context,
			scan: Scan,
			showWhenLocked: Boolean = false,
			replayScans: List<Scan> = emptyList()
		): Intent {
			val args = Bundle()
			args.putBundle(SCAN_BUNDLE, scan.toBundle())
			return Intent(context, DecodeActivity::class.java).apply {
				putExtra(DECODED_SCAN, true)
				putExtra(SHOW_WHEN_LOCKED, showWhenLocked)
				if (replayScans.isNotEmpty()) {
					putExtra(SEQUENCE_SCANS, ReplayScans.put(replayScans))
				}
				putExtras(args)
			}
		}
	}
}

// Binary content only has bytes. Text is counted in the characters that
// are shown, and in bytes too if that differs, because the bytes decide
// how much fits into a code. Modified content is marked, so it's clear
// when editing it back restored the original.
internal fun Resources.contentSize(
	text: String,
	bytes: ByteArray,
	binary: Boolean,
	modified: Boolean
): String {
	val size = countContent(text, bytes, binary)
	return if (modified) {
		getString(R.string.content_size_modified, size)
	} else {
		size
	}
}

private fun Resources.countContent(
	text: String,
	bytes: ByteArray,
	binary: Boolean
): String {
	val byteCount = getQuantityString(
		R.plurals.byte_count,
		bytes.size,
		bytes.size
	)
	if (binary) {
		return byteCount
	}
	val characters = text.codePointCount(0, text.length)
	val characterCount = getQuantityString(
		R.plurals.character_count,
		characters,
		characters
	)
	return if (characters == bytes.size) {
		characterCount
	} else {
		getString(R.string.character_and_byte_count, characterCount, byteCount)
	}
}

// A key is either a string resource or text.
private fun TextView.setKey(key: Any) {
	when (key) {
		is Int -> setText(key)
		else -> text = key.toString()
	}
}

private inline fun <T : View> T.showIf(
	visible: Boolean,
	block: (T) -> Unit
) {
	visibility = if (visible) {
		block.invoke(this)
		View.VISIBLE
	} else {
		View.GONE
	}
}

private val nonAlNum = "[^a-zA-Z0-9]".toRegex()
private val multipleDots = "…+".toRegex()
private fun String.foldNonAlNum() = replace(nonAlNum, "…")
	.replace(multipleDots, "…")

private fun Int.positiveToString() = if (this > -1) this.toString() else ""

// CRC-4 with polynomial x^4 + x + 1.
private fun crc4(input: ByteArray): Int {
	var crc = 0
	var i = 0
	while (i < input.size) {
		val c = input[i].toInt()
		var j = 0x80
		while (j != 0) {
			var bit = crc and 0x8
			crc = crc shl 1
			if (c and j != 0) {
				bit = bit xor 0x8
			}
			if (bit != 0) {
				crc = crc xor 0x3
			}
			j = j ushr 1
		}
		++i
	}
	crc = crc and 0xF
	return crc
}

private fun ByteArray.digest(algorithm: String): CharSequence =
	MessageDigest.getInstance(algorithm).digest(this).toHexString().fold()

private fun String.fold(): CharSequence {
	val l = length
	return if (l > 10) {
		val half = l / 2
		val s = substring(0, half) + "\n" + substring(half)
		SpannableString(s).apply {
			setSpan(
				TypefaceSpan("monospace"),
				0, s.length,
				Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
			)
		}
	} else {
		this
	}
}

private fun String.localDirName(): String? = when {
	endsWith("/") -> this
	else -> File(this).parentFile?.absolutePath
}?.replaceFirst(Regex("^/storage/emulated/0/"), "")
	?.replaceFirst(Regex("^/sdcard/"), "")
	?.trim('/')

private fun Activity.openPickedFile(uri: Uri) {
	startActivity(
		Intent.createChooser(
			Intent(Intent.ACTION_VIEW).apply {
				setDataAndType(uri, contentResolver.getType(uri) ?: "*/*")
				addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
			},
			getString(R.string.open_url)
		)
	)
}
