package de.markusfisch.android.binaryeye.content

import android.app.Activity
import android.content.Context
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

private const val SCHEME = "nano:"
private const val ADDRESS =
	"nano_3t6k35gi95xu6tergt6p69ck76ogmitsa8mnijtpxm9fkcm736xtoncuohr3"
private const val LINK = "$SCHEME$ADDRESS"
private const val NAME = "Coffee"

// 1.5 XNO in raw, the unit of the amount in a link.
private const val RAW = "1500000000000000000000000000000"
private const val AMOUNT = "1.5"

@RunWith(RobolectricTestRunner::class)
class NanoPaymentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val payment = NanoPayment(null, ADDRESS, null, null)

	@Test
	fun parsesPayment() {
		val legacy = ADDRESS.replace("nano_", "xrb_")
		mapOf(
			LINK to payment,
			"$LINK?amount=$RAW&label=$NAME" to
					payment.copy(name = NAME, amount = AMOUNT),
			"$LINK?message=Thanks%20for%20the%20coffee" to
					payment.copy(message = "Thanks for the coffee"),
			"$SCHEME$legacy" to payment.copy(address = legacy),
			LINK.uppercase() to payment,
			"$LINK?AMOUNT=$RAW" to payment.copy(amount = AMOUNT),
			// Not raw, so not an amount to show.
			"$LINK?amount=1.5" to payment,
			"$LINK?amount=-1" to payment
		).forEach { (link, expected) ->
			assertEquals(link, expected, NanoPaymentParser.parse(link))
		}
	}

	@Test
	fun convertsRawToXno() {
		mapOf(
			"1000000000000000000000000000000" to "1",
			"1" to "0.000000000000000000000000000001",
			"1000000000000000000000000" to "0.000001",
			"0" to "0",
			"340282366920938463463374607431768211455" to
					"340282366.920938463463374607431768211455"
		).forEach { (raw, xno) ->
			assertEquals(raw, xno, NanoPaymentParser.rawToXno(raw))
		}
		assertNull(NanoPaymentParser.rawToXno("1".repeat(40)))
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			ADDRESS,
			SCHEME,
			"$SCHEME?amount=$RAW",
			"${SCHEME}is a currency",
			// One character short, then 0, 2, l and v that aren't in
			// the alphabet.
			LINK.dropLast(1),
			LINK.dropLast(1) + "0",
			LINK.dropLast(1) + "2",
			LINK.dropLast(1) + "l",
			LINK.dropLast(1) + "v",
			// Only 1 and 3 can start the key.
			LINK.replace("nano_3", "nano_4"),
			"bitcoin:$ADDRESS"
		)) {
			assertNull(text, NanoPaymentParser.parse(text))
		}
	}

	@Test
	fun rejectsRepeatedUniqueParameters() {
		for (query in listOf(
			"amount=1&amount=$RAW",
			"amount=$RAW&AMOUNT=",
			"label=$NAME&l%61bel=Tea",
			"message=A&message=B"
		)) {
			val link = "$LINK?$query"
			assertNull(link, NanoPaymentParser.parse(link))
			assertFalse(link, opens(link))
		}
	}

	@Test
	fun opensPaymentLinks() {
		for (link in listOf(LINK, "$LINK?amount=$RAW&label=$NAME")) {
			assertTrue(link, opens(link))
		}
	}

	private fun opens(link: String): Boolean {
		val activity = Robolectric.buildActivity(Activity::class.java).get()
		val bytes = link.toByteArray()
		val opened = runBlocking {
			ActionRegistry.getAction(bytes).execute(activity, bytes)
		}
		assertEquals(
			link.takeIf { opened },
			shadowOf(activity).nextStartedActivity?.dataString
		)
		return opened
	}

	@Test
	fun showsPayment() {
		val text = "$LINK?amount=$RAW&label=$NAME&message=Thanks"
		val bytes = text.toByteArray()
		val parsed = parseData(context, text, bytes, "QRCode")

		assertEquals(ParsedContentType.NANO_PAYMENT, parsed.type)
		assertEquals(NAME, parsed.valueFor(R.string.epc_name))
		assertEquals(AMOUNT, parsed.valueFor(R.string.epc_amount))
		assertEquals(
			NanoPaymentParser.CURRENCY,
			parsed.valueFor(R.string.emv_currency)
		)
		assertEquals("Thanks", parsed.valueFor(R.string.epc_text))
		assertEquals(ADDRESS, parsed.valueFor(R.string.emv_account))
		assertSame(PaymentAction, ActionRegistry.getAction(bytes))
	}
}
