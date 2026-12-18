package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.TextView
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.database.Scan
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

@RunWith(RobolectricTestRunner::class)
class DecodeActivityTest {
	private var showRecreation = false

	@Before
	fun openImmediately() {
		prefs.openImmediately = true
		// Recreating the barcode needs the native library.
		showRecreation = prefs.showRecreation
		prefs.showRecreation = false
	}

	@After
	fun reset() {
		prefs.openImmediately = false
		prefs.showRecreation = showRecreation
	}

	private fun launch(
		text: String,
		format: BarcodeFormat = BarcodeFormat.QRCode,
		block: (DecodeActivity) -> Unit
	) {
		val intent = DecodeActivity.newIntent(
			RuntimeEnvironment.getApplication(),
			Scan(text, null, format)
		)
		Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
			shadowOf(Looper.getMainLooper()).idle()
			block(it.get())
		}
	}

	@Test
	fun warnsAboutDeceptiveLinkAndDoesNotOpenIt() {
		launch("https://bank.example.com@xn--pple-43d.com/login") { activity ->
			val warning = activity.findViewById<TextView>(R.id.url_warning)
			assertEquals(View.VISIBLE, warning.visibility)
			assertTrue(warning.text.contains("xn--pple-43d.com"))
			assertNull(shadowOf(activity).nextStartedActivity)
		}
	}

	@Test
	fun opensHarmlessLinkImmediately() {
		val url = "https://example.com/"
		launch(url) { activity ->
			val warning = activity.findViewById<TextView>(R.id.url_warning)
			assertEquals(View.GONE, warning.visibility)
			val started = shadowOf(activity).nextStartedActivity
			assertEquals(Intent.ACTION_VIEW, started.action)
			assertEquals(url, started.dataString)
		}
	}

	@Test
	fun opensLinkImmediatelyOnlyOnce() {
		val url = "https://example.com/"
		val intent = DecodeActivity.newIntent(
			RuntimeEnvironment.getApplication(),
			Scan(url, null, BarcodeFormat.QRCode)
		)
		Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
			val main = shadowOf(Looper.getMainLooper())
			main.idle()
			assertEquals(url, shadowOf(it.get()).nextStartedActivity.dataString)
			it.recreate()
			main.idle()
			assertNull(shadowOf(it.get()).nextStartedActivity)
		}
	}

	@Test
	fun opensInsecureLinkImmediatelyButShowsWarning() {
		launch("http://example.com/") { activity ->
			val warning = activity.findViewById<TextView>(R.id.url_warning)
			assertEquals(View.VISIBLE, warning.visibility)
			assertEquals(
				Intent.ACTION_VIEW,
				shadowOf(activity).nextStartedActivity.action
			)
		}
	}

	@Test
	fun opensProductPageForGtin() {
		prefs.productLookupUrl = "https://world.openfoodfacts.org/product/"
		try {
			launch("4006381333931", BarcodeFormat.EAN13) { activity ->
				assertEquals(
					"https://world.openfoodfacts.org/product/4006381333931",
					shadowOf(activity).nextStartedActivity.dataString
				)
			}
		} finally {
			prefs.productLookupUrl = ""
		}
	}

	@Test
	fun staysOpenWhenPausedAfterAnotherScreenOpenedAction() {
		val url = "https://example.com/"
		prefs.closeAutomatically = true
		try {
			// Opens the link right away, which used to mark the action
			// as executed for every later screen.
			launch(url) {}
			prefs.openImmediately = false
			val intent = DecodeActivity.newIntent(
				RuntimeEnvironment.getApplication(),
				Scan(url, null, BarcodeFormat.QRCode)
			)
			Robolectric.buildActivity(DecodeActivity::class.java, intent).setup().use {
				shadowOf(Looper.getMainLooper()).idle()
				it.pause()
				assertFalse(it.get().isFinishing)
			}
		} finally {
			prefs.closeAutomatically = false
		}
	}
}
