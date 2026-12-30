package de.markusfisch.android.binaryeye.activity

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TableLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.descendants
import de.markusfisch.android.binaryeye.BOARDING_PASS
import de.markusfisch.android.binaryeye.OTP_LINK
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.actions.search.OpenOrSearchAction
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import de.markusfisch.android.binaryeye.actions.tel.TelAction
import de.markusfisch.android.binaryeye.actions.web.WebAction
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.view.hideWhileKeyboardIsOpen
import de.markusfisch.android.binaryeye.search.SearchSettings
import de.markusfisch.android.binaryeye.search.SearchTarget
import de.markusfisch.android.binaryeye.search.saveSearchTargets
import de.markusfisch.android.binaryeye.search.searchTargets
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val PLAIN_TEXT = "Some text"

// An export with the account "alice" and the secret "foobar".
private const val OTP_EXPORT =
	"otpauth-migration://offline?data=ChUKBmZvb2JhchIFYWxpY2UgASgBMAI%3D"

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
		val original = prefs.searchSettings
		prefs.searchSettings = original.copy(productDefaultId = "openfacts")
		try {
			launch("4006381333931", BarcodeFormat.EAN13) { activity ->
				assertEquals(
					"https://world.openfoodfacts.org/product/4006381333931",
					shadowOf(activity).nextStartedActivity.dataString
				)
			}
		} finally {
			prefs.searchSettings = original
		}
	}

	private fun sheetRows() = ShadowDialog.getLatestDialog()
		.findViewById<ViewGroup>(R.id.actions).children.toList()

	private fun sheetTitles() = sheetRows()
		.mapNotNull { it.findViewById<TextView>(R.id.title)?.text }

	private fun DecodeActivity.search(name: String) {
		findViewById<View>(R.id.action_search).performClick()
		shadowOf(Looper.getMainLooper()).idle()
		sheetRows().first {
			it.findViewById<TextView>(R.id.title)?.text == name
		}.performClick()
		shadowOf(Looper.getMainLooper()).idle()
	}

	@Test
	fun searchesForAnyText() {
		val engine = "DuckDuckGo"
		launch("tel:+49 123") { activity ->
			val shadow = shadowOf(activity)
			// The number itself is opened immediately.
			shadow.nextStartedActivity
			activity.search(engine)
			assertFalse("Open Facts" in sheetTitles())
			assertEquals(
				"https://duckduckgo.com/?q=tel%3A%2B49%20123",
				shadow.nextStartedActivity.dataString
			)
		}
	}

	@Test
	fun opensPaddedExportsWithTheAuthenticator() {
		launch(" $OTP_EXPORT ") { activity ->
			assertEquals(OTP_EXPORT, shadowOf(activity).nextStartedActivity.dataString)
		}
	}

	@Test
	fun asksBeforeAutomaticallySearchingForABoardingPass() {
		val original = prefs.searchSettings
		prefs.searchSettings = original.copy(defaultId = SearchSettings.GOOGLE)
		shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
		try {
			launch(BOARDING_PASS) { activity ->
				val dialog = ShadowDialog.getLatestDialog() as AlertDialog
				assertTrue(dialog.isShowing)
				dialog.getButton(AlertDialog.BUTTON_NEGATIVE).performClick()
				shadowOf(Looper.getMainLooper()).idle()
				assertNull(shadowOf(activity).nextStartedActivity)
			}
		} finally {
			prefs.searchSettings = original
		}
	}

	@Test
	fun asksBeforeSearchingForSecrets() {
		launch(OTP_LINK) { activity ->
			val shadow = shadowOf(activity)
			fun answer(button: Int): String? {
				activity.search("Google")
				(ShadowDialog.getLatestDialog() as AlertDialog)
					.getButton(button).performClick()
				shadowOf(Looper.getMainLooper()).idle()
				return shadow.nextStartedActivity?.dataString
			}
			shadow.nextStartedActivity
			assertNull(answer(AlertDialog.BUTTON_NEGATIVE))
			assertTrue(
				checkNotNull(answer(AlertDialog.BUTTON_POSITIVE))
					.endsWith(Uri.encode(OTP_LINK))
			)
		}
	}

	@Test
	@Config(sdk = [33])
	fun toolbarShowsLabelsInTooltips() {
		prefs.openImmediately = false
		launch(OTP_LINK) { activity ->
			val buttons = activity.findViewById<ViewGroup>(R.id.content_actions)
				.descendants.filterIsInstance<TextView>().toList()
			assertTrue(buttons.isNotEmpty())
			for (button in buttons) {
				assertEquals(button.text, button.tooltipText)
			}
			val open = activity.findViewById<TextView>(R.id.open)
			activity.findViewById<TextView>(R.id.content).text = PLAIN_TEXT
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				activity.getString(R.string.search_web),
				open.tooltipText
			)
		}
	}

	// The actions have a fixed size, so larger labels would be cut off.
	@Test
	fun toolbarLabelsIgnoreTheFontScale() {
		prefs.openImmediately = false
		fun labelSizes(fontScale: Float): List<Float> {
			RuntimeEnvironment.setFontScale(fontScale)
			var sizes = emptyList<Float>()
			launch(PLAIN_TEXT) { activity ->
				sizes = activity.findViewById<ViewGroup>(R.id.content_actions)
					.descendants.filterIsInstance<TextView>()
					.map { it.textSize }.toList()
			}
			return sizes
		}

		val sizes = labelSizes(1f)
		assertTrue(sizes.isNotEmpty())
		assertEquals(sizes, labelSizes(2f))
	}

	@Test
	@Config(qualifiers = "w360dp")
	fun sharesFromMenuOnNarrowScreens() = assertSharesFromMenu(true)

	@Test
	@Config(qualifiers = "w392dp")
	fun sharesFromToolbarOnOtherScreens() = assertSharesFromMenu(false)

	private fun assertSharesFromMenu(inMenu: Boolean) {
		launch(PLAIN_TEXT) { activity ->
			assertTrue(activity.isShown(R.id.action_search))
			assertEquals(!inMenu, activity.isShown(R.id.action_share))
			activity.findViewById<View>(R.id.action_more).performClick()
			assertEquals(
				inMenu,
				activity.getString(R.string.share) in sheetTitles()
			)
			assertFalse(activity.getString(R.string.action_search) in sheetTitles())
		}
	}

	@Test
	fun keepsOrderOfSections() {
		val original = prefs.searchSettings
		val application = RuntimeEnvironment.getApplication()
		val name = "Wiki"
		val link = SearchTarget.link(name, "https://example.com/")
		saveSearchTargets(application.searchTargets().reversed() + link)
		try {
			launch("4006381333931", BarcodeFormat.EAN13) {
				val titles = sheetTitles()
				assertEquals(
					titles.indexOf(name),
					application.searchTargets().count { it.productsOnly }
				)
			}
		} finally {
			prefs.searchSettings = original
		}
	}

	@Test
	fun offersProductDatabaseFirstForProducts() {
		val database = "Open Facts"
		val gtin = "4006381333931"
		launch(gtin, BarcodeFormat.EAN13) { activity ->
			assertEquals(database, sheetTitles().first())
			// Below the headline.
			sheetRows()[1].performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				"https://world.openfoodfacts.org/product/$gtin",
				shadowOf(activity).nextStartedActivity.dataString
			)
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

	private fun DecodeActivity.isShown(id: Int) = findViewById<View>(id).isShown

	private fun DecodeActivity.textsIn(id: Int) = findViewById<ViewGroup>(id)
		.descendants.filterIsInstance<TextView>().map { it.text.toString() }.toList()

	@Test
	fun showsSecretOnlyAfterTap() {
		prefs.openImmediately = false
		launch(OTP_EXPORT) { activity ->
			val secret = "MZXW6YTBOI"
			val clipboard = activity.getSystemService(
				Context.CLIPBOARD_SERVICE
			) as ClipboardManager
			val valueView = activity.findViewById<ViewGroup>(R.id.data)
				.descendants.filterIsInstance<TextView>().single {
					it.text == activity.getString(R.string.tap_to_show)
				}
			val row = valueView.parent as View
			assertFalse(secret in activity.textsIn(R.id.data_card))

			row.performClick()
			assertEquals(secret, valueView.text.toString())
			assertNull(clipboard.primaryClip)

			row.performClick()
			assertEquals(
				secret,
				clipboard.primaryClip?.getItemAt(0)?.text.toString()
			)
		}
	}

	@Test
	fun showsParsedDataWithoutRepeatingTheType() {
		val ssid = "Guests"
		launch("WIFI:S:$ssid;T:WPA;P:secret;;") { activity ->
			val texts = activity.textsIn(R.id.data_card)
			assertTrue(activity.isShown(R.id.data_card))
			assertEquals(
				listOf(R.string.section_parsed_data, R.string.tap_to_copy)
					.map(activity::getString),
				texts.first().lines()
			)
			assertEquals(1, texts.count { it == ssid })
			assertEquals(activity.getString(R.string.parsed_type_wifi_network), activity.title)
			assertFalse(activity.title in texts)
		}
	}

	@Test
	fun showsOnlyChecksumForPlainTextWithoutMetaData() {
		val checksum = prefs.showChecksum
		prefs.showChecksum = "CRC4"
		prefs.showMetaData = false
		try {
			launch("Just text") { activity ->
				assertFalse(activity.isShown(R.id.data_card))
				val crc = activity.getString(R.string.crc4)
				assertTrue(activity.textsIn(R.id.meta).any { it.startsWith(crc) })
			}
		} finally {
			prefs.showChecksum = checksum
			prefs.showMetaData = true
		}
	}

	@Test
	fun keepsParsedDataWhileEditing() {
		val content = "WIFI:S:Guests;T:WPA;P:secret;;"
		launch(content) { activity ->
			val view = activity.findViewById<TextView>(R.id.content)
			view.text = "WIF"
			shadowOf(Looper.getMainLooper()).idle()
			assertTrue(activity.isShown(R.id.data_card))
			view.text = content
			shadowOf(Looper.getMainLooper()).idle()
			assertTrue(activity.isShown(R.id.data_card))
		}
	}

	@Test
	fun hidesActionsWhileKeyboardIsOpen() {
		launch("Just text") { activity ->
			fun actionsShownAbove(keyboardHeight: Int): Boolean {
				activity.findViewById<View>(R.id.content_actions).hideWhileKeyboardIsOpen(
					WindowInsetsCompat.Builder().setInsets(
						WindowInsetsCompat.Type.ime(),
						Insets.of(0, 0, 0, keyboardHeight)
					).build()
				)
				return activity.isShown(R.id.content_actions)
			}
			assertFalse(actionsShownAbove(500))
			assertTrue(actionsShownAbove(0))
		}
	}

	@Test
	fun showsFormatAboveInformation() {
		launch("Just text", BarcodeFormat.QRCode) { activity ->
			assertEquals(
				listOf(
					BarcodeFormat.QRCode.name.prettifyFormatName(),
					activity.getString(R.string.section_meta)
				),
				activity.findViewById<TextView>(R.id.meta_headline).text.lines()
			)
		}
	}

	@Test
	fun opensContentUnlessItWasClosedAndIsParsed() {
		val text = "Just text"
		val parsed = "WIFI:S:Guests;T:WPA;P:secret;;"
		launch(parsed) { activity ->
			assertTrue(activity.isShown(R.id.content))
			activity.findViewById<View>(R.id.content_headline).performClick()
			assertFalse(activity.isShown(R.id.content))
		}
		try {
			launch(text) { activity ->
				assertTrue(activity.isShown(R.id.content))
			}
			// Opening it for the text didn't change what is remembered.
			launch(parsed) { activity ->
				assertFalse(activity.isShown(R.id.content))
				activity.findViewById<View>(R.id.content_headline).performClick()
				assertTrue(activity.isShown(R.id.content))
			}
		} finally {
			prefs.setSectionCollapsed("content", false)
		}
	}

	@Test
	fun showsAndCopiesWholeChecksum() {
		val checksum = prefs.showChecksum
		prefs.showChecksum = "SHA256"
		try {
			launch("Just text") { activity ->
				val meta = activity.findViewById<TableLayout>(R.id.meta)
				val value = (meta.children.last() as ViewGroup).children.last() as TextView
				assertTrue(value.text.matches(Regex("[0-9a-fA-F]{64}")))
				assertTrue(meta.isColumnShrinkable(1))
			}
		} finally {
			prefs.showChecksum = checksum
		}
	}

	@Test
	fun followsEditedContent() {
		launch("Just text") { activity ->
			fun assertShows(content: String, titleResId: Int, action: Action) {
				activity.findViewById<TextView>(R.id.content).text = content
				shadowOf(Looper.getMainLooper()).idle()
				assertEquals(activity.getString(titleResId), activity.title)
				assertEquals(
					activity.getString(action.titleResId),
					activity.findViewById<TextView>(R.id.open).text.toString()
				)
			}
			assertFalse(activity.isShown(R.id.data_card))
			assertShows("https://example.com/path", R.string.parsed_type_url, WebAction)
			assertTrue(activity.isShown(R.id.data_card))
			assertShows("http://192.168.0.1/login", R.string.parsed_type_url, WebAction)
			assertShows("HTTPS://EXAMPLE.COM/PATH", R.string.parsed_type_url, WebAction)
			assertShows("tel:+49123456", R.string.template_phone, TelAction)
			assertShows("Other text", R.string.template_text, OpenOrSearchAction)
		}
	}

	@Test
	@Config(qualifiers = "w392dp")
	fun sharesMedicationPlanInsteadOfSearching() {
		val plan = "<MP v=\"028\"><P g=\"Michaela\" f=\"Musterhausen\"/></MP>"
		launch(plan) { activity ->
			// It's opened immediately.
			val intent = shadowOf(activity).nextStartedActivity
			assertEquals(Intent.ACTION_SEND, intent.action)
			assertEquals(plan, intent.getStringExtra(Intent.EXTRA_TEXT))
			assertFalse(activity.isShown(R.id.action_share))
			activity.findViewById<TextView>(R.id.content).text = "Other text"
			assertTrue(activity.isShown(R.id.action_share))
		}
	}

	@Test
	fun opensLinksWithScheme() {
		val host = "ftp.example.com"
		val redirect = "example.com/?to=https://example.org"
		launch("Just text") { activity ->
			mapOf(
				"HTTPS://EXAMPLE.COM/PATH" to "https://EXAMPLE.COM/PATH",
				"url:HTTPS://EXAMPLE.COM" to "https://EXAMPLE.COM",
				host to "http://$host",
				redirect to "http://$redirect"
			).forEach { (content, opened) ->
				activity.findViewById<TextView>(R.id.content).text = content
				activity.findViewById<View>(R.id.open).performClick()
				shadowOf(Looper.getMainLooper()).idle()
				assertEquals(opened, shadowOf(activity).nextStartedActivity?.dataString)
			}
		}
	}
}
