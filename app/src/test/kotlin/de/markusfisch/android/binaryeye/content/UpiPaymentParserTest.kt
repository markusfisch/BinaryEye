package de.markusfisch.android.binaryeye.content

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.payment.PaymentAction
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

private const val SCHEME = "upi"
private const val PATH = "://pay?"
private const val ADDRESS = "nadeem@npci"
private const val OTHER_ADDRESS = "other@bank"
private const val REFERENCE = "4894398cndhcd23"
private const val URL = "https://mystar.com/orderid=9298yw89e8973e87389e78923ue892"

// Based on the examples of the specification.
private const val CODE = "$SCHEME${PATH}pa=$ADDRESS&pn=nadeem%20chinna" +
		"&mc=0000&tr=$REFERENCE&tn=Pay%20to%20mystar%20store&am=10" +
		"&mam=null&cu=INR&url=$URL"

@RunWith(RobolectricTestRunner::class)
class UpiPaymentParserTest {
	private val context =
		Robolectric.buildActivity(Activity::class.java).get()
	private val payment = UpiPayment(
		name = "nadeem chinna",
		address = ADDRESS,
		amount = "10",
		currency = "INR",
		note = "Pay to mystar store",
		reference = REFERENCE,
		url = URL
	)

	@Test
	fun parsesPayment() {
		assertEquals(payment, UpiPaymentParser.parse(CODE))
		assertEquals(
			payment,
			UpiPaymentParser.parse(CODE.replace("&cu=INR", ""))
		)
		assertEquals(
			UpiPayment(null, ADDRESS, null, null, null, null, null),
			UpiPaymentParser.parse("UPI://PAY?PA=$ADDRESS")
		)
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			"$SCHEME$PATH",
			"$SCHEME${PATH}pn=$ADDRESS",
			"$SCHEME${PATH}pa=nadeem",
			"https${PATH}pa=$ADDRESS"
		)) {
			assertNull(text, UpiPaymentParser.parse(text))
		}
	}

	@Test
	fun rejectsRepeatedParametersWithoutOpeningTheLink() {
		for (extra in listOf("pa=$OTHER_ADDRESS", "am=20", "AM=", "p%61=$OTHER_ADDRESS", "pn=Jane")) {
			val text = "$CODE&$extra"
			val bytes = text.toByteArray()
			assertNull(text, UpiPaymentParser.parse(text))
			assertFalse(PaymentAction.canExecuteOn(bytes))
			val action = ActionRegistry.getAction(bytes)
			assertFalse(runBlocking { action.execute(context, bytes) })
			assertFalse(runBlocking { PaymentAction.execute(context, bytes) })
			assertNull(shadowOf(context).nextStartedActivity)
		}
	}

	@Test
	fun showsAndOpensPayment() {
		val text = CODE.replace(SCHEME, SCHEME.uppercase())
		val bytes = text.toByteArray()
		val parsed = parseData(context, text, bytes, "QRCode")

		assertEquals(ParsedContentType.UPI_PAYMENT, parsed.type)
		assertEquals(payment.name, parsed.valueFor(R.string.epc_name))
		assertEquals(ADDRESS, parsed.valueFor(R.string.emv_account))
		assertSame(PaymentAction, ActionRegistry.getAction(bytes))

		shadowOf(RuntimeEnvironment.getApplication()).checkActivities(true)
		assertFalse(runBlocking { PaymentAction.execute(context, bytes) })

		val app = ComponentName("com.example.payment", "Pay")
		shadowOf(context.packageManager).run {
			addActivityIfNotPresent(app)
			addIntentFilterForActivity(
				app,
				IntentFilter(Intent.ACTION_VIEW).apply {
					addCategory(Intent.CATEGORY_DEFAULT)
					addDataScheme(SCHEME)
				}
			)
		}
		assertTrue(runBlocking { PaymentAction.execute(context, bytes) })
		assertEquals(
			CODE,
			shadowOf(context).nextStartedActivity.dataString
		)
	}
}
