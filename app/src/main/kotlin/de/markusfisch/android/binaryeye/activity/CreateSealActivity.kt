package de.markusfisch.android.binaryeye.activity

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.joinToGroup
import de.markusfisch.android.binaryeye.content.SealInput
import de.markusfisch.android.binaryeye.content.SealTemplate
import de.markusfisch.android.binaryeye.keys.KeyEntry
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.widget.addChoiceField
import de.markusfisch.android.binaryeye.widget.addSwitch
import de.markusfisch.android.binaryeye.widget.addTextField
import de.markusfisch.android.binaryeye.widget.fieldAdapter
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import java.util.Calendar

// Creates the content of a digital seal, which then goes the same way as
// any other content.
class CreateSealActivity : RowsActivity() {
	private val values = mutableMapOf<SealInput, String>()
	private val inputs = mutableMapOf<SealInput, EditText>()
	private var signers = emptyList<KeyEntry>()
	private var embed = false

	private lateinit var templateView: Spinner
	private lateinit var signerView: Spinner
	private lateinit var form: ViewGroup
	private lateinit var embedView: View

	private val template: SealTemplate
		get() = SealTemplate.entries[templateView.selectedItemPosition]

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setTitle(R.string.parsed_type_digital_seal)
		SealInput.entries.forEach { input ->
			state?.getString(input.name)?.let { values[input] = it }
		}
		embed = state?.getBoolean(EMBED) == true
		templateView = rows.addChoiceField(
			R.string.vds_document_type,
			SealTemplate.entries.map { getString(it.titleResId) }
		) {
			showInputs()
		}
		form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		rows.addView(form)
		signerView = rows.addChoiceField(R.string.seal_sign_with, emptyList())
		embedView = rows.addSwitch(
			getString(R.string.seal_embed_certificate),
			getString(R.string.seal_embed_certificate_summary),
			embed
		) {
			embed = it
		}
		listOf(embedView).joinToGroup()
		setMainButton(R.string.action_create, R.drawable.ic_action_done, ::create)
		showSigners()
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
		values.forEach { (input, value) -> outState.putString(input.name, value) }
		outState.putBoolean(EMBED, embed)
	}

	override fun onRestart() {
		super.onRestart()
		// Maybe there's a new key pair.
		showSigners()
	}

	private fun showSigners() {
		val selected = signers.getOrNull(signerView.selectedItemPosition)?.id
		signers = KeyRing(this).entries().filter { it.isKeyPair }
		signerView.adapter = fieldAdapter(
			this,
			signers.map { it.name }.ifEmpty { listOf(getString(R.string.keys_none)) }
		)
		signers.indexOfFirst { it.id == selected }.takeIf { it > 0 }?.let {
			signerView.setSelection(it)
		}
	}

	private fun showInputs() {
		form.removeAllViews()
		inputs.clear()
		for (input in template.inputs) {
			inputs[input] = form.addTextField(
				input.labelResId,
				input.inputType,
				values[input].orEmpty()
			).apply {
				if (!input.isRequired) {
					setHint(R.string.optional_field)
				}
				doAfterTextChanged {
					values[input] = it.toString()
					error = null
				}
				if (input.isDate) {
					isFocusable = false
					setOnClickListener { pickDate(this) }
				}
			}
		}
		embedView.isVisible = template.canEmbedCertificate
	}

	private fun pickDate(view: EditText) {
		val now = Calendar.getInstance()
		DatePickerDialog(
			this,
			{ _, year, month, day ->
				view.setText(LocalDate(year, month + 1, day).toString())
			},
			now.get(Calendar.YEAR),
			now.get(Calendar.MONTH),
			now.get(Calendar.DAY_OF_MONTH)
		).show()
	}

	private fun create() {
		val normalized = inputs.mapValues { (input, view) ->
			input.normalize(view.text.toString())
		}
		for ((input, value) in normalized) {
			input.check(value)?.let {
				inputs[input]?.showError(
					getString(it, input.length.first, input.length.last)
				)
				return
			}
		}
		val signer = signers.getOrNull(signerView.selectedItemPosition)
		if (signer == null) {
			toast(R.string.seal_needs_key_pair)
			startActivity(Intent(this, CreateKeyActivity::class.java))
			return
		}
		val sealTemplate = template
		lifecycleScope.launch {
			val content = withContext(Dispatchers.Default) {
				runCatching {
					sealTemplate.build(
						normalized,
						checkNotNull(
							KeyRing(this@CreateSealActivity).keyPairOf(signer)
						),
						checkNotNull(signer.certificate),
						today(),
						embed
					)
				}.getOrNull()
			}
			if (content == null) {
				toast(R.string.key_error)
			} else {
				startActivity(
					EncodeActivity.newIntent(
						this@CreateSealActivity,
						content,
						BarcodeFormat.DataMatrix.name
					)
				)
			}
		}
	}

	private companion object {
		const val EMBED = "embed"
	}
}

private fun today() = Calendar.getInstance().run {
	LocalDate(
		get(Calendar.YEAR),
		get(Calendar.MONTH) + 1,
		get(Calendar.DAY_OF_MONTH)
	)
}
