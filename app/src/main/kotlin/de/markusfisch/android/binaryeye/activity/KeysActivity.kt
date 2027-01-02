package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialog
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.addAction
import de.markusfisch.android.binaryeye.app.addHeadline
import de.markusfisch.android.binaryeye.app.expandAtOnce
import de.markusfisch.android.binaryeye.app.joinToGroup
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.MAX_KEY_FILE_SIZE
import de.markusfisch.android.binaryeye.keys.MasterList
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.keys.canProtectKeys
import de.markusfisch.android.binaryeye.keys.country
import de.markusfisch.android.binaryeye.keys.readBytesOrThrow
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat

// All keys and certificates for digital seals.
class KeysActivity : RowsActivity() {
	private val pickFile = registerForActivityResult(
		ActivityResultContracts.GetContent()
	) { uri ->
		uri?.let(::importFile)
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setTitle(R.string.keys)
		setMainButton(R.string.key_add, R.drawable.ic_action_create, ::showAddSheet)
		if (state == null) {
			applyIntent()
		}
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		applyIntent()
	}

	override fun onResume() {
		super.onResume()
		// Keys are added and removed on other screens too.
		updateRows()
	}

	private fun applyIntent() {
		val content = intent.getByteArrayExtra(CONTENT)
		if (content != null) {
			import(content)
		} else if (intent.getBooleanExtra(ADD, false)) {
			showAddSheet()
		}
	}

	private fun updateRows() {
		lifecycleScope.launch {
			val (entries, german, imported) = withContext(Dispatchers.Default) {
				val lists = MasterLists(this@KeysActivity)
				Triple(
					KeyRing(this@KeysActivity).entries(),
					lists.german(),
					lists.imported()
				)
			}
			rows.removeAllViews()
			val (keyPairs, others) = entries.partition { it.isKeyPair }
			rows.addKeys(R.string.keys_own, R.drawable.ic_action_key, keyPairs)
			rows.addKeys(R.string.keys_others, R.drawable.ic_certificate, others)
			rows.addHeadline(R.string.keys_official)
			(listOf(
				rows.addRow(
					R.drawable.ic_seal_verified,
					getString(R.string.master_list_german),
					german?.let { summaryOf(it) }
						?: getString(R.string.master_list_none)
				) {
					startActivity(
						Intent(this@KeysActivity, MasterListActivity::class.java)
					)
				}
			) + imported.map { (fileName, list) ->
				rows.addRow(
					R.drawable.ic_certificate,
					getString(R.string.master_list_of, list.signer.country()),
					summaryOf(list)
				) {
					confirmRemoval(R.string.master_list_remove_confirm) {
						MasterLists(this@KeysActivity).remove(fileName)
						updateRows()
					}
				}
			}).joinToGroup()
		}
	}

	private fun ViewGroup.addKeys(
		titleResId: Int,
		@DrawableRes iconResId: Int,
		entries: List<KeyEntry>
	) {
		addHeadline(titleResId)
		if (entries.isEmpty()) {
			listOf(
				addRow(iconResId, getString(R.string.keys_none), null) {
					showAddSheet()
				}
			)
		} else {
			entries.map { entry ->
				addRow(iconResId, entry.name, entry.curveName) {
					startActivity(
						KeyActivity.newIntent(this@KeysActivity, entry.id)
					)
				}
			}
		}.joinToGroup()
	}

	private fun ViewGroup.addRow(
		@DrawableRes iconResId: Int,
		title: String,
		summary: String?,
		onClick: () -> Unit
	) = addAction(
		title,
		AppCompatResources.getDrawable(context, iconResId),
		summary,
		onClick = onClick
	)

	private fun showAddSheet() {
		val dialog = BottomSheetDialog(this)
		dialog.setContentView(R.layout.sheet_actions)
		val list = checkNotNull(dialog.findViewById<ViewGroup>(R.id.actions))
		fun add(
			@DrawableRes iconResId: Int,
			title: String,
			summary: String?,
			onClick: () -> Unit
		) = list.addRow(iconResId, title, summary) {
			dialog.dismiss()
			onClick()
		}
		listOfNotNull(
			if (canProtectKeys) {
				add(
					R.drawable.ic_action_key,
					getString(R.string.key_pair_new),
					getString(R.string.key_pair_new_summary)
				) {
					startActivity(Intent(this, CreateKeyActivity::class.java))
				}
			} else {
				null
			},
			add(
				R.drawable.ic_action_pick_file,
				getString(R.string.key_import_file),
				getString(R.string.key_import_file_summary)
			) {
				// These files have all kinds of types.
				pickFile.launch("*/*")
			},
			add(
				R.drawable.ic_action_scan,
				getString(R.string.scan_code),
				getString(R.string.key_scan_summary)
			) {
				startActivity(Intent(this, CameraActivity::class.java))
			}
		).joinToGroup()
		dialog.expandAtOnce()
		dialog.show()
	}

	private fun importFile(uri: Uri) {
		lifecycleScope.launch {
			val bytes = withContext(Dispatchers.IO) {
				try {
					contentResolver.openInputStream(uri)?.use {
						it.readBytesOrThrow(MAX_KEY_FILE_SIZE)
					}
				} catch (_: IOException) {
					null
				} catch (_: SecurityException) {
					null
				}
			}
			if (bytes == null) {
				toast(R.string.key_nothing_found)
			} else {
				importKeys(bytes)
				updateRows()
			}
		}
	}

	private fun import(content: ByteArray) {
		lifecycleScope.launch {
			importKeys(content)
			updateRows()
		}
	}

	companion object {
		private const val CONTENT = "content"
		private const val ADD = "add"

		// Asks what to add if there's no content.
		fun newIntent(
			context: Context,
			content: ByteArray? = null,
			add: Boolean = false
		) = Intent(context, KeysActivity::class.java).apply {
			putExtra(CONTENT, content)
			putExtra(ADD, add)
		}
	}
}

fun Context.summaryOf(list: MasterList) = getString(
	R.string.master_list_summary,
	DateFormat.getDateInstance().format(list.date),
	list.certificates.size,
	list.countries.size
)
