package de.markusfisch.android.binaryeye.widget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.content.KEY_LATITUDE
import de.markusfisch.android.binaryeye.content.KEY_LONGITUDE
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class TemplateFormTest {
	private val activity = Robolectric.buildActivity(
		android.app.Activity::class.java
	).setup().get()
	private val container = LinearLayout(activity).also {
		activity.setContentView(it)
	}
	private val form = TemplateForm(container, ContentTemplate.LOCATION)
	private val inputs = container.editTexts()

	@Test
	fun spreadsPastedCoordinatesOverBothFields() {
		for (field in 0..1) {
			inputs[0].setText("1.5")
			inputs[1].setText("2.5")
			inputs[field].paste("52.520008, -13.404954")
			assertEquals("52.520008", form.values()[KEY_LATITUDE])
			assertEquals("-13.404954", form.values()[KEY_LONGITUDE])
		}
	}

	@Test
	fun pastesSingleCoordinateIntoOneField() {
		val latitude = "52.520008"
		inputs[0].paste(latitude)
		assertEquals(latitude, form.values()[KEY_LATITUDE])
		assertEquals("", form.values()[KEY_LONGITUDE])
	}

	private fun EditText.paste(text: String) {
		val clipboard = context.getSystemService(
			Context.CLIPBOARD_SERVICE
		) as ClipboardManager
		clipboard.setPrimaryClip(ClipData.newPlainText("", text))
		requestFocus()
		setSelection(this.text.length)
		onTextContextMenuItem(android.R.id.paste)
		shadowOf(Looper.getMainLooper()).idle()
	}
}

private fun View.editTexts(): List<EditText> = when (this) {
	is EditText -> listOf(this)
	is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).editTexts() }
	else -> emptyList()
}
