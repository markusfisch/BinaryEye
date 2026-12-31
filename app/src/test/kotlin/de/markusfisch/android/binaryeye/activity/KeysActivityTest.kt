package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.children
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.SealInput
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.FlippedBits
import de.markusfisch.android.binaryeye.keys.KeyRing
import de.markusfisch.android.binaryeye.keys.curveNames
import de.markusfisch.android.binaryeye.keys.toPem
import de.markusfisch.android.binaryeye.keys.writePkcs12
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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

@RunWith(RobolectricTestRunner::class)
// High enough to show all rows.
@Config(qualifiers = "w400dp-h3000dp")
class KeysActivityTest {
	private val context = RuntimeEnvironment.getApplication()
	private val originalProtection = KeyRing.defaultProtection
	private val showRecreation = prefs.showRecreation
	private val keyRing by lazy { KeyRing(context) }
	private val keyPair = EcKeyPair.generate(curveNames.first())
	private val certificate = keyPair.createCertificate("DE", "XY", 5)

	@Before
	fun prepare() {
		// The native library isn't available.
		prefs.showRecreation = false
		KeyRing.defaultProtection = FlippedBits
	}

	@After
	fun restore() {
		prefs.showRecreation = showRecreation
		KeyRing.defaultProtection = originalProtection
	}

	private inline fun <reified T : Activity> launch(
		intent: Intent = Intent(context, T::class.java),
		block: (T) -> Unit
	) = Robolectric.buildActivity(T::class.java, intent).setup().use {
		settle()
		block(it.get())
	}

	// Waits for other threads too.
	private fun settle() = waitFor { true }

	private fun waitFor(condition: () -> Boolean) {
		repeat(100) {
			shadowOf(Looper.getMainLooper()).idle()
			if (it > 4 && condition()) {
				return
			}
			Thread.sleep(20)
		}
	}

	private fun Activity.texts() = findViewById<View>(R.id.rows).texts()

	private fun View.texts(): List<String> = when (this) {
		is TextView -> listOf(text.toString())
		is android.view.ViewGroup -> children.flatMap { it.texts() }.toList()
		else -> emptyList()
	}

	private fun dialog() = ShadowDialog.getLatestDialog() as AlertDialog

	private fun confirm() {
		dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick()
		settle()
	}

	private fun View.enter(id: Int, text: String) =
		findViewById<EditText>(id).setText(text)

	private fun dialogView() = checkNotNull(dialog().window).decorView

	@Test
	fun listsKeys() {
		keyRing.add(PAIR_NAME, keyPair, certificate)
		launch<KeysActivity> {
			waitFor { PAIR_NAME in it.texts() }
			val texts = it.texts()
			assertTrue(PAIR_NAME in texts)
			assertTrue(context.getString(R.string.keys_none) in texts)
			assertTrue(context.getString(R.string.master_list_german) in texts)
		}
	}

	@Test
	fun importsScannedCertificate() {
		val intent = KeysActivity.newIntent(
			context,
			certificate.toPem().toByteArray()
		)
		launch<KeysActivity>(intent) {
			// Nothing is trusted without asking.
			assertTrue(keyRing.entries().isEmpty())
			dialogView().enter(R.string.search_link_name, "")
			confirm()
			assertTrue(keyRing.entries().isEmpty())
			dialogView().enter(R.string.search_link_name, OTHER_NAME)
			confirm()
			val entry = keyRing.entries().single()
			assertEquals(OTHER_NAME, entry.name)
			assertEquals(certificate, entry.certificate)
		}
	}

	@Test
	fun asksForPassword() {
		val intent = KeysActivity.newIntent(
			context,
			writePkcs12(PAIR_NAME, keyPair, certificate, PASSWORD)
		)
		launch<KeysActivity>(intent) {
			for (password in listOf("wrong", PASSWORD)) {
				dialogView().enter(R.string.wifi_password, password)
				confirm()
				waitFor { false }
			}
			confirm()
			assertTrue(keyRing.entries().single().isKeyPair)
		}
	}

	@Test
	fun createsKeyPair() = launch<CreateKeyActivity> {
		val rows = it.findViewById<View>(R.id.rows)
		val button = it.findViewById<View>(R.id.list_action)
		rows.enter(R.string.search_link_name, PAIR_NAME)
		rows.enter(R.string.key_country, "D")
		rows.enter(R.string.key_signer, "x1")
		button.performClick()
		settle()
		assertTrue(keyRing.entries().isEmpty())
		rows.enter(R.string.key_country, "de")
		button.performClick()
		waitFor { it.isFinishing }
		assertTrue(it.isFinishing)
		assertEquals(PAIR_NAME, keyRing.entries().single().name)
	}

	@Test
	fun showsAndRemovesKeyPair() {
		keyRing.add(PAIR_NAME, keyPair, certificate)
		val id = keyRing.entries().single().id
		launch<KeyActivity>(KeyActivity.newIntent(context, id)) {
			assertTrue("DEXY" in it.texts())
			assertTrue(context.getString(R.string.key_back_up) in it.texts())
			it.findViewById<View>(R.id.rows).rowOf(R.string.action_remove)
				.performClick()
			confirm()
			assertTrue(it.isFinishing)
			assertTrue(keyRing.entries().isEmpty())
		}
	}

	private fun View.rowOf(titleResId: Int): View {
		val views = ArrayList<View>()
		findViewsWithText(
			views,
			context.getString(titleResId),
			View.FIND_VIEWS_WITH_TEXT
		)
		return views.first().parent.parent as View
	}

	@Test
	fun createsAndVerifiesSeal() {
		keyRing.add(PAIR_NAME, keyPair, certificate)
		var seal: Intent? = null
		launch<CreateSealActivity> {
			it.findViewById<EditText>(SealInput.DOCUMENT_NUMBER.labelResId)
				.setText("ab123456")
			it.findViewById<View>(R.id.list_action).performClick()
			waitFor {
				seal = shadowOf(it).nextStartedActivity ?: seal
				seal != null
			}
		}
		val text = checkNotNull(seal?.getStringExtra("content_text"))
		assertStatus(text, R.string.seal_verified_by_added_key, false)
		keyRing.remove(keyRing.entries().single().id)
		assertStatus(text, R.string.seal_unverifiable, true)
	}

	private fun assertStatus(
		text: String,
		titleResId: Int,
		canAddCertificate: Boolean
	) = launch<DecodeActivity>(
		DecodeActivity.newIntent(
			context,
			Scan(text, null, BarcodeFormat.DataMatrix)
		)
	) {
		val card = it.findViewById<View>(R.id.seal_status)
		assertTrue(card.isVisible)
		assertEquals(
			context.getString(titleResId),
			card.findViewById<TextView>(R.id.seal_title).text.toString()
		)
		val button = card.findViewById<View>(R.id.add_certificate)
		assertEquals(canAddCertificate, button.isVisible)
	}

	@Test
	fun hidesStatusForOtherContents() = launch<DecodeActivity>(
		DecodeActivity.newIntent(context, Scan("Hello", null, BarcodeFormat.QRCode))
	) {
		assertFalse(it.findViewById<View>(R.id.seal_status).isVisible)
	}

	@Test
	fun showsMasterList() = launch<MasterListActivity> {
		val title = context.getString(R.string.master_list_state)
		waitFor { title in it.texts() }
		assertTrue(title in it.texts())
		assertNotNull(it.findViewById(R.id.checked))
	}

	private companion object {
		const val PAIR_NAME = "my key pair"
		const val OTHER_NAME = "somebody"
		const val PASSWORD = "secret"
	}
}
