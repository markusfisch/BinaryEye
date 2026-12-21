package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.net.toUri
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.toFormatDescriptionResId
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.content.TemplateResult
import de.markusfisch.android.binaryeye.content.readLocationForForm
import de.markusfisch.android.binaryeye.content.readVCardForForm
import de.markusfisch.android.binaryeye.net.isEncodeDeeplink
import de.markusfisch.android.binaryeye.text.toTextOrNull
import de.markusfisch.android.binaryeye.text.unescape
import de.markusfisch.android.binaryeye.view.hideSoftKeyboard
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.binaryeye.widget.TemplateForm
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.binaryeye.zxingcpp.toBarcodeFormatOrNull
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream

class EncodeActivity : AbstractBaseActivity() {
	private lateinit var templateView: Spinner
	private lateinit var templateFormView: LinearLayout
	private lateinit var textInputView: View
	private lateinit var formatView: Spinner
	private lateinit var formatDescriptionView: TextView
	private lateinit var ecLabel: TextView
	private lateinit var ecSpinner: Spinner
	private lateinit var colorsLabel: TextView
	private lateinit var colorsSpinner: Spinner
	private lateinit var addQuietZoneSwitch: SwitchCompat
	private lateinit var contentView: EditText
	private lateinit var unescapeCheckBox: CheckBox
	private lateinit var hexView: HexEditorView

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

	// The formats the user can pick for the current template.
	private var formats: List<BarcodeFormat> = writeableFormats
	private val selectedFormat: BarcodeFormat
		get() = formats[formatView.selectedItemPosition]

	private var bytes: ByteArray? = null
	private var bytesFromFile = false
	private var fileImport: Job? = null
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
						val imported = withContext(Dispatchers.IO) {
							try {
								contentResolver.openInputStream(uri)?.use {
									it.readBytesMax(4096)
								}
							} catch (_: IOException) {
								null
							} catch (_: SecurityException) {
								null
							}
						}
						fileImport = null
						if (imported == null) {
							toast(R.string.error_no_content)
						} else {
							setEncodeByteArray(imported, fromFile = true)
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

		templateView = findViewById(R.id.template)
		templateFormView = findViewById(R.id.template_form)
		textInputView = findViewById(R.id.text_input)
		templateView.adapter = ArrayAdapter(
			this,
			android.R.layout.simple_spinner_item,
			ContentTemplate.entries.map { getString(it.titleResId) }
		).apply {
			setDropDownViewResource(
				android.R.layout.simple_spinner_dropdown_item
			)
		}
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
					ecSpinner.setEntries(arrayId)
					val idx = format.unpackEcLevel(
						prefs.indexOfLastSelectedEcLevel
					)
					if (idx < ecSpinner.adapter.count) {
						ecSpinner.setSelection(idx)
					}
					true
				} else {
					false
				}.setVisibilityFor(ecLabel, ecSpinner)
				format.canBeInverted().setVisibilityFor(
					colorsLabel, colorsSpinner
				)
			}

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}

		ecLabel = findViewById(R.id.error_correction_label)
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
			}

			override fun onNothingSelected(parentView: AdapterView<*>?) {}
		}

		colorsLabel = findViewById(R.id.colors_label)
		colorsSpinner = findViewById(R.id.colors)
		addQuietZoneSwitch = findViewById(R.id.add_quiet_zone)
		addQuietZoneSwitch.isChecked = prefs.addQuietZone

		contentView = findViewById<EditText>(R.id.content).apply {
			doAfterTextChanged {
				fileImport?.cancel()
				invalidateOptionsMenu()
				if (!syncing) {
					updateHexFromText()
				}
			}
		}
		unescapeCheckBox = findViewById(R.id.unescape)
		unescapeCheckBox.isChecked = prefs.expandEscapeSequences
		unescapeCheckBox.setOnCheckedChangeListener { _, _ ->
			if (!syncing) {
				updateHexFromText()
			}
		}
		hexView = findViewById(R.id.hex)
		hexView.onBytesChanged = { onHexChanged(it) }
		if (!prefs.showHexDump) {
			findViewById<View>(R.id.hex_label).visibility = View.GONE
			findViewById<View>(R.id.hex_scroll).visibility = View.GONE
		}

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

		findViewById<View>(R.id.encode).setOnClickListener {
			it.context.encode()
		}

		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		findViewById<View>(R.id.scroll_view).setPaddingFromWindowInsets()
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		applyIntent(true)
	}

	override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
		inflater.inflate(R.menu.fragment_encode, menu)
		menu.findItem(R.id.edit_as_text).isVisible =
			template != ContentTemplate.TEXT
		menu.findItem(R.id.edit_as_form).isVisible =
			template == ContentTemplate.TEXT && bytes == null &&
					contentView.text.let {
						it.trimStart().startsWith("BEGIN:VCARD", true) ||
								readLocationForForm(it.toString()) != null
					}
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		return when (item.itemId) {
			R.id.edit_as_text -> {
				editAsText()
				true
			}

			R.id.edit_as_form -> {
				editAsForm()
				true
			}

			R.id.pick_file -> {
				startActivityForResult(
					Intent.createChooser(
						Intent(Intent.ACTION_GET_CONTENT).apply {
							type = "*/*"
						},
						getString(R.string.pick_file)
					),
					PICK_FILE_RESULT_CODE
				)
				true
			}

			else -> super.onOptionsItemSelected(item)
		}
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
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
			formatView.post {
				// An imported profile may hold any index.
				writeableFormats.getOrNull(
					prefs.indexOfLastSelectedFormat
				)?.takeIf { it in formats }?.let(::selectFormat)
			}
		}

		if (complete &&
			args?.getBoolean(EXECUTE, false) == true
		) {
			contentView.post {
				val content = contentView.context.getContent() ?: return@post
				startActivity(newBarcodeIntent(content))
				finish()
			}
		}
	}

	private fun Context.encode() {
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
		invalidateOptionsMenu()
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
			return
		}
		hideSoftKeyboard(contentView)
		templateForm = TemplateForm(templateFormView, newTemplate, savedValues)
		templateFormView.visibility = View.VISIBLE
		textInputView.visibility = View.GONE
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
		formatView.adapter = ArrayAdapter(
			this,
			android.R.layout.simple_spinner_item,
			formats.map { it.name.prettifyFormatName() }
		).apply {
			setDropDownViewResource(
				android.R.layout.simple_spinner_dropdown_item
			)
		}
	}

	private fun selectFormat(format: BarcodeFormat) {
		formatView.setSelection(formats.indexOf(format))
	}

	private fun newBarcodeIntent(content: Any): Intent {
		val format = selectedFormat
		return BarcodeActivity.newIntent(
			this,
			content,
			format,
			format.getErrorCorrectionLevel(ecSpinner.selectedItemPosition),
			addQuietZoneSwitch.isChecked,
			if (format.canBeInverted()) {
				colorsSpinner.selectedItemPosition
			} else 0
		)
	}

	private fun Context.getContent(): Any? {
		templateForm?.let { form ->
			return when (val result = form.build()) {
				is TemplateResult.Content -> result.text
				is TemplateResult.Invalid -> {
					form.showError(result)
					null
				}
			}
		}
		// Don't use the last complete bytes while the hex dump shows others.
		if (!hexView.isComplete) {
			toast(R.string.error_incomplete_byte)
			return null
		}
		if (bytes != null) {
			return bytes
		}
		val text = contentView.text.toString()
		if (text.isEmpty()) {
			toast(R.string.error_no_content)
			return null
		}
		return try {
			contentOfText(text)
		} catch (e: IllegalArgumentException) {
			toast(e.message ?: "Invalid escape sequence")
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

	// Bytes from the hex editor become text if they are text, or
	// binary content otherwise.
	private fun onHexChanged(newBytes: ByteArray) {
		val text = newBytes.toTextOrNull()
		syncing = true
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
			// Like an imported file, so the bytes survive recreation.
			setEncodeByteArray(newBytes, fromFile = true)
		}
		syncing = false
	}

	private fun setEncodeByteArray(content: ByteArray, fromFile: Boolean = false) {
		setTemplate(ContentTemplate.TEXT)
		bytes = content
		bytesFromFile = fromFile
		contentView.text = null
		contentView.hint = getString(R.string.binary_data)
		contentView.isEnabled = false
		unescapeCheckBox.isEnabled = false
		hexView.setBytes(content)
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
		private const val TEMPLATE = "template"
		private const val TEMPLATE_VALUES = "template_values"
		private const val FORMAT = "format"
		private const val EXECUTE = "execute"
		private const val PICK_FILE_RESULT_CODE = 1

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

private fun Boolean.setVisibilityFor(vararg views: View) {
	val visibility = if (this) View.VISIBLE else View.GONE
	for (view in views) {
		view.visibility = visibility
	}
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

private fun Spinner.setEntries(resId: Int) = ArrayAdapter.createFromResource(
	this.context,
	resId,
	android.R.layout.simple_spinner_item
).also { aa ->
	aa.setDropDownViewResource(
		android.R.layout.simple_spinner_dropdown_item
	)
	adapter = aa
}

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
		throw IOException("File exceeds the barcode import limit")
	}
	return result.copyOf(offset)
}
