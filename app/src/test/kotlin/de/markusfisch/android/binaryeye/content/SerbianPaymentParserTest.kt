package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val ACCOUNT = "R:840000000095584510"
private const val NAME = "Čigra doo\nLeskovac"
private const val AMOUNT = "I:RSD1025,1"
private const val PAYER = "Petar Petrović\nBeograd"
private const val PAYMENT_CODE = "221"
private const val PURPOSE = "Račun 12"
private const val REFERENCE = "9714123412"
private const val CODE = "K:PR|V:01|C:1|$ACCOUNT|N:$NAME|$AMOUNT" +
		"|P:$PAYER|SF:$PAYMENT_CODE|S:$PURPOSE|RO:$REFERENCE"

@RunWith(RobolectricTestRunner::class)
class SerbianPaymentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	// With the values from the recommendations of the National Bank.
	private val payment = SerbianPayment(
		name = NAME,
		account = "840-955845-10",
		amount = "1025,10",
		currency = "RSD",
		payer = PAYER,
		paymentCode = PAYMENT_CODE,
		purpose = PURPOSE,
		reference = REFERENCE
	)

	@Test
	fun parsesPayment() {
		mapOf(
			CODE to payment,
			CODE.replace(ACCOUNT, "R:165000000000005574") to
					payment.copy(account = "165-55-74"),
			CODE.replace(ACCOUNT, "R:310123456789121186") to
					payment.copy(account = "310-1234567891211-86"),
			CODE.replace(AMOUNT, "I:RSD1025,") to
					payment.copy(amount = "1025,00"),
			CODE.replace("|$AMOUNT", "") to
					payment.copy(amount = null, currency = null)
		).forEach { (code, expected) ->
			assertEquals(code, expected, SerbianPaymentParser.parse(code))
		}
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			"K:PR|",
			CODE.drop(1),
			CODE.replace("V:01", "V:1"),
			CODE.replace(ACCOUNT, "R:840-955845-10"),
			CODE.replace(NAME, "")
		)) {
			assertNull(text, SerbianPaymentParser.parse(text))
		}
	}

	@Test
	fun showsPayment() {
		val parsed = parseData(context, CODE, CODE.toByteArray(), "QRCode")

		assertEquals(ParsedContentType.SERBIAN_PAYMENT, parsed.type)
		assertEquals(NAME, parsed.getContentPreview(CODE, ByteArray(0)))
		assertEquals(payment.account, parsed.valueFor(R.string.emv_account))
		assertEquals(payment.amount, parsed.valueFor(R.string.epc_amount))
	}
}
