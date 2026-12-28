package de.markusfisch.android.binaryeye.activity

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.children
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.hasWritePermission
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.showActionSheet
import de.markusfisch.android.binaryeye.content.Barcode
import de.markusfisch.android.binaryeye.content.BarcodeColors
import de.markusfisch.android.binaryeye.content.BitMatrixBarcode
import de.markusfisch.android.binaryeye.content.ContentBarcode
import de.markusfisch.android.binaryeye.content.copyToClipboard
import de.markusfisch.android.binaryeye.content.shareFile
import de.markusfisch.android.binaryeye.content.shareText
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.graphics.fixTransparency
import de.markusfisch.android.binaryeye.io.addSuffixIfNotGiven
import de.markusfisch.android.binaryeye.io.toSaveResult
import de.markusfisch.android.binaryeye.io.writeExternalFile
import de.markusfisch.android.binaryeye.net.createEncodeDeeplink
import de.markusfisch.android.binaryeye.os.getScreenBrightness
import de.markusfisch.android.binaryeye.os.setScreenBrightness
import de.markusfisch.android.binaryeye.view.doOnApplyWindowInsets
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.widget.ConfinedScalingImageView
import de.markusfisch.android.binaryeye.widget.ToolbarFadeView
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.binaryeye.zxingcpp.readOrNull
import de.markusfisch.android.zxingcpp.ZxingCpp
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

class BarcodeActivity : AbstractBaseActivity() {
	private enum class FileType {
		PNG, JPG, SVG, TXT
	}

	private val parentJob = Job()
	private val scope = CoroutineScope(Dispatchers.IO + parentJob)

	private lateinit var imageView: ConfinedScalingImageView
	private lateinit var barcode: Barcode<*>

	private var contentView: View? = null
	private var brightenScreenButton: View? = null
	private var addedToHistory = false
	private var currentBrightness = -1f
	private var initialScale = 0f

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_barcode)
		contentView = findViewById(android.R.id.content)

		// Make `imageView` available for `onPause()`.
		imageView = findViewById(R.id.barcode)

		val bitmap: Bitmap
		try {
			barcode = intent?.extras?.toBarcode() ?: throw IllegalArgumentException(
				"Illegal arguments"
			)
			// Catch exceptions from encoding.
			bitmap = barcode.bitmap()
		} catch (e: Exception) {
			var message = e.message
			if (message.isNullOrEmpty()) {
				message = getString(R.string.error_encoding_barcode)
			}
			toast(message)
			finish()
			return
		}

		title = barcode.format.name.prettifyFormatName()
		// The background may have the color of a transparent barcode.
		imageView.setImageBitmap(bitmap.fixTransparency())
		imageView.runAfterLayout = {
			imageView.restoreScale(prefs.previewScale)
			initialScale = imageView.getScale()

			imageView.minWidth = min(
				imageView.minWidth / 2f,
				max(bitmap.width, bitmap.height).toFloat()
			)
		}

		initActions()

		findViewById<ToolbarFadeView>(R.id.toolbar_fade).fadeHeight =
			resources.getDimensionPixelSize(R.dimen.barcode_toolbar_fade)
		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		imageView.doOnApplyWindowInsets { _, insets, _ ->
			// Center the barcode above the actions.
			insets.bottom += resources.getDimensionPixelSize(
				R.dimen.barcode_clearance
			)
			imageView.insets.set(insets)
		}
	}

	private fun Bundle.toBarcode(): Barcode<*> {
		val content =
			getString(CONTENT_TEXT) ?: getByteArray(CONTENT_RAW) ?: throw IllegalArgumentException(
				"content cannot be null"
			)
		val barcodeFormat = BarcodeFormat.valueOf(
			getString(FORMAT) ?: throw IllegalArgumentException(
				"format cannot be null"
			)
		)
		val colors = BarcodeColors.entries[getInt(COLORS)]
		val data = getByteArray(BIT_MATRIX_DATA)
		return if (data != null) {
			BitMatrixBarcode(
				ZxingCpp.BitMatrix(
					getInt(BIT_MATRIX_WIDTH),
					getInt(BIT_MATRIX_HEIGHT),
					data
				),
				content,
				barcodeFormat,
				colors
			)
		} else {
			ContentBarcode(
				content,
				barcodeFormat,
				getInt(EC_LEVEL),
				getBoolean(ADD_QUIET_ZONE),
				colors
			)
		}
	}

	override fun onResume() {
		super.onResume()
		if (prefs.brightenScreen) {
			// Post to make sure the screen is shown.
			contentView?.postDelayed({
				brightenScreen()
			}, 500)
		}
	}

	override fun onPause() {
		super.onPause()
		if (currentBrightness > -1f) {
			restoreScreenBrightness()
		}
		// Keep the saved scale unless it was changed here because the
		// initial scale may just be what fits this barcode and screen.
		val scale = imageView.getScale()
		if (scale != initialScale && imageView.isInBounds()) {
			prefs.previewScale = scale
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		parentJob.cancel()
	}

	private fun initActions() {
		fun onClick(id: Int, action: () -> Unit) = findViewById<View>(id).apply {
			setOnClickListener { action() }
		}
		onClick(R.id.copy_to_clipboard) { copyToClipboard(barcode.text()) }
		onClick(R.id.export_to_file, ::export)
		brightenScreenButton = onClick(R.id.brighten_screen, ::toggleBrightness)
		onClick(R.id.action_more, ::showMore)
		onClick(R.id.share) {
			pickFileType(R.string.share_as) { shareAs(it) }
		}
	}

	private fun export() = pickFileType(R.string.export_as) { fileType ->
		when (fileType) {
			FileType.PNG,
			FileType.JPG -> askForSize { size ->
				askForFileNameAndSave(fileType, size)
			}

			else -> askForFileNameAndSave(fileType, 0)
		}
	}

	private fun toggleBrightness() {
		prefs.brightenScreen = if (currentBrightness > -1f) {
			restoreScreenBrightness()
			false
		} else {
			brightenScreen()
			true
		}
	}

	private fun showMore() {
		val menu = PopupMenu(this, imageView).menu
		menuInflater.inflate(R.menu.barcode_actions, menu)
		val items = menu.children.filterNot {
			it.itemId == R.id.add_to_history && addedToHistory
		}.toList()
		showActionSheet(items) { item ->
			when (item.itemId) {
				R.id.add_to_history -> addToHistory()
				R.id.copy_as_deeplink -> copyToClipboard(deeplinkToCopy())
			}
		}
	}

	private fun copyToClipboard(text: String, isSensitive: Boolean = false) {
		(this as android.content.Context).copyToClipboard(text, isSensitive)
		toast(R.string.copied_to_clipboard)
	}

	private fun deeplinkToCopy() = when (val content = barcode.content) {
		is ByteArray -> createEncodeDeeplink(barcode.format.name, content)
		else -> createEncodeDeeplink(barcode.format.name, barcode.textOrHex())
	}

	private fun Context.pickFileType(
		title: Int,
		action: (FileType) -> Unit
	) {
		val fileTypes = FileType.entries.toTypedArray()
		MaterialAlertDialogBuilder(this)
			.setTitle(title)
			.setItems(fileTypes.map { it.name }.toTypedArray()) { _, which ->
				action(fileTypes[which])
			}
			.show()
	}

	// Dialogs do not have a parent view.
	@SuppressLint("InflateParams")
	private fun askForFileNameAndSave(fileType: FileType, bitmapSize: Int) {
		// Write permission is only required before Android Q.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
			!hasWritePermission {
				askForFileNameAndSave(fileType, bitmapSize)
			}
		) {
			return
		}
		val view = layoutInflater.inflate(R.layout.dialog_save_file, null)
		val editText = view.findViewById<EditText>(R.id.file_name)
		editText.setText(
			encodeFileName("${barcode.format}_${barcode.content}")
		)
		MaterialAlertDialogBuilder(this)
			.setView(view)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				val fileName = editText.text.toString()
				when (fileType) {
					FileType.PNG -> saveAs(
						addSuffixIfNotGiven(fileName, ".png"),
						MIME_PNG
					) {
						barcode.bitmap(bitmapSize).saveAsPng(it)
					}

					FileType.JPG -> saveAs(
						addSuffixIfNotGiven(fileName, ".jpg"),
						MIME_JPG
					) {
						barcode.bitmap(bitmapSize).saveAsJpg(it)
					}

					FileType.SVG -> saveAs(
						addSuffixIfNotGiven(fileName, ".svg"),
						MIME_SVG
					) {
						it.write(barcode.svg().toByteArray())
					}

					FileType.TXT -> saveAs(
						addSuffixIfNotGiven(fileName, ".txt"),
						MIME_TXT
					) {
						it.write(barcode.text().toByteArray())
					}
				}
			}
			.setNegativeButton(android.R.string.cancel) { _, _ ->
			}
			.show()
	}

	// Dialogs do not have a parent view.
	@SuppressLint("InflateParams")
	private fun askForSize(write: (size: Int) -> Unit) {
		val view = layoutInflater.inflate(R.layout.dialog_size, null)
		val sizeView = view.findViewById<TextView>(R.id.size_display)
		val sizeBarView = view.findViewById<SeekBar>(R.id.size_bar)
		sizeBarView.initSizeBar(sizeView)
		MaterialAlertDialogBuilder(this)
			.setView(view)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				write(getSize(sizeBarView.progress))
			}
			.setNegativeButton(android.R.string.cancel) { _, _ ->
			}
			.show()
	}

	private fun SeekBar.initSizeBar(sizeView: TextView) {
		sizeView.updateSize(progress)
		setOnSeekBarChangeListener(
			object : SeekBar.OnSeekBarChangeListener {
				override fun onProgressChanged(
					seekBar: SeekBar,
					progressValue: Int,
					fromUser: Boolean
				) {
					sizeView.updateSize(progressValue)
				}

				override fun onStartTrackingTouch(seekBar: SeekBar) {}

				override fun onStopTrackingTouch(seekBar: SeekBar) {}
			}
		)
	}

	private fun TextView.updateSize(power: Int) {
		val size = getSize(power)
		text = if (size > 0) {
			getString(R.string.size_width_by_height, size, size)
		} else {
			getString(R.string.size_no_magnification)
		}
	}

	private fun saveAs(
		fileName: String,
		mimeType: String,
		write: (outputStream: OutputStream) -> Unit
	) {
		scope.launch(Dispatchers.IO) {
			val message = writeExternalFile(
				fileName, mimeType, write
			).toSaveResult()
			withContext(Dispatchers.Main) {
				toast(message)
			}
		}
	}

	private fun addToHistory() {
		val bitmap = barcode.bitmap()
		val format = barcode.format
		scope.launch {
			val result = readAndAddToHistory(bitmap, format)
			withContext(Dispatchers.Main) {
				when (result) {
					AddToHistoryResult.ADDED -> {
						addedToHistory = true
						toast(R.string.added_to_history)
					}

					AddToHistoryResult.NOT_FOUND -> toast(R.string.no_barcode_found)
					AddToHistoryResult.IGNORED -> toast(R.string.excluded_from_history)
				}
			}
		}
	}

	private fun Context.shareAs(fileType: FileType) {
		when (fileType) {
			FileType.PNG -> askForSize {
				share(barcode.bitmap(it), MIME_PNG, "png")
			}

			FileType.JPG -> askForSize {
				share(barcode.bitmap(it), MIME_JPG, "jpg")
			}

			FileType.SVG -> shareText(barcode.svg(), MIME_SVG)
			FileType.TXT -> shareText(barcode.text())
		}
	}

	private fun Context.share(bitmap: Bitmap, mimeType: String, ext: String) {
		scope.launch(Dispatchers.IO) {
			// One file per type on purpose. Sharing another image
			// replaces it. That only matters if the receiving app reads
			// the first one after that, which is very unlikely.
			val file = File(
				externalCacheDir,
				"shared_barcode.$ext"
			)
			val success = try {
				FileOutputStream(file).use {
					when (mimeType) {
						MIME_PNG -> bitmap.saveAsPng(it)
						MIME_JPG -> bitmap.saveAsJpg(it)
						else -> throw IllegalArgumentException(
							"Invalid mime type"
						)
					}
				}
				true
			} catch (_: IOException) {
				false
			}
			withContext(Dispatchers.Main) {
				if (success) {
					shareFile(file, mimeType)
				} else {
					toast(R.string.error_saving_file)
				}
			}
		}
	}

	private fun brightenScreen() {
		if (isFinishing || isDestroyed) {
			return
		}
		currentBrightness = getScreenBrightness()
		setScreenBrightness(1f)
		brightenScreenButton?.isSelected = true
	}

	private fun restoreScreenBrightness() {
		if (currentBrightness > -1f) {
			setScreenBrightness(currentBrightness)
			currentBrightness = -1f
			brightenScreenButton?.isSelected = false
		}
	}

	companion object {
		private const val BIT_MATRIX_WIDTH = "bit_matrix_width"
		private const val BIT_MATRIX_HEIGHT = "bit_matrix_height"
		private const val BIT_MATRIX_DATA = "bit_matrix_data"
		private const val CONTENT_TEXT = "content_text"
		private const val CONTENT_RAW = "content_raw"
		private const val FORMAT = "format"
		private const val EC_LEVEL = "ec_level"
		private const val ADD_QUIET_ZONE = "add_quiet_zone"
		private const val COLORS = "colors"
		private const val MIME_PNG = "image/png"
		private const val MIME_JPG = "image/jpeg"
		private const val MIME_SVG = "image/svg+xml"
		private const val MIME_TXT = "text/plain"

		fun newIntent(
			context: Context,
			barcode: Barcode<*>,
			colors: Int = 0
		): Intent {
			val args = Bundle()
			when (barcode) {
				is ContentBarcode -> args.putEcLevelQuietZone(
					barcode.ecLevel,
					barcode.addQuietZone
				)

				is BitMatrixBarcode -> {
					args.putInt(BIT_MATRIX_WIDTH, barcode.bitMatrix.width)
					args.putInt(BIT_MATRIX_HEIGHT, barcode.bitMatrix.height)
					args.putByteArray(BIT_MATRIX_DATA, barcode.bitMatrix.data)
				}
			}
			args.putContentFormatColors(
				barcode.content,
				barcode.format,
				colors
			)
			return Intent(context, BarcodeActivity::class.java).apply {
				putExtras(args)
			}
		}

		fun <T> newIntent(
			context: Context,
			content: T,
			format: BarcodeFormat,
			ecLevel: Int = -1,
			addQuietZone: Boolean = false,
			colors: Int = 0
		): Intent {
			val args = Bundle()
			args.putContentFormatColors(content, format, colors)
			args.putEcLevelQuietZone(ecLevel, addQuietZone)
			return Intent(context, BarcodeActivity::class.java).apply {
				putExtras(args)
			}
		}

		private fun <T> Bundle.putContentFormatColors(
			content: T,
			format: BarcodeFormat,
			colors: Int
		) {
			when (content) {
				is String -> {
					putString(CONTENT_TEXT, content)
				}

				is ByteArray -> {
					putByteArray(CONTENT_RAW, content)
				}

				else -> {
					throw IllegalArgumentException(
						"content must be a String of a ByteArray"
					)
				}
			}
			putString(FORMAT, format.name)
			putInt(COLORS, colors)
		}

		private fun Bundle.putEcLevelQuietZone(
			ecLevel: Int,
			addQuietZone: Boolean
		) {
			putInt(EC_LEVEL, ecLevel)
			putBoolean(ADD_QUIET_ZONE, addQuietZone)
		}
	}
}

internal fun ConfinedScalingImageView.restoreScale(scale: Float) {
	val width = drawable.intrinsicWidth.toFloat()
	val height = drawable.intrinsicHeight.toFloat()
	// A larger scale would exceed the bounds. The image fits them already.
	val fit = min(bounds.width() / width, bounds.height() / height)
	if (scale > 0f && scale < fit) {
		setScale(scale, width / 2f, height / 2f)
	}
}

private fun ImageView.setScale(scale: Float, x: Float, y: Float) {
	imageMatrix = Matrix().apply {
		setTranslate(-x, -y)
		postScale(scale, scale)
		postTranslate(x, y)
	}
}

private fun ImageView.getScale(): Float {
	val values = FloatArray(9)
	imageMatrix.getValues(values)
	return values[Matrix.MSCALE_X]
}

private fun Bitmap.saveAsPng(outputStream: OutputStream, quality: Int = 90) =
	compress(Bitmap.CompressFormat.PNG, quality, outputStream)

private fun Bitmap.saveAsJpg(outputStream: OutputStream, quality: Int = 90) =
	compress(Bitmap.CompressFormat.JPEG, quality, outputStream)

private val fileNameCharacters = "[^A-Za-z0-9]".toRegex()
private fun encodeFileName(name: String): String = fileNameCharacters
	.replace(name, "_")
	.take(16)
	.trim('_')
	.lowercase(Locale.getDefault())

private fun getSize(step: Int) = when (step) {
	0 -> 0
	else -> 128 shl (step - 1)
}

private enum class AddToHistoryResult { ADDED, IGNORED, NOT_FOUND }

private fun readAndAddToHistory(
	bitmap: Bitmap,
	format: BarcodeFormat
): AddToHistoryResult {
	val result = readOrNull {
		ZxingCpp.readBitmap(
			bitmap,
			0, 0,
			bitmap.width, bitmap.height,
			0,
			ZxingCpp.ReaderOptions(
				tryHarder = true,
				tryRotate = true,
				tryInvert = true,
				tryDownscale = true,
				maxNumberOfSymbols = 1,
				formats = setOf(format)
			)
		)
	}?.firstOrNull() ?: return AddToHistoryResult.NOT_FOUND
	val scan = result.toScan()
	if (prefs.shouldIgnoreHistoryContent(scan.text, scan.format.name)) {
		return AddToHistoryResult.IGNORED
	}
	db.insertScan(scan)
	return AddToHistoryResult.ADDED
}
