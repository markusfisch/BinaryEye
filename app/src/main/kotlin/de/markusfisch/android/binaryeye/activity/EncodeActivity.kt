package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.LayoutRes
import androidx.annotation.VisibleForTesting
import androidx.appcompat.widget.SwitchCompat
import androidx.core.net.toUri
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.toFormatDescriptionResId
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.Barcode
import de.markusfisch.android.binaryeye.content.BarcodeColors
import de.markusfisch.android.binaryeye.content.ContentBarcode
import de.markusfisch.android.binaryeye.content.ContentKind
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.content.TemplateResult
import de.markusfisch.android.binaryeye.content.readLocationForForm
import de.markusfisch.android.binaryeye.content.readVCardForForm
import de.markusfisch.android.binaryeye.net.isEncodeDeeplink
import de.markusfisch.android.binaryeye.text.toTextOrNull
import de.markusfisch.android.binaryeye.text.unescape
import de.markusfisch.android.binaryeye.view.hideSoftKeyboard
import de.markusfisch.android.binaryeye.view.initSection
import de.markusfisch.android.binaryeye.view.setGroupBackground
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.widget.ContentPickerItem
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.binaryeye.widget.TemplateForm
import de.markusfisch.android.binaryeye.widget.addContentPicker
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.binaryeye.zxingcpp.toBarcodeFormatOrNull
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

class EncodeActivity : AbstractBaseActivity() {
	private lateinit var pickerView: View
	private lateinit var formScrollView: View
	private lateinit var formActionsView: View
	private lateinit var asTextButton: View
	private lateinit var asFormButton: View
	private lateinit var previewCard: LinearLayout
	private lateinit var previewView: ImageView
	private lateinit var previewTextsView: View
	private lateinit var previewFormatView: TextView
	private lateinit var previewStateView: TextView
	private lateinit var templateIconView: ImageView
	private lateinit var templateView: Spinner
	private lateinit var templateFormView: LinearLayout
	private lateinit var textInputView: View
	private lateinit var formatView: Spinner
	private lateinit var formatDescriptionView: TextView
	private lateinit var ecCard: View
	private lateinit var ecSpinner: Spinner
	private lateinit var colorsCard: View
	private lateinit var colorsSpinner: Spinner
	private lateinit var addQuietZoneSwitch: SwitchCompat
	private lateinit var contentView: EditText
	private lateinit var unescapeCheckBox: CheckBox
	private lateinit var hexCard: View
	private lateinit var hexView: HexEditorView

	// Only enabled if the form was opened from the picker.
	private val backToPicker = object : OnBackPressedCallback(false) {
		override fun handleOnBackPressed() {
			showPicker()
		}
	}

	// Set while one view updates the other.
	private var syncing = false

	private val writeableFormats = arrayListOf(
		BarcodeFormat.Aztec,
		BarcodeFormat.Codabar,
		BarcodeFormat.Code39Std,
		BarcodeFormat.Code39Ext,
		BarcodeFormat.Code32,
		BarcodeFormat.PZN,
		BarcodeFormat.Code93,
		BarcodeFormat.Code128,
		BarcodeFormat.DataBar,
		BarcodeFormat.DataBarOmni,
		BarcodeFormat.DataBarStk,
		BarcodeFormat.DataBarLtd,
		BarcodeFormat.DataBarExp,
		BarcodeFormat.DataBarExpStk,
		BarcodeFormat.DataMatrix,
		BarcodeFormat.DXFilmEdge,
		BarcodeFormat.EAN8,
		BarcodeFormat.EAN13,
		BarcodeFormat.ITF,
		BarcodeFormat.MaxiCode,
		BarcodeFormat.PDF417,
		BarcodeFormat.QRCode,
		BarcodeFormat.MicroQRCode,
		BarcodeFormat.RMQRCode,
		BarcodeFormat.UPCA,
		BarcodeFormat.UPCE,
	)
	private val templateFormats = setOf(
		BarcodeFormat.Aztec,
		BarcodeFormat.DataMatrix,
		BarcodeFormat.PDF417,
		BarcodeFormat.QRCode,
		BarcodeFormat.RMQRCode,
	)

	private val popularFormats = listOf(
		BarcodeFormat.EAN13,
		BarcodeFormat.Code128,
		BarcodeFormat.DataMatrix,
		BarcodeFormat.PDF417
	)

	// The formats the user can pick for the current template.
	private var formats: List<BarcodeFormat> = writeableFormats
	private val selectedFormat: BarcodeFormat
		get() = formats[formatView.selectedItemPosition]

	private var bytes: ByteArray? = null
	private var bytesFromFile = false
	private var fileImport: Job? = null
	private var previewJob: Job? = null
	private var templateForm: TemplateForm? = null
	private val template: ContentTemplate
		get() = templateForm?.template ?: ContentTemplate.TEXT

	override fun onActivityResult(
		requestCode: Int,
		resultCode: Int,
		resultData: Intent?
	) {
		super.onActivityResult(requestCode, resultCode, resultData)
		when (requestCode) {
			PICK_FILE_RESULT_CODE -> {
				if (resultCode == Activity.RESULT_OK &&
					resultData != null &&
					resultData.data != null
				) {
					hideSoftKeyboard(contentView)
					val uri = resultData.data ?: return
					fileImport?.cancel()
					fileImport = lifecycleScope.launch {
						var errorResId = R.string.error_no_content
						val imported = withContext(Dispatchers.IO) {
							try {
								contentResolver.openInputStream(uri)?.use {
									it.readBytesMax(MAX_FILE_SIZE)
								}
							} catch (_: FileTooLargeException) {
								errorResId = R.string.error_file_too_large
								null
							} catch (_: IOException) {
								null
							} catch (_: SecurityException) {
								null
							}
						}
						fileImport = null
						if (imported == null) {
							toast(errorResId)
						} else {
							setTextOrBytes(imported)
							showForm()
						}
					}
				}
			}
		}
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_encode)
		setTitle(R.string.compose_barcode)

		pickerView = findViewById(R.id.picker_view)
		formScrollView = findViewById(R.id.scroll_view)
		formActionsView = findViewById(R.id.form_actions)
		asTextButton = findViewById(R.id.edit_as_text)
		asFormButton = findViewById(R.id.edit_as_form)
		previewCard = findViewById(R.id.preview_card)
		previewView = findViewById(R.id.preview)
		previewTextsView = findViewById(R.id.preview_texts)
		previewFormatView = findViewById(R.id.preview_format)
		previewStateView = findViewById(R.id.preview_state)
		initPicker()

		templateView = findViewById(R.id.template)
		templateFormView = findViewById(R.id.template_form)
		textInputView = findViewById(R.id.text_input)
		templateIconView = findViewById(R.id.template_icon)
		templateIconView.setImageResource(template.kind().iconResId)
		templateView.setEntries(
			ContentTemplate.entries.map { getString(it.titleResId) },
			R.layout.spinner_title
		)
		templateView.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(
				parentView: AdapterView<*>?,
				selectedItemView: View?,
				position: Int,
				id: Long
			) {
				setTemplate(ContentTemplate.entries[position])
			}

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}

		formatView = findViewById(R.id.format)
		formatDescriptionView = findViewById(R.id.format_description)
		setFormatAdapter()
		formatView.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(
				parentView: AdapterView<*>?,
				selectedItemView: View?,
				position: Int,
				id: Long
			) {
				val format = formats[position]
				val descResId = format.name.toFormatDescriptionResId()
				if (descResId != 0) {
					formatDescriptionView.setText(descResId)
					formatDescriptionView.visibility = View.VISIBLE
				} else {
					formatDescriptionView.visibility = View.GONE
				}
				val arrayId = when (format) {
					BarcodeFormat.Aztec -> R.array.aztec_error_correction_levels
					BarcodeFormat.QRCode -> R.array.qr_error_correction_levels
					BarcodeFormat.MicroQRCode -> R.array.mqr_error_correction_levels
					BarcodeFormat.RMQRCode -> R.array.rmqr_error_correction_levels
					BarcodeFormat.PDF417 -> R.array.pdf417_error_correction_levels
					else -> 0
				}
				if (arrayId > 0) {
					ecSpinner.setEntries(resources.getStringArray(arrayId).toList())
					val idx = format.unpackEcLevel(
						prefs.indexOfLastSelectedEcLevel
					)
					if (idx < ecSpinner.adapter.count) {
						ecSpinner.setSelection(idx)
					}
				}
				ecCard.isVisible = arrayId > 0
				colorsCard.isVisible = format.canBeInverted()
				updateCards()
				updatePreview()
			}

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}

		ecCard = findViewById(R.id.error_correction_card)
		ecSpinner = findViewById(R.id.error_correction_level)
		ecSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(
				parentView: AdapterView<*>?,
				selectedItemView: View?,
				position: Int,
				id: Long
			) {
				prefs.indexOfLastSelectedEcLevel = selectedFormat.packEcLevel(
					prefs.indexOfLastSelectedEcLevel,
					position
				)
				updatePreview()
			}

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}

		colorsCard = findViewById(R.id.colors_card)
		colorsSpinner = findViewById(R.id.colors)
		colorsSpinner.setEntries(resources.getStringArray(R.array.colors).toList())
		colorsSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(
				parentView: AdapterView<*>?,
				selectedItemView: View?,
				position: Int,
				id: Long
			) = updatePreview()

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}
		addQuietZoneSwitch = findViewById(R.id.add_quiet_zone)
		addQuietZoneSwitch.isChecked = prefs.addQuietZone
		addQuietZoneSwitch.setOnCheckedChangeListener { _, _ -> updatePreview() }

		contentView = findViewById<EditText>(R.id.content).apply {
			doAfterTextChanged {
				fileImport?.cancel()
				updateFormActions()
				if (!syncing) {
					updateHexFromText()
				}
				updatePreview()
			}
		}
		unescapeCheckBox = findViewById(R.id.unescape)
		unescapeCheckBox.isChecked = prefs.expandEscapeSequences
		unescapeCheckBox.setOnCheckedChangeListener { _, _ ->
			if (!syncing) {
				updateHexFromText()
			}
			updatePreview()
		}
		hexView = findViewById(R.id.hex)
		hexView.onBytesChanged = { onHexChanged(it) }
		hexCard = findViewById(R.id.hex_card)
		if (!prefs.showHexDump) {
			hexCard.visibility = View.GONE
		}
		findViewById<TextView>(R.id.hex_headline).initSection(
			findViewById(R.id.hex_section),
			SECTION_HEX
		)
		initSettings()
		initFormActions()

		state?.getInt(TEMPLATE)?.let {
			ContentTemplate.entries.getOrNull(it)
		}?.let {
			setTemplate(it, state.getBundle(TEMPLATE_VALUES))
		}

		val imported = state?.getByteArray(IMPORTED_BYTES)
		if (imported == null) {
			applyIntent(state == null)
		} else {
			setEncodeByteArray(imported, fromFile = true)
		}

		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		formScrollView.setPaddingFromWindowInsets()
		pickerView.setPaddingFromWindowInsets()

		onBackPressedDispatcher.addCallback(this, backToPicker)
		if (state?.getBoolean(PICKER_VISIBLE) ?: !hasArguments()) {
			showPicker()
		} else {
			backToPicker.isEnabled = state?.getBoolean(FROM_PICKER) == true
		}
		updateFormActions()
		updateCards()
		updatePreview()
	}

	override fun onSupportNavigateUp(): Boolean {
		if (backToPicker.isEnabled) {
			showPicker()
			return true
		}
		return super.onSupportNavigateUp()
	}

	private fun initFormActions() {
		asTextButton.setOnClickListener { editAsText() }
		asFormButton.setOnClickListener { editAsForm() }
		findViewById<View>(R.id.pick_file).setOnClickListener { pickFile() }
		listOf<View>(findViewById(R.id.encode), previewCard).forEach { view ->
			view.setOnClickListener { encode() }
		}
	}

	private fun initSettings() {
		mapOf(
			R.id.template_row to templateView,
			R.id.format_card to formatView,
			R.id.error_correction_card to ecSpinner,
			R.id.colors_card to colorsSpinner
		).forEach { (rowId, spinner) ->
			findViewById<View>(rowId).setOnClickListener { spinner.performClick() }
		}
		findViewById<View>(R.id.quiet_zone_card).setOnClickListener {
			addQuietZoneSwitch.toggle()
		}
	}

	private fun updateCards() {
		listOf<View>(previewCard).setGroupBackground()
		listOf<View>(findViewById(R.id.content_card), hexCard).setGroupBackground()
		listOf<View>(
			findViewById(R.id.format_card),
			ecCard,
			colorsCard,
			findViewById(R.id.quiet_zone_card)
		).setGroupBackground()
	}

	// Shows what is going to be created. Waits a little because every
	// key would start a new preview otherwise.
	private fun updatePreview() {
		previewJob?.cancel()
		if (pickerView.isVisible) {
			return
		}
		previewJob = lifecycleScope.launch {
			delay(PREVIEW_DELAY)
			val content = buildContent()
			val format = selectedFormat
			previewFormatView.text = format.name.prettifyFormatName()
			val bitmap = content?.let {
				val barcode = barcodeOf(it)
				val size = format.previewSize()
				withContext(Dispatchers.Default) {
					try {
						encodePreview(barcode, size)
					} catch (_: Exception) {
						null
					}
				}
			}
			showPreview(bitmap)
			previewStateView.setText(
				when {
					bitmap != null -> R.string.preview_ready
					content != null -> R.string.preview_impossible
					else -> R.string.preview_incomplete
				}
			)
		}
	}

	// Wide barcodes like PDF417 or EAN need the whole width of the card,
	// square ones have some space left for the text.
	private fun showPreview(bitmap: Bitmap?) {
		val wide = bitmap != null && bitmap.width > bitmap.height * 3 / 2
		val gap = resources.getDimensionPixelSize(R.dimen.preview_gap)
		val size = resources.getDimensionPixelSize(R.dimen.preview_size)
		previewCard.orientation = if (wide) {
			LinearLayout.VERTICAL
		} else {
			LinearLayout.HORIZONTAL
		}
		previewView.layoutParams = if (wide) {
			LinearLayout.LayoutParams(
				LinearLayout.LayoutParams.MATCH_PARENT,
				LinearLayout.LayoutParams.WRAP_CONTENT
			)
		} else {
			LinearLayout.LayoutParams(size, size)
		}
		previewTextsView.layoutParams = LinearLayout.LayoutParams(
			LinearLayout.LayoutParams.MATCH_PARENT,
			LinearLayout.LayoutParams.WRAP_CONTENT
		).apply {
			if (wide) topMargin = gap else marginStart = gap
		}
		if (bitmap != null) {
			previewView.scaleType = ImageView.ScaleType.FIT_CENTER
			// A transparent barcode is made for another background.
			previewView.setBackgroundColor(
				when (selectedColors()) {
					BarcodeColors.BLACK_ON_TRANSPARENT -> Color.WHITE
					BarcodeColors.WHITE_ON_TRANSPARENT -> Color.BLACK
					else -> Color.TRANSPARENT
				}
			)
			previewView.setImageBitmap(bitmap)
		} else {
			previewView.scaleType = ImageView.ScaleType.CENTER
			previewView.setBackgroundResource(R.drawable.background_field)
			previewView.setImageResource(R.drawable.ic_action_scan)
		}
	}

	private fun BarcodeFormat.previewSize(): Int {
		val width = previewCard.width - previewCard.paddingLeft -
				previewCard.paddingRight
		return when (this) {
			// Three times as wide as the given size.
			BarcodeFormat.PDF417 -> width / 3
			else -> width
		}.coerceAtLeast(resources.getDimensionPixelSize(R.dimen.preview_size))
	}

	private fun initPicker() {
		fun itemFor(
			template: ContentTemplate,
			titleResId: Int = template.titleResId
		) = ContentPickerItem(template.kind().iconResId, getString(titleResId)) {
			setTemplate(template)
			showForm()
		}
		findViewById<LinearLayout>(R.id.picker).addContentPicker(
			listOf(
				itemFor(
					ContentTemplate.TEXT,
					R.string.create_text_or_link
				),
				itemFor(ContentTemplate.WIFI),
				itemFor(ContentTemplate.CONTACT),
				itemFor(ContentTemplate.EVENT),
				itemFor(ContentTemplate.EMAIL),
				itemFor(ContentTemplate.PHONE),
				itemFor(ContentTemplate.SMS),
				itemFor(ContentTemplate.LOCATION)
			),
			listOf(
				itemFor(ContentTemplate.EPC),
				ContentPickerItem(
					R.drawable.ic_seal_verified,
					getString(R.string.parsed_type_digital_seal),
					getString(R.string.seal_create_summary)
				) {
					startActivity(Intent(this, CreateSealActivity::class.java))
				},
				ContentPickerItem(
					R.drawable.ic_content_barcode,
					getString(R.string.create_specific_format),
					popularFormats.joinToString { it.name.prettifyFormatName() }
				) {
					if (template != ContentTemplate.TEXT) {
						setTemplate(ContentTemplate.TEXT)
						// The form may have replaced the format.
						selectLastFormat()
					}
					showForm()
				},
				ContentPickerItem(
					R.drawable.ic_action_pick_file,
					getString(R.string.pick_file),
					onClick = ::pickFile
				)
			)
		)
	}

	private fun showPicker() {
		hideSoftKeyboard(contentView)
		setPickerVisible(true)
	}

	private fun showForm() {
		if (pickerView.isVisible) {
			setPickerVisible(false)
		}
	}

	private fun setPickerVisible(visible: Boolean) {
		pickerView.isVisible = visible
		// Spinners only work if they have a layout.
		formScrollView.isInvisible = visible
		formActionsView.isVisible = !visible
		backToPicker.isEnabled = !visible
		updateFormActions()
		updatePreview()
	}

	private fun hasArguments() = intent?.dataString != null ||
			intent?.extras?.let {
				it.containsKey(CONTENT_TEXT) ||
						it.containsKey(CONTENT_RAW) ||
						it.containsKey(FORMAT)
			} == true

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		applyIntent(true)
		if (hasArguments()) {
			showForm()
		}
	}

	private fun updateFormActions() {
		asTextButton.isVisible = template != ContentTemplate.TEXT
		asFormButton.isVisible = template == ContentTemplate.TEXT &&
				bytes == null && contentView.text.let {
			it.trimStart().startsWith("BEGIN:VCARD", true) ||
					readLocationForForm(it.toString()) != null
		}
	}

	private fun pickFile() {
		startActivityForResult(
			Intent.createChooser(
				Intent(Intent.ACTION_GET_CONTENT).apply {
					type = "*/*"
				},
				getString(R.string.pick_file)
			),
			PICK_FILE_RESULT_CODE
		)
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
		outState.putBoolean(PICKER_VISIBLE, pickerView.isVisible)
		outState.putBoolean(FROM_PICKER, backToPicker.isEnabled)
		if (bytesFromFile) {
			outState.putByteArray(IMPORTED_BYTES, bytes)
		}
		outState.putInt(TEMPLATE, template.ordinal)
		templateForm?.let { form ->
			outState.putBundle(TEMPLATE_VALUES, Bundle().also { form.saveTo(it) })
		}
	}

	override fun onPause() {
		super.onPause()
		// Remember the format among all formats, not its position in the
		// list of the current template.
		prefs.indexOfLastSelectedFormat = writeableFormats.indexOf(selectedFormat)
		prefs.expandEscapeSequences = unescapeCheckBox.isChecked
		prefs.addQuietZone = addQuietZoneSwitch.isChecked
	}

	private fun applyIntent(applyDefaultFormat: Boolean) {
		val args = Bundle().apply {
			intent?.extras?.let { putAll(it) }
			getExtrasFromDeeplink()?.let { putAll(it) }
		}.takeIf { !it.isEmpty }
		val hasTextContent = args?.containsKey(CONTENT_TEXT) == true
		val hasRawContent = args?.containsKey(CONTENT_RAW) == true
		var complete = bytes?.isNotEmpty() == true ||
				contentView.text?.isNotEmpty() == true

		if (hasTextContent || hasRawContent) {
			setTemplate(ContentTemplate.TEXT)
			clearBytes()
		}

		if (hasTextContent) {
			args.getString(CONTENT_TEXT)?.let {
				contentView.setText(it)
				complete = it.isNotEmpty()
			}
		}
		if (hasRawContent) {
			args.getByteArray(CONTENT_RAW)?.let {
				complete = it.isNotEmpty()
				setEncodeByteArray(it)
			}
		}

		val barcodeFormat = args?.getString(FORMAT)
		if (barcodeFormat != null) {
			// Links may use legacy names like DATA_MATRIX.
			selectFormat(
				barcodeFormat.toBarcodeFormatOrNull()?.takeIf {
					it in formats
				} ?: BarcodeFormat.QRCode
			)
		} else if (applyDefaultFormat) {
			formatView.post { selectLastFormat() }
		}

		if (complete &&
			args?.getBoolean(EXECUTE, false) == true
		) {
			contentView.post {
				val content = getContent() ?: return@post
				startActivity(newBarcodeIntent(content))
				finish()
			}
		}
	}

	private fun encode() {
		if (fileImport?.isActive == true) {
			return
		}
		hideSoftKeyboard(contentView)
		val content = getContent() ?: return
		contentView.post {
			startActivity(newBarcodeIntent(content))
		}
	}

	private fun clearBytes() {
		fileImport?.cancel()
		bytes = null
		bytesFromFile = false
		contentView.isEnabled = true
		contentView.hint = null
		unescapeCheckBox.isEnabled = true
	}

	// Turn the form into text to make changes the form doesn't offer.
	private fun editAsText() {
		val form = templateForm ?: return
		when (val result = form.build()) {
			is TemplateResult.Invalid -> form.showError(result)
			is TemplateResult.Content -> {
				setTemplate(ContentTemplate.TEXT)
				clearBytes()
				// Keep escapes like the "\n" in a vCard as they are.
				if (result.text.contains('\\')) {
					unescapeCheckBox.isChecked = false
				}
				contentView.setText(result.text)
				contentView.requestFocus()
			}
		}
	}

	// Put a shared contact or location into the form, which drops photos
	// and other fields that don't fit into a barcode anyway.
	private fun editAsForm() {
		val text = contentView.text.toString()
		val location = readLocationForForm(text)
		val values = location ?: readVCardForForm(text)
		if (values == null) {
			toast(R.string.error_no_content)
			return
		}
		hideSoftKeyboard(contentView)
		setTemplate(
			if (location != null) {
				ContentTemplate.LOCATION
			} else {
				ContentTemplate.CONTACT
			},
			Bundle().apply {
				for ((key, value) in values) {
					putString(key, value)
				}
			}
		)
	}

	private fun setTemplate(
		newTemplate: ContentTemplate,
		savedValues: Bundle? = null
	) {
		if (newTemplate == template && savedValues == null) {
			return
		}
		if (templateView.selectedItemPosition != newTemplate.ordinal) {
			templateView.setSelection(newTemplate.ordinal)
		}
		setFormats(
			when (newTemplate) {
				ContentTemplate.TEXT -> writeableFormats
				// EPC QR codes must be QR Codes.
				ContentTemplate.EPC -> listOf(BarcodeFormat.QRCode)
				// Structured content needs a format that can hold any text.
				else -> writeableFormats.filter { it in templateFormats }
			}
		)
		if (newTemplate == ContentTemplate.TEXT) {
			templateForm = null
			templateFormView.removeAllViews()
			templateFormView.visibility = View.GONE
			textInputView.visibility = View.VISIBLE
			onTemplateChanged()
			return
		}
		hideSoftKeyboard(contentView)
		templateForm = TemplateForm(
			templateFormView,
			newTemplate,
			savedValues,
			::updatePreview
		)
		templateFormView.visibility = View.VISIBLE
		textInputView.visibility = View.GONE
		onTemplateChanged()
	}

	private fun onTemplateChanged() {
		templateIconView.setImageResource(template.kind().iconResId)
		hexCard.isVisible = template == ContentTemplate.TEXT && prefs.showHexDump
		updateCards()
		updateFormActions()
		updatePreview()
	}

	// Keeps the selected format if the new list has it, and picks a QR
	// Code otherwise, which every list has.
	private fun setFormats(newFormats: List<BarcodeFormat>) {
		if (newFormats == formats) {
			return
		}
		val previous = selectedFormat
		formats = newFormats
		setFormatAdapter()
		selectFormat(previous.takeIf { it in formats } ?: BarcodeFormat.QRCode)
	}

	private fun setFormatAdapter() {
		formatView.setEntries(formats.map { it.name.prettifyFormatName() })
	}

	private fun selectFormat(format: BarcodeFormat) {
		formatView.setSelection(formats.indexOf(format))
	}

	private fun selectLastFormat() {
		// An imported profile may hold any index.
		writeableFormats.getOrNull(
			prefs.indexOfLastSelectedFormat
		)?.takeIf { it in formats }?.let(::selectFormat)
	}

	private fun selectedColors() = if (selectedFormat.canBeInverted()) {
		BarcodeColors.entries[colorsSpinner.selectedItemPosition]
	} else {
		BarcodeColors.BLACK_ON_WHITE
	}

	private fun barcodeOf(content: Any) = selectedFormat.let { format ->
		ContentBarcode(
			content,
			format,
			format.getErrorCorrectionLevel(ecSpinner.selectedItemPosition),
			addQuietZoneSwitch.isChecked,
			selectedColors()
		)
	}

	private fun newBarcodeIntent(content: Any) = barcodeOf(content).let {
		BarcodeActivity.newIntent(this, it, it.colors.ordinal)
	}

	private fun getContent(): Any? = buildContent(
		onInvalid = { templateForm?.showError(it) },
		onError = { toast(it) }
	)

	// Returns null if there's nothing to encode (yet).
	private fun buildContent(
		onInvalid: (TemplateResult.Invalid) -> Unit = {},
		onError: (String) -> Unit = {}
	): Any? {
		templateForm?.let { form ->
			return when (val result = form.build()) {
				is TemplateResult.Content -> result.text
				is TemplateResult.Invalid -> {
					onInvalid(result)
					null
				}
			}
		}
		// Don't use the last complete bytes while the hex dump shows others.
		if (!hexView.isComplete) {
			onError(getString(R.string.error_incomplete_byte))
			return null
		}
		if (bytes != null) {
			return bytes
		}
		val text = contentView.text.toString()
		if (text.isEmpty()) {
			onError(getString(R.string.error_no_content))
			return null
		}
		return try {
			contentOfText(text)
		} catch (e: IllegalArgumentException) {
			onError(e.message ?: "Invalid escape sequence")
			null
		}
	}

	// Returns what to encode for the given text, a String or a
	// ByteArray, or throws an IllegalArgumentException.
	private fun contentOfText(text: String): Any {
		if (!unescapeCheckBox.isChecked) {
			return text
		}
		val expanded = text.unescape()
		// Return a ByteArray if there were escape sequences for
		// non-printable characters.
		return if (expanded.any { it.code < 32 && it.code !in setOf(9, 10, 13) }) {
			// Do not expand UTF-8 sequences in binary data.
			if (expanded.any { it.code > 0xff }) {
				throw IllegalArgumentException(getString(R.string.error_encoding_barcode))
			}
			expanded.toByteArray(Charsets.ISO_8859_1)
		} else {
			expanded
		}
	}

	// Show the bytes the text would be encoded to.
	private fun updateHexFromText() {
		val content = bytes ?: try {
			contentOfText(contentView.text.toString())
		} catch (_: IllegalArgumentException) {
			// Keep the last valid bytes while an escape is incomplete.
			return
		}
		hexView.setBytes(
			when (content) {
				is ByteArray -> content
				else -> content.toString().toByteArray()
			}
		)
	}

	private fun onHexChanged(newBytes: ByteArray) {
		syncing = true
		setTextOrBytes(newBytes)
		syncing = false
	}

	// Bytes become text if they are text, or binary content otherwise.
	private fun setTextOrBytes(newBytes: ByteArray) {
		setTemplate(ContentTemplate.TEXT)
		val text = newBytes.toTextOrNull()
		if (text != null) {
			if (bytes != null) {
				clearBytes()
			}
			// Keep backslashes as they are.
			if (unescapeCheckBox.isChecked && text.contains('\\')) {
				unescapeCheckBox.isChecked = false
			}
			contentView.setText(text)
		} else {
			setEncodeByteArray(newBytes, fromFile = true)
		}
	}

	// Only bytes from a file or the hex editor have to survive
	// recreation, others are in the intent.
	private fun setEncodeByteArray(content: ByteArray, fromFile: Boolean = false) {
		setTemplate(ContentTemplate.TEXT)
		bytes = content
		bytesFromFile = fromFile
		contentView.text = null
		contentView.hint = getString(R.string.binary_data)
		contentView.isEnabled = false
		unescapeCheckBox.isEnabled = false
		hexView.setBytes(content)
		updateFormActions()
		updatePreview()
	}

	private fun getExtrasFromDeeplink(): Bundle? {
		val data = intent?.dataString ?: return null
		if (!isEncodeDeeplink(data)) {
			return null
		}
		val uri = data.toUri()
		return Bundle().apply {
			val raw = uri.getQueryParameter("raw")
			if (raw != null) {
				val bytes = try {
					raw.hexToByteArray()
				} catch (_: IllegalArgumentException) {
					toast(R.string.error_encoding_barcode)
					return null
				}
				putByteArray(CONTENT_RAW, bytes)
			} else {
				uri.getQueryParameter("content")?.let {
					putString(CONTENT_TEXT, it)
				}
			}
			uri.getQueryParameter("format")?.let {
				putString(FORMAT, it)
			}
			putBoolean(
				EXECUTE,
				uri.getQueryParameter("execute").let {
					it == "" || it?.toBoolean() == true
				}
			)
		}
	}

	companion object {
		private const val CONTENT_TEXT = "content_text"
		private const val CONTENT_RAW = "content_raw"
		private const val IMPORTED_BYTES = "imported_bytes"
		private const val PICKER_VISIBLE = "picker_visible"
		private const val FROM_PICKER = "from_picker"
		private const val TEMPLATE = "template"
		private const val TEMPLATE_VALUES = "template_values"
		private const val FORMAT = "format"
		private const val EXECUTE = "execute"
		private const val SECTION_HEX = "create_hex"
		private const val PREVIEW_DELAY = 150L
		private const val PICK_FILE_RESULT_CODE = 1
		private const val MAX_FILE_SIZE = 4096

		// The encoder isn't available in unit tests.
		@VisibleForTesting
		internal var encodePreview: (Barcode<*>, Int) -> Bitmap =
			{ barcode, size -> barcode.bitmap(size) }

		fun <T> newIntent(
			context: Context,
			content: T? = null,
			format: String? = null,
			execute: Boolean = false
		): Intent {
			val args = Bundle()
			content?.let {
				when (content) {
					is String -> args.putString(CONTENT_TEXT, content)
					is ByteArray -> args.putByteArray(CONTENT_RAW, content)
					else -> throw IllegalArgumentException(
						"content must be a String or a ByteArray"
					)
				}
				args.putBoolean(EXECUTE, execute)
			}
			format?.let { args.putString(FORMAT, it) }
			return Intent(context, EncodeActivity::class.java).apply {
				putExtras(args)
			}
		}
	}
}

private fun ContentTemplate.kind() = when (this) {
	ContentTemplate.TEXT -> ContentKind.TEXT
	ContentTemplate.WIFI -> ContentKind.WIFI
	ContentTemplate.CONTACT -> ContentKind.CONTACT
	ContentTemplate.EVENT -> ContentKind.EVENT
	ContentTemplate.EMAIL -> ContentKind.EMAIL
	ContentTemplate.PHONE -> ContentKind.PHONE
	ContentTemplate.SMS -> ContentKind.SMS
	ContentTemplate.LOCATION -> ContentKind.LOCATION
	ContentTemplate.EPC -> ContentKind.PAYMENT
}

private const val SEPARATE_EC_LEVELS = 1 shl 20

private fun BarcodeFormat.packEcLevel(packed: Int, level: Int): Int {
	val current = if (packed and SEPARATE_EC_LEVELS != 0) {
		packed
	} else {
		val micro = BarcodeFormat.MicroQRCode.unpackEcLevel(packed)
		val rectangular = BarcodeFormat.RMQRCode.unpackEcLevel(packed)
		SEPARATE_EC_LEVELS or (packed and 0xfff) or
				(micro shl BarcodeFormat.MicroQRCode.ecLevelShift()) or
				(rectangular shl BarcodeFormat.RMQRCode.ecLevelShift())
	}
	val s = ecLevelShift()
	return (level shl s) or (current and (15 shl s).inv())
}

private fun BarcodeFormat.unpackEcLevel(packed: Int): Int {
	val shift = if (packed and SEPARATE_EC_LEVELS == 0) {
		when (this) {
			BarcodeFormat.MicroQRCode -> 3
			BarcodeFormat.RMQRCode -> 2
			else -> ecLevelShift()
		}
	} else {
		ecLevelShift()
	}
	return (packed shr shift) and 15
}

private fun BarcodeFormat.ecLevelShift() = when (this) {
	BarcodeFormat.Aztec -> 0
	BarcodeFormat.QRCode -> 4
	BarcodeFormat.PDF417 -> 8
	BarcodeFormat.MicroQRCode -> 12
	BarcodeFormat.RMQRCode -> 16
	else -> throw IllegalArgumentException("$this does not have error levels")
}

private fun BarcodeFormat.canBeInverted() = when (this) {
	BarcodeFormat.Aztec,
	BarcodeFormat.DataMatrix,
	BarcodeFormat.QRCode,
	BarcodeFormat.MicroQRCode,
	BarcodeFormat.RMQRCode -> true

	else -> false
}

private fun BarcodeFormat.getErrorCorrectionLevel(position: Int) = when (this) {
	BarcodeFormat.Aztec -> position
	BarcodeFormat.QRCode,
	BarcodeFormat.MicroQRCode -> (position + 1) * 2

	BarcodeFormat.RMQRCode -> (position + 1) * 4
	BarcodeFormat.PDF417 -> position
	else -> 0
}.coerceIn(0, 8)

private fun Spinner.setEntries(
	entries: List<String>,
	@LayoutRes layoutResId: Int = R.layout.spinner_value
) {
	adapter = ArrayAdapter(context, layoutResId, entries).apply {
		setDropDownViewResource(
			android.R.layout.simple_spinner_dropdown_item
		)
	}
}

private class FileTooLargeException : IOException()

private fun InputStream.readBytesMax(max: Int): ByteArray {
	var offset = 0
	val result = ByteArray(max)
	while (offset < max) {
		val read = read(result, offset, max - offset)
		if (read < 0) {
			break
		}
		offset += read
	}
	if (offset == max && read() != -1) {
		throw FileTooLargeException()
	}
	return result.copyOf(offset)
}
