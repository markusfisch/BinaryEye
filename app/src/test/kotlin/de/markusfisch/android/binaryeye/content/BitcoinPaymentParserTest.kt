package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.payment.PaymentAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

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
