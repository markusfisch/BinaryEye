package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.Barcode
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.net.createEncodeDeeplink
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.util.concurrent.TimeUnit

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
	fun asksForContentFirst() {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			fun activity() = controller.get()
			fun isFormVisible(): Boolean {
				shadowOf(Looper.getMainLooper()).idle()
				val formVisible = activity().findViewById<View>(R.id.scroll_view).isVisible
				assertEquals(!formVisible, activity().findViewById<View>(R.id.picker_view).isVisible)
				assertEquals(formVisible, activity().findViewById<View>(R.id.encode).isShown)
				return formVisible
			}
			assertFalse(isFormVisible())
			controller.recreate()
			assertFalse(isFormVisible())

			val wifi = ContentTemplate.WIFI
			activity().pick(wifi.titleResId)
			assertTrue(isFormVisible())
			controller.recreate()
			assertTrue(isFormVisible())
			assertEquals(
				wifi.ordinal,
				activity().findViewById<Spinner>(R.id.template).selectedItemPosition
			)

			activity().onBackPressedDispatcher.onBackPressed()
			assertFalse(isFormVisible())
			assertFalse(activity().isFinishing)
			activity().onBackPressedDispatcher.onBackPressed()
			assertTrue(activity().isFinishing)
		}
	}

	@Test
	fun opensFormForGivenContent() {
		val intent = EncodeActivity.newIntent(RuntimeEnvironment.getApplication(), "Test")
		Robolectric.buildActivity(EncodeActivity::class.java, intent).setup().use {
			val activity = it.get()
			assertTrue(activity.findViewById<View>(R.id.scroll_view).isVisible)
			activity.onBackPressedDispatcher.onBackPressed()
			assertTrue(activity.isFinishing)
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
	fun selectsLastFormatWithoutOpeningTheList() {
		val index = prefs.indexOfLastSelectedFormat
		val last = BarcodeFormat.EAN13.prettyName()
		try {
			Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
				val main = shadowOf(Looper.getMainLooper())
				val formatView = it.get().findViewById<Spinner>(R.id.format)
				formatView.setSelection(formatView.formatNames().indexOf(last))
				main.idle()
			}
			Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
				val main = shadowOf(Looper.getMainLooper())
				val activity = it.get()
				val formatView = activity.findViewById<Spinner>(R.id.format)
				main.idle()
				// Forms can't have this format.
				activity.pick(ContentTemplate.WIFI.titleResId)
				main.idle()
				assertFalse(last in formatView.formatNames())
				activity.onBackPressedDispatcher.onBackPressed()

				activity.pick(R.string.create_specific_format)
				main.idle()
				assertEquals(last, formatView.selectedItem)
				assertNull(shadowOf(activity.application).latestPopupWindow)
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
	fun importsTextFileAsEditableText() {
		val text = "First line\nSecond \\ line"
		importFile(text.toByteArray()) { activity ->
			val content = activity.findViewById<EditText>(R.id.content)
			assertTrue(activity.findViewById<View>(R.id.scroll_view).isVisible)
			assertTrue(content.isEnabled)
			assertEquals(text, content.text.toString())
			activity.findViewById<View>(R.id.encode).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				text,
				shadowOf(activity).nextStartedActivity.getStringExtra("content_text")
			)
		}
	}

	@Test
	fun tellsWhenFileIsTooLarge() {
		importFile(ByteArray(4097)) { activity ->
			assertTrue(activity.findViewById<View>(R.id.picker_view).isVisible)
			assertEquals(
				activity.getString(R.string.error_file_too_large),
				ShadowToast.getTextOfLatestToast()
			)
		}
	}

	// Picks a file on the start page and waits until it's shown or refused.
	private fun importFile(bytes: ByteArray, block: (EncodeActivity) -> Unit) {
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use { controller ->
			val activity = controller.get()
			val file = File(activity.cacheDir, "import.txt").apply { writeBytes(bytes) }
			val shadow = shadowOf(activity)
			ShadowToast.reset()
			activity.findViewById<View>(R.id.pick_file).performClick()
			shadow.receiveResult(
				shadow.nextStartedActivityForResult.intent,
				Activity.RESULT_OK,
				Intent().setData(Uri.fromFile(file))
			)
			val deadline = System.nanoTime() + 3_000_000_000L
			while (activity.findViewById<View>(R.id.picker_view).isVisible &&
				ShadowToast.getLatestToast() == null &&
				System.nanoTime() < deadline
			) {
				shadowOf(Looper.getMainLooper()).idle()
				Thread.sleep(10)
			}
			block(activity)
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
			activity.findViewById<View>(R.id.pick_file).performClick()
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

			activity.findViewById<View>(R.id.edit_as_text).performClick()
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
			activity.findViewById<View>(R.id.edit_as_form).performClick()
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
	fun previewsBarcodeWhileTyping() {
		val encoded = mutableListOf<Barcode<*>>()
		val original = EncodeActivity.encodePreview
		EncodeActivity.encodePreview = { barcode, size ->
			// Like the encoder, which refuses letters.
			if (barcode.format == BarcodeFormat.EAN13 &&
				barcode.textOrHex().any { !it.isDigit() }
			) {
				throw IllegalArgumentException()
			}
			encoded.add(barcode)
			val height = if (barcode.format == BarcodeFormat.QRCode) size else size / 3
			Bitmap.createBitmap(size, height, Bitmap.Config.ARGB_8888)
		}
		val intent = EncodeActivity.newIntent(
			RuntimeEnvironment.getApplication(),
			"",
			BarcodeFormat.QRCode.name
		)
		try {
			Robolectric.buildActivity(EncodeActivity::class.java, intent).setup().use {
				val activity = it.get()
				val content = activity.findViewById<EditText>(R.id.content)
				val card = activity.findViewById<LinearLayout>(R.id.preview_card)
				val formatView = activity.findViewById<Spinner>(R.id.format)
				val ean = formatView.formatNames().indexOf(BarcodeFormat.EAN13.prettyName())
				fun waitFor(stateResId: Int, orientation: Int) {
					val state = activity.findViewById<TextView>(R.id.preview_state)
					val expected = activity.getString(stateResId)
					val deadline = System.nanoTime() + 3_000_000_000L
					while ((state.text.toString() != expected ||
								card.orientation != orientation) &&
						System.nanoTime() < deadline
					) {
						shadowOf(Looper.getMainLooper()).idleFor(200, TimeUnit.MILLISECONDS)
						Thread.sleep(10)
					}
					assertEquals(expected, state.text.toString())
					assertEquals(orientation, card.orientation)
				}

				waitFor(R.string.preview_incomplete, LinearLayout.HORIZONTAL)
				content.setText("Test")
				waitFor(R.string.preview_ready, LinearLayout.HORIZONTAL)
				assertEquals("Test", encoded.last().content)

				formatView.setSelection(ean)
				waitFor(R.string.preview_impossible, LinearLayout.HORIZONTAL)
				val number = "4006381333931"
				content.setText(number)
				waitFor(R.string.preview_ready, LinearLayout.VERTICAL)

				// The preview is what gets created.
				card.performClick()
				shadowOf(Looper.getMainLooper()).idle()
				val created = shadowOf(activity).nextStartedActivity
				assertEquals(number, created.getStringExtra("content_text"))
				assertEquals(encoded.last().format.name, created.getStringExtra("format"))
			}
		} finally {
			EncodeActivity.encodePreview = original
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

private fun Activity.pick(titleResId: Int) {
	val titles = arrayListOf<View>()
	findViewById<View>(R.id.picker).findViewsWithText(
		titles,
		getString(titleResId),
		View.FIND_VIEWS_WITH_TEXT
	)
	generateSequence(titles.single()) { it.parent as View }
		.first { it.isClickable }
		.performClick()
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
