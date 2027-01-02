package de.markusfisch.android.binaryeye.activity

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import de.markusfisch.android.binaryeye.app.expandAtOnce
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.ReplayScans
import de.markusfisch.android.binaryeye.content.checkUrl
import de.markusfisch.android.binaryeye.content.parseData
import de.markusfisch.android.binaryeye.content.shareText
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.database.contentBytes
import de.markusfisch.android.binaryeye.database.toScan
import de.markusfisch.android.binaryeye.os.showWhenLocked

// A summary of the scan above the screen that scanned it. Takes the
// intent of DecodeActivity, which has all the details.
class ResultSheetActivity : ContentActivity() {
	private var dialog: BottomSheetDialog? = null
	private var showsDetails = false
	private lateinit var scan: Scan
	private lateinit var sheetView: View

	// Dialogs do not have a parent view.
	@SuppressLint("InflateParams")
	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		if (intent.getBooleanExtra(DecodeActivity.SHOW_WHEN_LOCKED, false)) {
			showWhenLocked()
		}
		closeAutomatically = prefs.closeAutomatically
		scan = intent.getBundleExtra(DecodeActivity.SCAN_BUNDLE)?.toScan()
			?: throw IllegalArgumentException("ResultSheetActivity needs a Scan")

		dialog = BottomSheetDialog(this).apply {
			sheetView = layoutInflater.inflate(R.layout.sheet_result, null)
			sheetView.showScan(scan)
			setContentView(sheetView)
			expandAtOnce()
			setOnDismissListener { finish() }
			show()
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		dialog?.apply {
			setOnDismissListener(null)
			dismiss()
		}
		if (isFinishing && !showsDetails) {
			ReplayScans.remove(
				intent.getStringExtra(DecodeActivity.SEQUENCE_SCANS)
			)
		}
	}

	override fun refresh() = sheetView.showScan(scan)

	private fun View.showScan(scan: Scan) {
		val text = scan.text
		val isBinary = text.isEmpty()
		val raw = scan.raw ?: text.toByteArray()
		val bytes = contentBytes(text, raw)
		format = scan.format.name
		action = ActionRegistry.getAction(bytes, format)

		val parsedData = parseData(context, text, raw, format, action)
		val check = if (isBinary) null else checkUrl(text)
		val host = check?.host.takeIf { parsedData.type == ParsedContentType.URL }
		val textOrHex = if (isBinary) raw.toHexString() else text

		showHeading(parsedData, text)
		findViewById<View>(R.id.seal_status).showSealStatus(parsedData.sealStatus)
		if (check != null && check.warnings.isNotEmpty()) {
			findViewById<TextView>(R.id.url_warning).apply {
				this.text = describeWarnings(check)
				visibility = View.VISIBLE
			}
		}

		// The parts of a URL are less clear than the URL itself.
		val fields = if (host == null) {
			parsedData.fields.filterNot { it.value.isNullOrBlank() }
		} else {
			emptyList()
		}
		val contentView = findViewById<TextView>(R.id.content)
		if (fields.isEmpty()) {
			contentView.text = textOrHex.emphasize(host)
		} else {
			contentView.visibility = View.GONE
			findViewById<LinearLayout>(R.id.data).apply {
				removeAllViews()
				addFields(fields)
			}
		}

		findViewById<MaterialButton>(R.id.open).apply {
			setText(actionTitleResId(isBinary))
			setIconResource(actionIconResId(isBinary))
			setOnClickListener {
				if (isBinary) {
					askForFileNameAndSave(raw)
				} else {
					executeAction(text)
				}
			}
		}
		findViewById<View>(R.id.copy).setOnClickListener {
			copyToClipboard(textOrHex)
			maybeFinish()
		}
		findViewById<View>(R.id.share).apply {
			isVisible = isBinary || action !is ShareAction
			setOnClickListener {
				shareText(textOrHex)
				maybeFinish()
			}
		}
		findViewById<View>(R.id.details).setOnClickListener {
			showsDetails = true
			startActivity(
				Intent(intent).setClass(
					this@ResultSheetActivity,
					DecodeActivity::class.java
				)
			)
			finish()
		}
	}
}

// The host is what tells where a link leads to.
private fun String.emphasize(host: String?): CharSequence {
	host ?: return this
	// The user info may contain the host as well, so search the last
	// occurrence within the authority.
	val end = indexOfAny(charArrayOf('/', '\\', '?', '#'), indexOf("://") + 3)
		.takeIf { it > -1 } ?: length
	val start = substring(0, end).lastIndexOf(host, ignoreCase = true)
	if (start < 0) {
		return this
	}
	return SpannableString(this).apply {
		setSpan(
			StyleSpan(Typeface.BOLD),
			start,
			start + host.length,
			Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
		)
	}
}
