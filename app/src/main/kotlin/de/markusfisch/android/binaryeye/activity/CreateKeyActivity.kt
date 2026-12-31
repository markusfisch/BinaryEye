package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.widget.EditText
import android.widget.Spinner
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.curveNames
import de.markusfisch.android.binaryeye.widget.addChoiceField
import de.markusfisch.android.binaryeye.widget.addHint
import de.markusfisch.android.binaryeye.widget.addTextField
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Calendar
import java.util.Locale

class CreateKeyActivity : RowsActivity() {
	private lateinit var nameView: EditText
	private lateinit var countryView: EditText
	private lateinit var signerView: EditText
	private lateinit var curveView: Spinner
	private lateinit var yearsView: Spinner

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setTitle(R.string.key_pair_new)
		nameView = rows.addTextField(R.string.search_link_name, NAME_INPUT)
		countryView = rows.addTextField(
			R.string.key_country,
			CODE_INPUT,
			Locale.getDefault().country.takeIf { it.length == 2 }.orEmpty()
		)
		signerView = rows.addTextField(R.string.key_signer, CODE_INPUT)
		curveView = rows.addChoiceField(R.string.key_curve, curveNames)
		yearsView = rows.addChoiceField(
			R.string.key_valid_until,
			validYears.map {
				DateFormat.getDateInstance().format(
					Calendar.getInstance().apply { add(Calendar.YEAR, it) }.time
				)
			}
		).apply {
			setSelection(validYears.indexOf(DEFAULT_YEARS))
		}
		rows.addHint(getString(R.string.key_pair_hint))
		setMainButton(R.string.action_create, R.drawable.ic_action_done, ::create)
	}

	private fun create() {
		val (name, country, signer) = readSigner(
			nameView,
			countryView,
			signerView
		) ?: return
		val curveName = curveNames[curveView.selectedItemPosition]
		val years = validYears[yearsView.selectedItemPosition]
		mainButton.isEnabled = false
		lifecycleScope.launch {
			val messageResId = withContext(Dispatchers.Default) {
				save {
					val keyPair = EcKeyPair.generate(curveName)
					KeyRing(this@CreateKeyActivity).add(
						name,
						keyPair,
						keyPair.createCertificate(country, signer, years)
					)
				}
			}
			toast(messageResId)
			if (messageResId == R.string.key_added) {
				finish()
			}
			mainButton.isEnabled = true
		}
	}

	private companion object {
		val validYears = listOf(1, 2, DEFAULT_YEARS, 10)
	}
}
