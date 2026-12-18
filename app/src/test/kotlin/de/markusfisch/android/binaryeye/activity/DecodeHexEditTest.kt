package de.markusfisch.android.binaryeye.activity

import android.content.ClipboardManager
import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.EditText
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.widget.HexEditorView
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.fakes.RoboMenuItem

@RunWith(RobolectricTestRunner::class)
class DecodeHexEditTest {
	private var showRecreation = false

	@Before
	fun setUp() {
		// Recreating the barcode needs the native library.
		showRecreation = prefs.showRecreation
		prefs.showRecreation = false
	}

	@After
	fun tearDown() {
		prefs.showRecreation = showRecreation
	}

	private fun launch(scan: Scan, block: (DecodeActivity) -> Unit) {
		val intent = DecodeActivity.newIntent(RuntimeEnvironment.getApplication(), scan)
		Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
			shadowOf(Looper.getMainLooper()).idle()
			block(it.get())
		}
	}

	private fun DecodeActivity.hex() =
		findViewById<HexEditorView>(R.id.hex).hexView

	private fun DecodeActivity.content() = findViewById<EditText>(R.id.content)

	@Test
	fun showsTextAsHexAndFollowsTextEdits() {
		launch(Scan("Hi", null, BarcodeFormat.QRCode)) { activity ->
			assertEquals("48 69", activity.hex().text.toString())
			activity.content().setText("Hey")
			assertEquals("48 65 79", activity.hex().text.toString())
		}
	}

	@Test
	fun turnsHexEditsIntoText() {
		launch(Scan("Hi", null, BarcodeFormat.QRCode)) { activity ->
			activity.hex().setText("48 69 21")
			assertEquals("Hi!", activity.content().text.toString())
			assertTrue(activity.content().isEnabled)
		}
	}

	@Test
	fun switchesToBinaryAndBack() {
		launch(Scan("Hi", null, BarcodeFormat.QRCode)) { activity ->
			val binaryHex = "00 FF"
			activity.hex().setText(binaryHex)
			assertFalse(activity.content().isEnabled)

			activity.onOptionsItemSelected(RoboMenuItem(R.id.copy_hex))
			val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE)
				as ClipboardManager
			assertEquals(binaryHex, clipboard.primaryClip?.getItemAt(0)?.text.toString())

			activity.hex().setText("41 42")
			assertTrue(activity.content().isEnabled)
			assertEquals("AB", activity.content().text.toString())
		}
	}

	@Test
	fun makesBinaryContentEditable() {
		launch(Scan("", byteArrayOf(0, 1, 2), BarcodeFormat.DataMatrix)) { activity ->
			assertFalse(activity.content().isEnabled)
			assertEquals("00 01 02", activity.hex().text.toString())
			activity.hex().setText("4F 4B")
			assertEquals("OK", activity.content().text.toString())
			assertTrue(activity.content().isEnabled)
		}
	}

	@Test
	fun restoresTextWithTrailingNul() {
		val text = "Hi"
		val raw = "$text\u0000".toByteArray()
		launch(Scan(text, raw, BarcodeFormat.QRCode)) { activity ->
			val originalHex = activity.hex().text.toString()
			assertTrue(activity.content().isEnabled)
			activity.hex().setText("48 6F 00")
			assertFalse(activity.content().isEnabled)
			activity.hex().setText(originalHex)
			assertTrue(activity.content().isEnabled)
			assertEquals(text, activity.content().text.toString())
		}
	}

	@Test
	fun restoresBinaryContent() {
		launch(Scan("", byteArrayOf(0, 1, 2), BarcodeFormat.DataMatrix)) { activity ->
			activity.hex().setText("4F 4B")
			assertTrue(activity.content().isEnabled)
			activity.hex().setText("00 01 02")
			assertFalse(activity.content().isEnabled)
		}
	}

	@Test
	fun ignoresIncompleteBytes() {
		val text = "Hi"
		launch(Scan(text, null, BarcodeFormat.QRCode)) { activity ->
			activity.hex().setText("48 6")
			assertEquals(text, activity.content().text.toString())
			assertEquals(
				activity.getString(R.string.error_incomplete_byte),
				activity.hex().error
			)
		}
	}

	@Test
	fun doesNotUseIncompleteBytes() {
		val text = "Hi"
		launch(Scan(text, null, BarcodeFormat.QRCode)) { activity ->
			activity.hex().setText("48 6")
			activity.onOptionsItemSelected(RoboMenuItem(R.id.share))
			assertNull(shadowOf(activity).nextStartedActivity)
			activity.findViewById<View>(R.id.open).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertNull(shadowOf(activity).nextStartedActivity)
		}
	}

	private fun launchAndRecreate(
		scan: Scan,
		edit: (DecodeActivity) -> Unit,
		check: (DecodeActivity) -> Unit
	) {
		val intent = DecodeActivity.newIntent(RuntimeEnvironment.getApplication(), scan)
		Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
			val main = shadowOf(Looper.getMainLooper())
			main.idle()
			edit(it.get())
			it.recreate()
			main.idle()
			check(it.get())
		}
	}

	@Test
	fun keepsBinaryEditsOfTextWhenRecreated() {
		val binaryHex = "00 FF"
		launchAndRecreate(
			Scan("Hi", null, BarcodeFormat.QRCode),
			{ it.hex().setText(binaryHex) }
		) { activity ->
			assertEquals(binaryHex, activity.hex().text.toString())
			assertFalse(activity.content().isEnabled)
		}
	}

	@Test
	fun keepsTextEditsOfBinaryContentWhenRecreated() {
		val text = "OK"
		launchAndRecreate(
			Scan("", byteArrayOf(0, 1, 2), BarcodeFormat.DataMatrix),
			{ it.hex().setText("4F 4B") }
		) { activity ->
			assertEquals(text, activity.content().text.toString())
			assertTrue(activity.content().isEnabled)
			assertEquals("4F 4B", activity.hex().text.toString())
		}
	}

	@Test
	fun keepsTextEditsWhenRecreated() {
		val text = "Hey"
		launchAndRecreate(
			Scan("Hi", null, BarcodeFormat.QRCode),
			{ it.content().setText(text) }
		) { activity ->
			assertEquals(text, activity.content().text.toString())
			assertEquals("48 65 79", activity.hex().text.toString())
		}
	}

	@Test
	fun keepsTextEditsWithControlCharactersWhenRecreated() {
		val prefix = "0104150575203338\u001D10"
		val text = "${prefix}ABD"
		launchAndRecreate(
			Scan("${prefix}ABC", null, BarcodeFormat.DataMatrix),
			{ it.content().setText(text) }
		) { activity ->
			assertTrue(activity.content().isEnabled)
			assertEquals(text, activity.content().text.toString())
		}
	}
}
