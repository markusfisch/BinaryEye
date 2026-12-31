package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.addAction
import de.markusfisch.android.binaryeye.app.addHeadline
import de.markusfisch.android.binaryeye.app.joinToGroup
import de.markusfisch.android.binaryeye.content.shareAsFile
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.fingerprint
import de.markusfisch.android.binaryeye.keys.fingerprintOf
import de.markusfisch.android.binaryeye.keys.signerIdentifier
import de.markusfisch.android.binaryeye.keys.toPem
import de.markusfisch.android.binaryeye.keys.writePkcs12
import de.markusfisch.android.binaryeye.widget.addInfo
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.bouncycastle.cert.X509CertificateHolder
import java.io.IOException
import java.text.DateFormat

class KeyActivity : RowsActivity() {
	private val keyRing by lazy { KeyRing(this) }
	private lateinit var entry: KeyEntry

	// Waits for the user to pick a place.
	private var backup: ByteArray? = null
	private val pickBackupFile = registerForActivityResult(
		ActivityResultContracts.CreateDocument("application/x-pkcs12")
	) { uri ->
		val bytes = backup
		backup = null
		if (uri != null) {
			toast(
				try {
					checkNotNull(contentResolver.openOutputStream(uri)).use {
						it.write(checkNotNull(bytes))
					}
					R.string.key_backed_up
				} catch (_: IOException) {
					R.string.error_saving_file
				} catch (_: RuntimeException) {
					R.string.error_saving_file
				}
			)
		}
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		entry = keyRing.find(intent.getStringExtra(KEY_ID)) ?: run {
			finish()
			return
		}
		title = entry.name
		addDetails()
		addActions()
	}

	private fun addDetails() {
		val certificate = entry.certificate
		rows.addHeadline(null)
		listOfNotNull(
			certificate?.let {
				rows.addInfo(R.string.key_signer_name, it.signerIdentifier())
			},
			rows.addInfo(R.string.key_curve, entry.curveName.orEmpty()),
			certificate?.let {
				rows.addInfo(
					R.string.key_valid_until,
					DateFormat.getDateInstance().format(it.notAfter)
				)
			},
			rows.addInfo(
				R.string.key_fingerprint,
				certificate?.fingerprint()
					?: fingerprintOf(entry.publicKey.encoded)
			)
		).joinToGroup()
	}

	private fun addActions() {
		rows.addHeadline(null)
		listOfNotNull(
			entry.certificate?.let {
				addRow(R.string.key_show_as_code, R.drawable.ic_content_barcode) {
					showAsCode(it)
				}
			},
			entry.certificate?.let {
				addRow(R.string.key_share_certificate, R.drawable.ic_action_share) {
					lifecycleScope.launch {
						shareAsFile(it.encoded, fileName("cer"))
					}
				}
			},
			if (entry.isKeyPair) {
				addRow(R.string.key_back_up, R.drawable.ic_action_save) {
					lifecycleScope.launch { backUp() }
				}
			} else {
				null
			},
			addRow(R.string.action_remove, R.drawable.ic_action_remove) {
				confirmRemoval(
					if (entry.isKeyPair) {
						R.string.key_pair_remove_confirm
					} else {
						R.string.key_remove_confirm
					}
				) {
					remove()
				}
			}
		).joinToGroup()
	}

	private fun addRow(
		@StringRes titleResId: Int,
		@DrawableRes iconResId: Int,
		onClick: () -> Unit
	): View = rows.addAction(
		getString(titleResId),
		AppCompatResources.getDrawable(this, iconResId),
		onClick = onClick
	)

	private fun showAsCode(certificate: X509CertificateHolder) = startActivity(
		BarcodeActivity.newIntent(
			this,
			certificate.toPem(),
			BarcodeFormat.QRCode,
			addQuietZone = true
		)
	)

	private suspend fun backUp() {
		val certificate = entry.certificate ?: return
		val password = askForPassword(R.string.key_back_up_hint) ?: return
		backup = withContext(Dispatchers.Default) {
			keyRing.keyPairOf(entry)?.let {
				writePkcs12(entry.name, it, certificate, password)
			}
		}
		if (backup == null) {
			toast(R.string.key_error)
		} else {
			pickBackupFile.launch(fileName("p12"))
		}
	}

	private fun fileName(extension: String) =
		"${entry.name.replace("[^\\p{L}\\p{N} _-]".toRegex(), "_")}.$extension"

	private fun remove() = try {
		keyRing.remove(entry.id)
		finish()
	} catch (_: IOException) {
		toast(R.string.key_error)
	}

	companion object {
		private const val KEY_ID = "key_id"

		fun newIntent(context: Context, id: String) =
			Intent(context, KeyActivity::class.java).apply {
				putExtra(KEY_ID, id)
			}
	}
}
