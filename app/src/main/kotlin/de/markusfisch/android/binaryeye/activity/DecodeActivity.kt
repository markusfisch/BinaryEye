package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import android.text.Editable
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.TextWatcher
import android.text.style.TextAppearanceSpan
import android.text.style.TypefaceSpan
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.appcompat.widget.AppCompatButton
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.children
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.toFormatDescriptionResId
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.showActionSheet
import de.markusfisch.android.binaryeye.content.ContentBarcode
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.ReplayScans
import de.markusfisch.android.binaryeye.content.addField
import de.markusfisch.android.binaryeye.content.checkUrl
import de.markusfisch.android.binaryeye.content.contentKind
import de.markusfisch.android.binaryeye.content.parseData
import de.markusfisch.android.binaryeye.content.shareAsFile
import de.markusfisch.android.binaryeye.content.shareText
import de.markusfisch.android.binaryeye.content.toBarcode
import de.markusfisch.android.binaryeye.content.toErrorCorrectionInt
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.database.contentBytes
import de.markusfisch.android.binaryeye.database.toBundle
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.net.createEncodeDeeplink
import de.markusfisch.android.binaryeye.os.showWhenLocked
import de.markusfisch.android.binaryeye.text.toTextOrNull
import de.markusfisch.android.binaryeye.view.hideSoftKeyboard
import de.markusfisch.android.binaryeye.view.hideWhileKeyboardIsOpen
import de.markusfisch.android.binaryeye.view.initSection
import de.markusfisch.android.binaryeye.view.setGroupBackground
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.updateTooltip
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.binaryeye.widget.formatHexDigits
import de.markusfisch.android.binaryeye.widget.toHexDigits
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.MessageDigest
import kotlin.math.roundToInt
import de.markusfisch.android.binaryeye.content.ParsedField as Field

class DecodeActivity : ContentActivity() {
	private lateinit var contentView: EditText
	private lateinit var contentHeadlineView: TextView
	private lateinit var dataCard: View
	private lateinit var dataView: LinearLayout
	private lateinit var metaHeadlineView: TextView
	private lateinit var metaView: TableLayout
	private lateinit var dataHeadlineView: TextView
	private lateinit var hexHeadlineView: TextView
	private lateinit var hexView: HexEditorView
	private lateinit var hexScrollView: View
	private lateinit var formatDescriptionView: TextView
	private lateinit var recreationHeadlineView: TextView
	private lateinit var recreationView: ImageView
	private lateinit var labelView: EditText
	private lateinit var openButton: AppCompatButton
	private lateinit var labelCard: View
	private lateinit var urlWarningView: TextView
	private lateinit var scan: Scan
	private var replayScans: List<Scan> = emptyList()
	private var replayJob: Job? = null
	private var replayIndex = 0

	private val content: String
		get() = contentView.text.toString()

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

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		if (intent.getBooleanExtra(SHOW_WHEN_LOCKED, false)) {
			showWhenLocked()
		}
		setScreenContentView(R.layout.activity_decode)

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

		labelCard = findViewById(R.id.label_card)
		contentView = findViewById(R.id.content)
		// The edited bytes are restored below. Android would restore
		// the text only, which is a folded preview for binary content.
		contentView.isSaveEnabled = false
		contentHeadlineView = findViewById(R.id.content_headline)
		dataCard = findViewById(R.id.data_card)
		dataView = findViewById(R.id.data)
		metaHeadlineView = findViewById(R.id.meta_headline)
		metaView = findViewById(R.id.meta)
		dataHeadlineView = findViewById(R.id.data_headline)
		dataHeadlineView.setHeadline(
			getString(R.string.section_parsed_data),
			getString(R.string.tap_to_copy)
		)
		hexHeadlineView = findViewById(R.id.hex_headline)
		hexView = findViewById(R.id.hex)
		hexScrollView = findViewById(R.id.hex_scroll)
		formatDescriptionView = findViewById(R.id.format_description)
		recreationHeadlineView = findViewById(R.id.recreation_headline)
		recreationView = findViewById(R.id.recreation)
		labelView = findViewById(R.id.label)
		openButton = findViewById(R.id.open)
		urlWarningView = findViewById(R.id.url_warning)

		val openContent = initSections()
		initActions()

		val descResId = format.toFormatDescriptionResId()
		if (prefs.showMetaData && descResId != 0) {
			formatDescriptionView.setText(descResId)
		} else {
			formatDescriptionView.visibility = View.GONE
		}

		if (scan.id > 0) {
			scan.label?.let {
				labelView.setText(it)
				label = it
			}
		} else {
			labelCard.visibility = View.GONE
		}

		val actions = findViewById<View>(R.id.content_actions)
		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(
			bottom = false,
			onInsets = actions::hideWhileKeyboardIsOpen
		)
		findViewById<View>(R.id.scroll_view).setPaddingFromWindowInsets()

		// Open the content only once, not again when the screen is
		// recreated, for example after rotating the device.
		initContentAndAction(justScanned && state == null)
		updateViewsAndAction(scan.text, originalBytes)
		// Otherwise, there would be nothing that shows the content.
		if (!dataCard.isVisible) {
			openContent()
		}
		state?.getByteArray(CURRENT_BYTES)?.let { bytes ->
			if (!bytes.contentEquals(originalBytes)) {
				// Don't classify the bytes again, because edited text
				// may contain control characters, like the GS separators
				// of GS1 codes, that toTextOrNull() doesn't accept.
				showContent(bytes, state.getString(CURRENT_TEXT))
			}
		}
	}

	override fun refresh() = updateViewsAndAction(
		if (isBinary) "" else content,
		currentBytes
	)

	private fun initSections(): () -> Unit {
		listOf(
			Triple(recreationHeadlineView, R.id.recreation_section, SECTION_RECREATION),
			Triple(hexHeadlineView, R.id.hex_section, SECTION_HEX),
			Triple(metaHeadlineView, R.id.meta_section, SECTION_META)
		).forEach { (headline, bodyId, section) ->
			headline.initSection(findViewById(bodyId), section)
		}
		return contentHeadlineView.initSection(
			findViewById(R.id.content_section),
			SECTION_CONTENT
		)
	}

	// Shows the visible sections as one card.
	private fun updateCards() {
		dataCard.setGroupBackground(first = true, last = true)
		labelCard.setGroupBackground(first = true, last = true)
		val cards = listOf(
			recreationHeadlineView to R.id.recreation_card,
			contentHeadlineView to R.id.content_card,
			hexHeadlineView to R.id.hex_card,
			metaHeadlineView to R.id.meta_card
		).map { (headline, cardId) ->
			findViewById<View>(cardId).apply {
				visibility = headline.visibility
			}
		}
		cards.setGroupBackground()
	}

	private fun initActions() {
		mapOf(
			R.id.action_copy to R.id.copy_to_clipboard,
			R.id.action_share to R.id.share,
			R.id.action_search to R.id.search
		).forEach { (buttonId, itemId) ->
			findViewById<View>(buttonId).setOnClickListener {
				onOptionsItemSelected(createActions().findItem(itemId))
			}
		}
		findViewById<View>(R.id.action_more).setOnClickListener {
			hideSoftKeyboard(contentView)
			showActionSheet(
				createActions().children
					.filter { it.isVisible && it.itemId !in toolbarActions }
					.toList()
			) { onOptionsItemSelected(it) }
		}
	}

	private fun createActions(): Menu {
		val menu = PopupMenu(this, openButton).menu
		menuInflater.inflate(R.menu.fragment_decode, menu)
		menu.findItem(R.id.remove).isVisible = scan.id > 0L
		menu.findItem(R.id.copy_password).isVisible = action is WifiAction
		// Either in the toolbar, or what the main button does.
		menu.findItem(R.id.share).isVisible = canShare() &&
				!findViewById<View>(R.id.action_share).isVisible
		return menu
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
	}

	override fun onDestroy() {
		super.onDestroy()
		// Keep the parts while the screen is only recreated.
		if (isFinishing) {
			ReplayScans.remove(intent?.getStringExtra(SEQUENCE_SCANS))
		}
	}

	private fun initContentAndAction(mayOpenImmediately: Boolean) {
		hexView.onBytesChanged = { bytes -> onHexChanged(bytes) }
		openButton.setOnClickListener {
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
				updateViewsAndAction(text, currentBytes)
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
		updateViewsAndAction(text ?: "", bytes)
	}

	private fun setBinary(binary: Boolean) {
		if (binary == isBinary) {
			return
		}
		isBinary = binary
		contentView.isEnabled = !binary
	}

	private fun updateContentHeadline(size: String) {
		contentHeadlineView.setHeadline(
			getString(
				if (isBinary) {
					R.string.section_raw_barcode_content
				} else {
					R.string.section_raw_barcode_content_editable
				}
			),
			size
		)
	}

	private fun TextView.setHeadline(title: String, summary: String) {
		text = SpannableStringBuilder(title).apply {
			append("\n")
			append(summary)
			setSpan(
				TextAppearanceSpan(this@DecodeActivity, R.style.SectionSummary),
				title.length,
				length,
				Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
			)
		}
	}

	private fun isUnmodified(
		text: String = content,
		bytes: ByteArray = currentBytes
	) = if (isBinary) {
		bytes.contentEquals(originalBytes)
	} else {
		text == scan.text
	}

	private fun updateViewsAndAction(text: String, bytes: ByteArray? = null) {
		val b = bytes ?: text.toByteArray()
		resolveAction(contentBytes(text, b))
		updateViews(text, b)
	}

	private fun resolveAction(bytes: ByteArray) {
		if (!isBinary && !action.canExecuteOn(bytes, format)) {
			action = ActionRegistry.getAction(bytes, format)
		}
		openButton.setText(actionTitleResId(isBinary))
		openButton.updateTooltip()
		openButton.setCompoundDrawablesRelativeWithIntrinsicBounds(
			actionIconResId(isBinary), 0, 0, 0
		)
		findViewById<View>(R.id.action_search).isVisible = !isBinary
		// There's no space for both on narrow screens.
		findViewById<View>(R.id.action_share).isVisible = canShare() &&
				(isBinary || resources.getBoolean(R.bool.share_beside_search))
	}

	private fun canShare() = isBinary || action !is ShareAction

	private fun updateViews(text: String, bytes: ByteArray) {
		updateUrlWarning(text)
		dataView.fillDataView(text, bytes, text != scan.text)
		metaView.fillMetaView(scan, bytes)
		val unmodified = isUnmodified(text, bytes)
		updateContentHeadline(
			resources.contentSize(text, bytes, isBinary, !unmodified)
		)
		recreationHeadlineView.showIf(prefs.showRecreation) {}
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
		updateCards()
	}

	private fun updateUrlWarning(text: String) {
		val check = if (isBinary) null else checkUrl(text)
		if (check == null || check.warnings.isEmpty()) {
			urlWarningView.visibility = View.GONE
			return
		}
		urlWarningView.text = describeWarnings(check)
		urlWarningView.visibility = View.VISIBLE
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
		val parsedData = parseData(this@DecodeActivity, text, bytes, format, action)
		val kind = contentKind(parsedData.type, action, text, format)
		setTitle(kind.titleResId)
		this@DecodeActivity.findViewById<View>(R.id.seal_status)
			.showSealStatus(parsedData.sealStatus)
		val items = if (parsedData.type == ParsedContentType.UNKNOWN) {
			emptyList()
		} else {
			parsedData.fields.filter { !it.value.isNullOrBlank() }
		}
		// Keep the last data while editing, so the views below don't jump
		// when the content can't be parsed for a moment.
		if (items.isEmpty() && isEditing && lastParsedDataItems.isNotEmpty()) {
			if (!showingDimmed) {
				fillDataItems(lastParsedDataItems, true)
			}
			return
		}
		lastParsedDataItems = items
		dataHeadlineView.setCompoundDrawablesRelativeWithIntrinsicBounds(
			kind.iconResId, 0, 0, 0
		)
		fillDataItems(items, false)
	}

	private fun TableLayout.fillMetaView(scan: Scan, bytes: ByteArray) {
		val items = mutableListOf<Field>()
		if (prefs.showMetaData) {
			items.addMetaData(scan)
			metaHeadlineView.setHeadline(
				format.prettifyFormatName(),
				getString(R.string.section_meta)
			)
		} else {
			metaHeadlineView.setText(R.string.section_meta)
		}
		when (prefs.showChecksum) {
			"CRC4" -> items.addField(R.string.crc4, String.format("%X", crc4(bytes)))
			"MD5" -> items.addField(R.string.md5, bytes.digest("MD5"))
			"SHA1" -> items.addField(R.string.sha1, bytes.digest("SHA-1"))
			"SHA256" -> items.addField(R.string.sha256, bytes.digest("SHA-256"))
		}
		val itemsWithValues = items.filter { !it.value.isNullOrBlank() }
		fillTable(itemsWithValues)
		metaHeadlineView.isVisible = prefs.showMetaData ||
				itemsWithValues.isNotEmpty()
	}

	private fun MutableList<Field>.addMetaData(scan: Scan) {
		listOf(
			Field(R.string.quantity, scan.quantity.takeIf { it > 1 }?.toString()),
			Field(R.string.error_correction_level, scan.errorCorrectionLevel),
			Field(R.string.sequence_size, scan.sequenceSize.positiveToString()),
			Field(R.string.sequence_index, scan.sequenceIndex.positiveToString()),
			Field(R.string.sequence_id, scan.sequenceId),
			Field(R.string.gtin_country, scan.country),
			Field(R.string.gtin_add_on, scan.addOn),
			Field(R.string.gtin_price, scan.price),
			Field(R.string.gtin_issue_number, scan.issueNumber),
		).forEach(::add)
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
			addField(R.string.barcode_version_number, versionString)
		}
		if (scan.format == ZxingCpp.BarcodeFormat.QRCode &&
			scan.dataMask > -1
		) {
			addField(R.string.qr_data_mask, scan.dataMask.toString())
		}
	}

	private fun TableLayout.fillTable(items: List<Field>) {
		removeAllViews()
		// Wrap long values, like checksums, instead of cutting them off.
		setColumnShrinkable(VALUE_COLUMN, true)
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
		addFields(items, dimmed)
		dataCard.isVisible = items.isNotEmpty()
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

			R.id.search -> {
				hideSoftKeyboard(contentView)
				searchContent(content)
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

	companion object {
		const val DECODED_SCAN = "decoded_scan"
		const val DECODED = "decoded"
		const val SCAN_BUNDLE = "scan_bundle"
		const val SEQUENCE_SCANS = "sequence_scans"
		const val SHOW_WHEN_LOCKED = "show_when_locked"
		private const val CURRENT_BYTES = "current_bytes"
		private const val CURRENT_TEXT = "current_text"
		private const val VALUE_COLUMN = 1
		private const val SECTION_CONTENT = "content"
		private const val SECTION_RECREATION = "recreation"
		private const val SECTION_META = "meta"
		private const val SECTION_HEX = "hex"

		// These have a button of their own.
		private val toolbarActions = setOf(
			R.id.copy_to_clipboard,
			R.id.search
		)

		// Menu items that use the content.
		private val contentMenuItems = setOf(
			R.id.copy_password,
			R.id.copy_to_clipboard,
			R.id.copy_hex,
			R.id.copy_as_deeplink,
			R.id.share,
			R.id.search,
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

private fun ByteArray.digest(algorithm: String): CharSequence = SpannableString(
	MessageDigest.getInstance(algorithm).digest(this).toHexString()
).apply {
	setSpan(
		TypefaceSpan("monospace"),
		0, length,
		Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
	)
}
