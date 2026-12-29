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

private const val SCHEME = "bitcoin:"

// The address of the first block.
private const val ADDRESS = "1A1zP1eP5QGefi2DMPTfTL5SLmv7DivfNa"
private const val LINK = "$SCHEME$ADDRESS"
private const val NAME = "Luke-Jr"
private const val AMOUNT = "20.3"
private const val INVOICE = "LNBC420BOGUSINVOICE"

@RunWith(RobolectricTestRunner::class)
class BitcoinPaymentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val payment =
		BitcoinPayment(null, ADDRESS, null, null, emptyMap())

	@Test
	fun parsesPayment() {
		val lightning = mapOf(BitcoinPaymentParser.LIGHTNING to INVOICE)
		mapOf(
			LINK to payment,
			"$LINK?amount=$AMOUNT&label=$NAME" to
					payment.copy(name = NAME, amount = AMOUNT),
			"$LINK?message=Donation%20for%20project" to
					payment.copy(message = "Donation for project"),
			"$LINK?amount=50,000.00" to payment,
			"${LINK.replace(SCHEME, SCHEME.uppercase())}?AMOUNT=$AMOUNT" to
					payment.copy(amount = AMOUNT),
			"$LINK?lightning=$INVOICE" to
					payment.copy(alternatives = lightning),
			"$SCHEME?lightning=$INVOICE" to
					payment.copy(address = null, alternatives = lightning)
		).forEach { (link, expected) ->
			assertEquals(link, expected, BitcoinPaymentParser.parse(link))
		}
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			ADDRESS,
			SCHEME,
			"$SCHEME?amount=$AMOUNT",
			"${SCHEME}is a currency"
		)) {
			assertNull(text, BitcoinPaymentParser.parse(text))
		}
	}

	@Test
	fun rejectsRepeatedUniqueParameters() {
		for (query in listOf(
			"amount=1&amount=$AMOUNT",
			"amount=$AMOUNT&AMOUNT=",
			"label=$NAME&l%61bel=Matt",
			"message=A&message=B",
			"pop=a%3a&req-pop=b%3a"
		)) {
			val link = "$LINK?$query"
			assertNull(link, BitcoinPaymentParser.parse(link))
			assertFalse(link, opens(link))
		}
	}

	// As in BIP 321.
	@Test
	fun opensLinksWithRepeatedPaymentInstructions() {
		for (link in listOf(
			"$SCHEME?bc=bc1qufgy354j3kmvuch987xe4s40836x3h0lg8f5nq" +
					"&bc=bc1p5swkugezn97763tl0yty6556856uug0q6jflljvep9m4p7339x5qzyrh4q",
			"$LINK?lightning=$INVOICE&lightning=$INVOICE",
			"$LINK?unknown=1&unknown=2"
		)) {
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
		val text = "$LINK?amount=$AMOUNT&label=$NAME"
		val bytes = text.toByteArray()
		val parsed = parseData(context, text, bytes, "QRCode")

		assertEquals(ParsedContentType.BITCOIN_PAYMENT, parsed.type)
		assertEquals(NAME, parsed.valueFor(R.string.epc_name))
		assertEquals(AMOUNT, parsed.valueFor(R.string.epc_amount))
		assertEquals(ADDRESS, parsed.valueFor(R.string.emv_account))
		assertSame(PaymentAction, ActionRegistry.getAction(bytes))
	}
}
