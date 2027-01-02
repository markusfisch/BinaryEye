package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.StyleSpan
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.TextViewCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.wifi.ADD_WIFI_NETWORK_REQUEST
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.hasLocationPermission
import de.markusfisch.android.binaryeye.app.hasWritePermission
import de.markusfisch.android.binaryeye.content.ParsedData
import de.markusfisch.android.binaryeye.content.SealStatus
import de.markusfisch.android.binaryeye.content.UrlCheck
import de.markusfisch.android.binaryeye.content.UrlWarning
import de.markusfisch.android.binaryeye.content.contentKind
import de.markusfisch.android.binaryeye.content.copyToClipboard
import de.markusfisch.android.binaryeye.content.name
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.io.askForFileName
import de.markusfisch.android.binaryeye.io.toSaveResult
import de.markusfisch.android.binaryeye.io.writeExternalFile
import de.markusfisch.android.binaryeye.keys.MasterListUpdate
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.search.search
import de.markusfisch.android.binaryeye.view.showSealStatus
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import de.markusfisch.android.binaryeye.content.ParsedField as Field

// Shows the content of a barcode and what can be done with it.
abstract class ContentActivity : AbstractBaseActivity() {
	protected lateinit var format: String
	protected var action = ActionRegistry.DEFAULT_ACTION
	protected var closeAutomatically = false
	private var isAddingCertificate = false
	private var isLoadingMasterList = false
	private var masterListUpdate: MasterListUpdate? = null

	private val parentJob = Job()
	protected val scope: CoroutineScope = CoroutineScope(
		Dispatchers.Main + parentJob
	)
	protected val dp: Float
		get() = resources.displayMetrics.density

	private var actionExecuted = false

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

	override fun onPause() {
		super.onPause()
		if (actionExecuted) {
			maybeFinish()
		}
	}

	override fun onDestroy() {
		super.onDestroy()
		parentJob.cancel()
	}

	protected fun actionTitleResId(isBinary: Boolean) = if (isBinary) {
		R.string.save_in_downloads
	} else {
		action.titleResId
	}

	protected fun actionIconResId(isBinary: Boolean) = if (isBinary) {
		R.drawable.ic_action_save
	} else {
		action.iconResId
	}

	// Shows the name of the content, or its kind if it has none.
	protected fun View.showHeading(data: ParsedData, text: String) {
		val kind = contentKind(data.type, action, text, format)
		val title = getString(kind.titleResId)
		val formatName = format.prettifyFormatName()
		val name = data.name()?.takeIf { it.isNotBlank() }
		findViewById<ImageView>(R.id.kind_icon).setImageResource(kind.iconResId)
		findViewById<TextView>(R.id.heading).text = name ?: title
		findViewById<TextView>(R.id.kind).text = if (name == null) {
			formatName
		} else {
			getString(R.string.scan_meta_data, title, formatName)
		}
	}

	protected fun describeWarnings(check: UrlCheck): CharSequence {
		val title = getString(R.string.url_warning_title)
		return SpannableStringBuilder(title).apply {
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

	// Shows the same content again, because there are new certificates.
	protected abstract fun refresh()

	protected fun View.showSealStatus(status: SealStatus?) {
		val isNeeded = status?.needsMasterList == true
		if (isNeeded && masterListUpdate == null) {
			loadMasterList()
		}
		showSealStatus(
			status,
			when {
				!isNeeded -> null
				isLoadingMasterList -> R.string.master_list_loading
				else -> masterListUpdate?.messageResId
			},
			if (isLoadingMasterList) null else ::retryMasterList
		) {
			// The seal needs to be checked again afterwards.
			isAddingCertificate = true
			startActivity(
				KeysActivity.newIntent(
					this@ContentActivity,
					status?.signer?.encoded,
					add = true
				)
			)
		}
	}

	private fun retryMasterList() {
		masterListUpdate = null
		refresh()
	}

	// Only once, and then only if the user wants to try it again.
	private fun loadMasterList() {
		if (isLoadingMasterList) {
			return
		}
		isLoadingMasterList = true
		scope.launch {
			masterListUpdate = withContext(Dispatchers.IO) {
				MasterLists(this@ContentActivity).update()
			}
			isLoadingMasterList = false
			refresh()
		}
	}

	override fun onRestart() {
		super.onRestart()
		if (isAddingCertificate) {
			isAddingCertificate = false
			refresh()
		}
	}

	protected fun LinearLayout.addFields(
		items: List<Field>,
		dimmed: Boolean = false
	) {
		val ctx = context
		val spaceBetween = (16f * dp).roundToInt()
		for (item in items) {
			val text = item.value
			if (text.isNullOrBlank()) {
				continue
			}
			val link = item.link
			var isHidden = item.isSecret
			val valueView = TextView(ctx)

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
					if (isHidden) {
						isHidden = false
						valueView.text = text
					} else if (link == null) {
						copyToClipboard(text.toString(), item.isSecret)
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

			valueView.apply {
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
				this.text = if (isHidden) {
					getString(R.string.tap_to_show)
				} else {
					text
				}
			}

			val alpha = if (dimmed) 0.5f else 1f
			keyView.alpha = alpha
			valueView.alpha = alpha

			rowView.addView(keyView)
			rowView.addView(valueView)
			addView(rowView)
		}
	}

	protected fun copyToClipboard(text: String, isSensitive: Boolean = false) {
		(this as android.content.Context).copyToClipboard(text, isSensitive)
		// There's a clipboard popup from Android 13 on.
		if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
			toast(R.string.copied_to_clipboard)
		}
	}

	protected fun maybeFinish() {
		if (closeAutomatically) {
			finish()
		}
	}

	protected fun executeAction(str: String) {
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
				this@ContentActivity,
				str.toByteArray(),
				format
			)
		}
	}

	// Always asks where to search, because the default is for the action.
	protected fun searchContent(str: String) {
		if (str.isEmpty()) {
			return
		}
		scope.launch {
			actionExecuted = search(str, format)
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

	protected fun askForFileNameAndSave(raw: ByteArray) {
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
		private const val OPEN_DOCUMENT = 1
		private const val SCHEME_FILE = "file://"
	}
}

// A key is either a string resource or text.
internal fun TextView.setKey(key: Any) {
	when (key) {
		is Int -> setText(key)
		else -> text = key.toString()
	}
}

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

private fun String.localDirName(): String? = when {
	endsWith("/") -> this
	else -> File(this).parentFile?.absolutePath
}?.replaceFirst(Regex("^/storage/emulated/0/"), "")
	?.replaceFirst(Regex("^/sdcard/"), "")
	?.trim('/')
