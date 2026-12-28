package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.TextView
import com.google.android.material.bottomsheet.BottomSheetDialog
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ReplayScans
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class ResultSheetActivityTest {
	private val main = shadowOf(Looper.getMainLooper())

	@After
	fun reset() {
		prefs.showResultSheet = true
		prefs.openImmediately = false
	}

	private fun launch(
		text: String,
		raw: ByteArray? = null,
		replayScans: List<Scan> = emptyList(),
		block: (ActivityController<ResultSheetActivity>, BottomSheetDialog) -> Unit
	) {
		val intent = DecodeActivity.newIntent(
			RuntimeEnvironment.getApplication(),
			Scan(text, raw, BarcodeFormat.QRCode),
			replayScans = replayScans
		)
		Robolectric.buildActivity(ResultSheetActivity::class.java, intent).setup().use {
			main.idle()
			block(it, ShadowDialog.getLatestDialog() as BottomSheetDialog)
		}
	}

	private fun BottomSheetDialog.text(id: Int) =
		findViewById<TextView>(id)?.text.toString()

	private fun startedAfterScan(): String? {
		Robolectric.buildActivity(PreferencesActivity::class.java).setup().use {
			it.get().showResult(Scan("Hi", null, BarcodeFormat.QRCode), "Hi")
			return shadowOf(it.get()).nextStartedActivity.component?.className
		}
	}

	@Test
	fun opensSheetUnlessItIsSkipped() {
		assertEquals(ResultSheetActivity::class.java.name, startedAfterScan())
		prefs.showResultSheet = false
		assertEquals(DecodeActivity::class.java.name, startedAfterScan())
		prefs.showResultSheet = true
		prefs.openImmediately = true
		assertEquals(DecodeActivity::class.java.name, startedAfterScan())
	}

	@Test
	fun showsHostAndOpensLink() {
		val host = "www.example.org"
		val url = "https://$host/menu"
		launch(url) { controller, dialog ->
			assertEquals(host, dialog.text(R.id.heading))
			assertEquals(url, dialog.text(R.id.content))
			assertEquals(
				View.GONE,
				dialog.findViewById<View>(R.id.url_warning)?.visibility
			)
			dialog.findViewById<View>(R.id.open)?.performClick()
			main.idle()
			val started = shadowOf(controller.get()).nextStartedActivity
			assertEquals(Intent.ACTION_VIEW, started.action)
			assertEquals(url, started.dataString)
		}
	}

	@Test
	fun warnsAboutDeceptiveLink() {
		val host = "attacker.example"
		launch("https://bank.example@$host/") { _, dialog ->
			assertEquals(host, dialog.text(R.id.heading))
			assertTrue(dialog.text(R.id.url_warning).contains(host))
		}
	}

	@Test
	fun offersToSaveBinaryContent() {
		launch("", byteArrayOf(0, 1, 2)) { controller, dialog ->
			assertEquals("000102", dialog.text(R.id.content))
			assertEquals(
				controller.get().getString(R.string.save_in_downloads),
				dialog.text(R.id.open)
			)
		}
	}

	@Test
	fun keepsPartsOfSequenceForDetails() {
		val parts = listOf("a", "b").map { Scan(it, null, BarcodeFormat.QRCode) }
		launch("ab", replayScans = parts) { controller, dialog ->
			dialog.findViewById<View>(R.id.details)?.performClick()
			main.idle()
			val started = shadowOf(controller.get()).nextStartedActivity
			assertEquals(DecodeActivity::class.java.name, started.component?.className)
			assertTrue(controller.get().isFinishing)
			controller.pause().stop().destroy()
			assertEquals(
				parts.size,
				ReplayScans.get(started.getStringExtra(DecodeActivity.SEQUENCE_SCANS)).size
			)
		}
	}

	@Test
	fun closesWithSheetButSurvivesRotation() {
		launch("Hi") { controller, _ ->
			controller.recreate()
			main.idle()
			assertFalse(controller.get().isFinishing)
			val dialog = ShadowDialog.getLatestDialog()
			assertNotNull(dialog)
			assertTrue(dialog.isShowing)
			dialog.dismiss()
			main.idle()
			assertTrue(controller.get().isFinishing)
		}
	}
}
