package de.markusfisch.android.binaryeye.content

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.esim.EsimAction
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

private const val SERVER = "SMDP.EXAMPLE.COM"
private const val TOKEN = "04386-AGYFT-A74Y8-3F815"
private const val OID = "1.3.6.1.4.1.31746"
private const val PREFIX = "LPA:1$"
private const val CODE = "$PREFIX$SERVER$$TOKEN"

@RunWith(RobolectricTestRunner::class)
class EsimParserTest {
	private val context =
		Robolectric.buildActivity(Activity::class.java).get()
	private val esim = EsimActivation(SERVER, TOKEN, null, false)

	// The examples of SGP.22.
	@Test
	fun parsesActivationCodes() {
		mapOf(
			CODE to esim,
			"$CODE$$1" to esim.copy(needsConfirmationCode = true),
			"$CODE$$OID$1" to esim.copy(
				serverOid = OID,
				needsConfirmationCode = true
			),
			"$CODE$$OID" to esim.copy(serverOid = OID),
			"$PREFIX$SERVER$$$OID" to esim.copy(
				matchingId = null,
				serverOid = OID
			),
			"$CODE$$OID$\$A14D8-971" to esim.copy(serverOid = OID)
		).forEach { (code, expected) ->
			assertEquals(code, expected, EsimParser.parse(code))
		}
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			"LPA:2$$SERVER$$TOKEN",
			"$PREFIX$",
			"$PREFIX$TOKEN",
			"$SERVER$$TOKEN"
		)) {
			assertNull(text, EsimParser.parse(text))
		}
	}

	@Test
	fun showsAndInstallsEsim() {
		val text = "$CODE$$1"
		val bytes = text.toByteArray()
		val parsed = parseData(context, text, bytes, "QRCode")

		assertEquals(ParsedContentType.ESIM, parsed.type)
		assertEquals(TOKEN, parsed.valueFor(R.string.esim_activation_code))
		assertEquals(
			context.getString(R.string.esim_required),
			parsed.valueFor(R.string.esim_confirmation_code)
		)
		assertSame(EsimAction, ActionRegistry.getAction(bytes))

		// Never falls back to a browser.
		shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
		assertFalse(runBlocking { EsimAction.execute(context, bytes) })

		val setup = ComponentName("com.google.android.gms", "Setup")
		shadowOf(context.packageManager).run {
			addActivityIfNotPresent(setup)
			addIntentFilterForActivity(
				setup,
				IntentFilter(Intent.ACTION_VIEW).apply {
					addCategory(Intent.CATEGORY_DEFAULT)
					addDataScheme("https")
				}
			)
		}
		assertTrue(runBlocking { EsimAction.execute(context, bytes) })
		val intent = shadowOf(context).nextStartedActivity
		assertEquals(setup.packageName, intent.`package`)
		assertEquals(text, intent.data?.getQueryParameter("carddata"))
	}
}
