package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.binaryeye.net.createEncodeDeeplink
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.fakes.RoboMenuItem
import java.io.File

@RunWith(RobolectricTestRunner::class)
class EncodeActivityTest {
	@Test
	fun encodesRawBytesFromDeepLink() {
		val bytes = byteArrayOf(0, -1)
		val link = createEncodeDeeplink("QRCode", bytes)
		val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
		Robolectric.buildActivity(EncodeActivity::class.java, intent).setup().use {
			val activity = it.get()
			activity.findViewById<View>(R.id.encode).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertArrayEquals(
				bytes,
				shadowOf(activity).nextStartedActivity.getByteArrayExtra("content_raw")
			)
		}
	}

	@Test
	fun encodesLegacyFormatNameFromDeepLink() {
		val link = createEncodeDeeplink("DATA_MATRIX", "Test")
		val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
		Robolectric.buildActivity(EncodeActivity::class.java, intent).setup().use {
			val activity = it.get()
			activity.findViewById<View>(R.id.encode).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				BarcodeFormat.DataMatrix.name,
				shadowOf(activity).nextStartedActivity.getStringExtra("format")
			)
		}
	}

	@Test
	fun ignoresFormatIndexOutOfRange() {
		val index = prefs.indexOfLastSelectedFormat
		prefs.indexOfLastSelectedFormat = Int.MAX_VALUE
		try {
			Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
				shadowOf(Looper.getMainLooper()).idle()
				assertEquals(
					0,
					it.get().findViewById<Spinner>(R.id.format).selectedItemPosition
				)
			}
		} finally {
			prefs.indexOfLastSelectedFormat = index
		}
	}

	@Test
	fun offersOnlyFormatsThatHoldTextForForms() {
		val textFormats = listOf(
			BarcodeFormat.Aztec,
			BarcodeFormat.DataMatrix,
			BarcodeFormat.PDF417,
			BarcodeFormat.QRCode,
			BarcodeFormat.RMQRCode,
		)
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
			val main = shadowOf(Looper.getMainLooper())
			val activity = it.get()
			val templateView = activity.findViewById<Spinner>(R.id.template)
			val formatView = activity.findViewById<Spinner>(R.id.format)
			val allFormats = formatView.formatNames()
			assertTrue(BarcodeFormat.EAN8.prettyName() in allFormats)

			templateView.setSelection(ContentTemplate.CONTACT.ordinal)
			main.idle()
			assertEquals(textFormats.map { f -> f.prettyName() }, formatView.formatNames())

			templateView.setSelection(ContentTemplate.EPC.ordinal)
			main.idle()
			assertEquals(
				listOf(BarcodeFormat.QRCode.prettyName()),
				formatView.formatNames()
			)

			templateView.setSelection(ContentTemplate.TEXT.ordinal)
			main.idle()
			assertEquals(allFormats, formatView.formatNames())
		}
	}

	@Test
	fun remembersFormatOfFormAmongAllFormats() {
		val index = prefs.indexOfLastSelectedFormat
		try {
			Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
				val main = shadowOf(Looper.getMainLooper())
				val activity = controller.get()
				val formatView = activity.findViewById<Spinner>(R.id.format)
				val allFormats = formatView.formatNames()
				val dataMatrix = BarcodeFormat.DataMatrix.prettyName()
				activity.findViewById<Spinner>(R.id.template).setSelection(
					ContentTemplate.CONTACT.ordinal
				)
				main.idle()
				formatView.setSelection(formatView.formatNames().indexOf(dataMatrix))
				main.idle()

				controller.recreate()
				main.idle()
				val recreated = controller.get().findViewById<Spinner>(R.id.format)
				assertEquals(dataMatrix, recreated.selectedItem)

				controller.pause()
				assertEquals(
					allFormats.indexOf(dataMatrix),
					prefs.indexOfLastSelectedFormat
				)
			}
		} finally {
			prefs.indexOfLastSelectedFormat = index
		}
	}

	@Test
	fun doesNotEncodeIncompleteHexInput() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
			val main = shadowOf(Looper.getMainLooper())
			val activity = it.get()
			activity.findViewById<EditText>(R.id.content).setText("Hi")
			activity.findViewById<HexEditorView>(R.id.hex).hexView.setText("48 6")
			activity.findViewById<View>(R.id.encode).performClick()
			main.idle()
			assertEquals(null, shadowOf(activity).nextStartedActivity)
		}
	}

	@Test
	fun keepsImportedBytesAfterRecreation() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val activity = controller.get()
			val bytes = byteArrayOf(1, 0, -1)
			val file = File(activity.cacheDir, "import.bin").apply { writeBytes(bytes) }
			val main = shadowOf(Looper.getMainLooper())
			val shadow = shadowOf(activity)
			activity.onOptionsItemSelected(RoboMenuItem(R.id.pick_file))
			val request = shadow.nextStartedActivityForResult.intent
			shadow.receiveResult(request, Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))

			val content = activity.findViewById<View>(R.id.content)
			val deadline = System.nanoTime() + 3_000_000_000L
			while (content.isEnabled && System.nanoTime() < deadline) {
				main.idle()
				Thread.sleep(10)
			}
			assertFalse(content.isEnabled)

			controller.recreate()
			val recreated = controller.get()
			assertFalse(recreated.findViewById<View>(R.id.content).isEnabled)
			recreated.findViewById<View>(R.id.encode).performClick()
			main.idle()
			assertArrayEquals(
				bytes,
				shadowOf(recreated).nextStartedActivity.getByteArrayExtra("content_raw")
			)
		}
	}

	@Test
	fun encodesWifiFormAndKeepsItAfterRecreation() {
		val networkName = "Home"
		val networkPassword = "secret123"
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val main = shadowOf(Looper.getMainLooper())
			val activity = controller.get()
			activity.findViewById<Spinner>(R.id.template).setSelection(
				ContentTemplate.WIFI.ordinal
			)
			main.idle()
			val form = activity.findViewById<LinearLayout>(R.id.template_form)
			val (ssid, password) = form.editTexts()
			ssid.setText(networkName)
			password.setText(networkPassword)

			controller.recreate()
			main.idle()
			val recreated = controller.get()
			val recreatedForm = recreated.findViewById<LinearLayout>(R.id.template_form)
			assertEquals(networkName, recreatedForm.editTexts()[0].text.toString())
			recreated.findViewById<View>(R.id.encode).performClick()
			main.idle()
			assertEquals(
				"WIFI:T:WPA;S:$networkName;P:$networkPassword;;",
				shadowOf(recreated).nextStartedActivity.getStringExtra("content_text")
			)
		}
	}

	@Test
	fun showsErrorForInvalidFormInput() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val main = shadowOf(Looper.getMainLooper())
			val activity = controller.get()
			activity.findViewById<Spinner>(R.id.template).setSelection(
				ContentTemplate.PHONE.ordinal
			)
			main.idle()
			activity.findViewById<View>(R.id.encode).performClick()
			main.idle()
			val phone = activity.findViewById<LinearLayout>(R.id.template_form).editTexts()[0]
			assertEquals(activity.getString(R.string.error_required_field), phone.error)
			assertEquals(null, shadowOf(activity).nextStartedActivity)
		}
	}

	@Test
	fun turnsFormIntoEditableText() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val main = shadowOf(Looper.getMainLooper())
			val activity = controller.get()
			val templateView = activity.findViewById<Spinner>(R.id.template)
			templateView.setSelection(ContentTemplate.CONTACT.ordinal)
			main.idle()
			val form = activity.findViewById<LinearLayout>(R.id.template_form)
			form.editTexts()[0].setText("Jane")
			form.editTexts()[2].setText("ACME, Inc.")

			activity.onOptionsItemSelected(RoboMenuItem(R.id.edit_as_text))
			main.idle()

			assertEquals(ContentTemplate.TEXT.ordinal, templateView.selectedItemPosition)
			val content = activity.findViewById<EditText>(R.id.content).text.toString()
			assertEquals(
				"BEGIN:VCARD\nVERSION:3.0\nN:;Jane;;;\nFN:Jane\nORG:ACME\\, Inc.\nEND:VCARD",
				content
			)
			// The escaped comma must survive encoding.
			assertFalse(activity.findViewById<CheckBox>(R.id.unescape).isChecked)
		}
	}

	@Test
	fun turnsSharedVCardIntoForm() {
		val vcard = "BEGIN:VCARD\nVERSION:3.0\nN:Doe;Jane;;;\nPHOTO;ENCODING=b:AAAA\nEND:VCARD"
		val intent = EncodeActivity.newIntent(RuntimeEnvironment.getApplication(), vcard)
		Robolectric.buildActivity(EncodeActivity::class.java, intent).setup().use { controller ->
			val main = shadowOf(Looper.getMainLooper())
			val activity = controller.get()
			main.idle()
			activity.onOptionsItemSelected(RoboMenuItem(R.id.edit_as_form))
			main.idle()

			assertEquals(
				ContentTemplate.CONTACT.ordinal,
				activity.findViewById<Spinner>(R.id.template).selectedItemPosition
			)
			val fields = activity.findViewById<LinearLayout>(R.id.template_form).editTexts()
			assertEquals("Jane", fields[0].text.toString())
			assertEquals("Doe", fields[1].text.toString())
		}
	}

	@Test
	fun showsTextAsHex() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val activity = controller.get()
			val hex = activity.findViewById<HexEditorView>(R.id.hex).hexView
			val unescape = activity.findViewById<CheckBox>(R.id.unescape)
			val content = activity.findViewById<EditText>(R.id.content)
			unescape.isChecked = false
			content.setText("a\\nb")
			assertEquals("61 5C 6E 62", hex.text.toString())
			// The hex dump shows what will be encoded.
			unescape.isChecked = true
			assertEquals("61 0A 62", hex.text.toString())
		}
	}

	@Test
	fun encodesBytesFromHexEditor() {
		val text = "Hi"
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val main = shadowOf(Looper.getMainLooper())
			val activity = controller.get()
			val hex = activity.findViewById<HexEditorView>(R.id.hex).hexView
			val content = activity.findViewById<EditText>(R.id.content)

			hex.setText("00 FF")
			assertFalse(content.isEnabled)
			activity.findViewById<View>(R.id.encode).performClick()
			main.idle()
			assertArrayEquals(
				byteArrayOf(0, -1),
				shadowOf(activity).nextStartedActivity.getByteArrayExtra("content_raw")
			)

			hex.setText("48 69")
			assertTrue(content.isEnabled)
			assertEquals(text, content.text.toString())
			activity.findViewById<View>(R.id.encode).performClick()
			main.idle()
			assertEquals(
				text,
				shadowOf(activity).nextStartedActivity.getStringExtra("content_text")
			)
		}
	}

	@Test
	fun keepsBackslashesFromHexEditor() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val activity = controller.get()
			val unescape = activity.findViewById<CheckBox>(R.id.unescape)
			unescape.isChecked = true
			activity.findViewById<HexEditorView>(R.id.hex).hexView.setText("5C 6E")
			assertEquals("\\n", activity.findViewById<EditText>(R.id.content).text.toString())
			assertFalse(unescape.isChecked)
		}
	}
}

private fun BarcodeFormat.prettyName() = name.prettifyFormatName()

private fun Spinner.formatNames() = (0 until adapter.count).map {
	adapter.getItem(it) as String
}

private fun ViewGroup.editTexts(): List<EditText> {
	val result = mutableListOf<EditText>()
	for (i in 0 until childCount) {
		when (val child = getChildAt(i)) {
			is EditText -> result.add(child)
			is ViewGroup -> result.addAll(child.editTexts())
		}
	}
	return result
}
