package de.markusfisch.android.binaryeye.activity

import android.annotation.SuppressLint
import android.app.Activity
import android.content.DialogInterface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.KeyItem
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.MasterList
import de.markusfisch.android.binaryeye.keys.MasterListUpdate
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.keys.PasswordRequiredException
import de.markusfisch.android.binaryeye.keys.canProtectKeys
import de.markusfisch.android.binaryeye.keys.fingerprint
import de.markusfisch.android.binaryeye.keys.fingerprintOf
import de.markusfisch.android.binaryeye.keys.readKeys
import de.markusfisch.android.binaryeye.keys.signerIdentifier
import de.markusfisch.android.binaryeye.widget.addHint
import de.markusfisch.android.binaryeye.widget.addTextField
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.X509CertificateHolder
import kotlin.coroutines.resume

const val DEFAULT_YEARS = 5
private const val PASSWORD_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_VARIATION_PASSWORD
const val NAME_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
const val CODE_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
private val countryRegex = "[A-Z]{2}".toRegex()
private val signerRegex = "[A-Z0-9]{2}".toRegex()

// Asks for everything that is missing, and never trusts anything without
// showing its fingerprint first.
suspend fun Activity.importKeys(bytes: ByteArray) {
	val items = readWithPassword(bytes) ?: return
	if (items.isEmpty()) {
		toast(R.string.key_nothing_found)
		return
	}
	val certificates = items.filterIsInstance<KeyItem.Certificate>()
		.map { it.certificate }
	val messageResId = if (certificates.size > 1) {
		importCertificates(certificates)
	} else {
		certificates.firstOrNull()?.let { importCertificate(it) }
	}
	messageResId?.let { toast(it) }
	for (item in items) {
		when (item) {
			is KeyItem.Certificate -> null
			is KeyItem.PublicKey -> importPublicKey(item.publicKey)
			is KeyItem.PrivateKey -> importKeyPair(item)
			is KeyItem.Issuers -> importMasterList(item.masterList)
		}?.let { toast(it) }
	}
}

private suspend fun Activity.readWithPassword(
	bytes: ByteArray
): List<KeyItem>? {
	var password: String? = null
	while (true) {
		try {
			return withContext(Dispatchers.Default) {
				readKeys(bytes, password)
			}
		} catch (_: PasswordRequiredException) {
			if (password != null) {
				toast(R.string.key_password_wrong)
			}
			password = askForPassword(R.string.key_password_hint) ?: return null
		}
	}
}

// All of these return what to tell, or null if nothing happened.
private suspend fun Activity.importCertificate(
	certificate: X509CertificateHolder
) = addUnlessKnown(certificate.subjectPublicKeyInfo, certificate) { keyRing ->
	confirmKey(
		certificate.signerIdentifier(),
		certificate.fingerprint()
	)?.let { keyRing.add(it, certificate) }
}

private suspend fun Activity.importPublicKey(
	publicKey: SubjectPublicKeyInfo
) = addUnlessKnown(publicKey) { keyRing ->
	confirmKey("", fingerprintOf(publicKey.encoded))
		?.let { keyRing.add(it, publicKey) }
}

private suspend fun Activity.confirmKey(name: String, fingerprint: String) =
	showForm(R.string.key_trust) {
		addHint(getString(R.string.key_trust_hint))
		addHint(fingerprint)
		val nameView = addTextField(
			R.string.search_link_name,
			NAME_INPUT,
			name
		)
		return@showForm { nameView.requireText() }
	}

private suspend fun Activity.importCertificates(
	certificates: List<X509CertificateHolder>
): Int? {
	val keyRing = KeyRing(this)
	val unknown = certificates.filterNot {
		keyRing.contains(it.subjectPublicKeyInfo, it, isKeyPair = false)
	}
	if (unknown.isEmpty()) {
		return R.string.key_already_added
	}
	showForm(R.string.key_trust) {
		addHint(getString(R.string.key_trust_hint))
		unknown.forEach {
			addHint("${it.signerIdentifier()}\n${it.fingerprint()}")
		}
		return@showForm { "" }
	} ?: return null
	return save {
		unknown.forEach { keyRing.add(it.signerIdentifier(), it) }
	}
}

private suspend fun Activity.importKeyPair(item: KeyItem.PrivateKey): Int? {
	if (!canProtectKeys) {
		return R.string.key_pair_unsupported
	}
	val keyPair = item.keyPair
	val known = item.certificate
	return if (known != null) {
		addUnlessKnown(keyPair.publicKey, known, true) { keyRing ->
			showForm(R.string.key_pair_add) {
				addHint(known.fingerprint())
				val nameView = addTextField(
					R.string.search_link_name,
					NAME_INPUT,
					known.signerIdentifier()
				)
				return@showForm { nameView.requireText() }
			}?.let { keyRing.add(it, keyPair, known) }
		}
	} else {
		importKeyPairWithoutCertificate(keyPair)
	}
}

private suspend fun Activity.importKeyPairWithoutCertificate(
	keyPair: EcKeyPair
): Int? {
	val (name, certificate) = showForm(R.string.key_pair_add) {
		val nameView = addTextField(R.string.search_link_name, NAME_INPUT)
		val countryView = addTextField(R.string.key_country, CODE_INPUT)
		val signerView = addTextField(R.string.key_signer, CODE_INPUT)
		return@showForm {
			readSigner(nameView, countryView, signerView)
		}
	}?.let { (name, country, signer) ->
		name to keyPair.createCertificate(country, signer, DEFAULT_YEARS)
	} ?: return null
	return save { KeyRing(this).add(name, keyPair, certificate) }
}

private suspend fun Activity.importMasterList(list: MasterList): Int? {
	val lists = MasterLists(this)
	val update = runCatching {
		withContext(Dispatchers.Default) { lists.replaceGerman(list) }
	}.getOrDefault(MasterListUpdate.FAILED)
	if (update != MasterListUpdate.UNTRUSTED) {
		return update.messageResId
	}
	showForm(R.string.master_list_trust) {
		addHint(getString(R.string.master_list_trust_hint))
		addHint(list.signer.subject.toString())
		addHint(summaryOf(list))
		addHint(list.signer.fingerprint())
		return@showForm { "" }
	} ?: return null
	return save { lists.import(list) }
}

private suspend fun Activity.addUnlessKnown(
	publicKey: SubjectPublicKeyInfo,
	certificate: X509CertificateHolder? = null,
	isKeyPair: Boolean = false,
	add: suspend (KeyRing) -> Unit?
): Int? {
	val keyRing = KeyRing(this)
	if (keyRing.contains(publicKey, certificate, isKeyPair)) {
		return R.string.key_already_added
	}
	return save { add(keyRing) ?: return null }
}

inline fun save(block: () -> Unit) = try {
	block()
	R.string.key_added
} catch (_: Exception) {
	// The key store throws all kinds of exceptions.
	R.string.key_error
}

suspend fun Activity.askForPassword(@StringRes hintResId: Int) =
	showForm(R.string.wifi_password) {
		addHint(getString(hintResId))
		val passwordView = addTextField(R.string.wifi_password, PASSWORD_INPUT)
		return@showForm { passwordView.requireText(trim = false) }
	}

// Returns null if a field needs to be corrected first.
fun readSigner(
	nameView: EditText,
	countryView: EditText,
	signerView: EditText
): Triple<String, String, String>? {
	val name = nameView.requireText() ?: return null
	val country = countryView.requireCode(countryRegex) ?: return null
	val signer = signerView.requireCode(signerRegex) ?: return null
	return Triple(name, country, signer)
}

private fun EditText.requireCode(regex: Regex): String? {
	val code = text.toString().trim().uppercase()
	return code.takeIf { it.matches(regex) } ?: run {
		showError(R.string.error_invalid_value)
		null
	}
}

private fun EditText.requireText(trim: Boolean = true): String? =
	text.toString().let { if (trim) it.trim() else it }.ifEmpty {
		showError(R.string.error_required_field)
		null
	}

fun EditText.showError(@StringRes messageResId: Int) =
	showError(context.getString(messageResId))

fun EditText.showError(message: String) {
	requestFocus()
	error = message
}

// Stays open until there's a result. The block adds the fields and returns
// a function that reads them.
// Dialogs do not have a parent view.
@SuppressLint("InflateParams")
private suspend fun <T : Any> Activity.showForm(
	@StringRes titleResId: Int,
	addFields: ViewGroup.() -> () -> T?
): T? = suspendCancellableCoroutine { continuation ->
	val view = layoutInflater.inflate(R.layout.dialog_form, null)
	val read = view.findViewById<ViewGroup>(R.id.rows).addFields()
	val dialog = MaterialAlertDialogBuilder(this)
		.setTitle(titleResId)
		.setView(view)
		.setPositiveButton(android.R.string.ok, null)
		.setNegativeButton(android.R.string.cancel) { dialog, _ ->
			dialog.cancel()
		}
		.setOnCancelListener { continuation.resume(null) }
		.show()
	dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
		read()?.let {
			dialog.dismiss()
			continuation.resume(it)
		}
	}
	continuation.invokeOnCancellation {
		Handler(Looper.getMainLooper()).post { dialog.dismiss() }
	}
}
