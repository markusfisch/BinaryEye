package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val HEADER = "SPD*1.0*"
private const val IBAN = "CZ9106000000000000000123"
private const val AMOUNT = "450.00"
private const val CURRENCY = "CZK"
private const val MESSAGE = "PLATBA ZA ZBOZI"
private const val SYMBOL = "1234567890"

// The example of the specification.
private const val CODE = "${HEADER}ACC:$IBAN*AM:$AMOUNT*CC:$CURRENCY" +
		"*MSG:$MESSAGE*X-VS:$SYMBOL"

@RunWith(RobolectricTestRunner::class)
class CzechPaymentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val payment = CzechPayment(
		name = null,
		iban = IBAN,
		bic = null,
		otherAccounts = emptyList(),
		amount = AMOUNT,
		currency = CURRENCY,
		dueDate = null,
		reference = null,
		message = MESSAGE,
		symbols = mapOf(CzechPaymentParser.VARIABLE_SYMBOL to SYMBOL)
	)

	@Test
	fun parsesPayment() {
		assertEquals(payment, CzechPaymentParser.parse(CODE))
		assertEquals(payment, CzechPaymentParser.parse("$CODE*"))

		val bic = "RZBCCZPP"
		val other = "CZ5855000000001265098001"
		val date = "20121231"
		assertEquals(
			payment.copy(
				name = "A*B: C",
				bic = bic,
				otherAccounts = listOf("$other+$bic", other),
				dueDate = date
			),
			CzechPaymentParser.parse(
				CODE.replace(IBAN, "$IBAN+$bic") +
						"*ALT-ACC:$other+$bic,$other*DT:$date*RN:A%2AB: C"
			)
		)
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			HEADER,
			"${HEADER}ACC:123",
			"${HEADER}AM:$AMOUNT",
			CODE.drop(1)
		)) {
			assertNull(text, CzechPaymentParser.parse(text))
		}
	}

	@Test
	fun showsPayment() {
		val parsed = parseData(context, CODE, CODE.toByteArray(), "QRCode")

		assertEquals(ParsedContentType.CZECH_PAYMENT, parsed.type)
		assertEquals(IBAN, parsed.valueFor(R.string.epc_iban))
		assertEquals(AMOUNT, parsed.valueFor(R.string.epc_amount))
		assertEquals(
			SYMBOL,
			parsed.valueFor(CzechPaymentParser.VARIABLE_SYMBOL)
		)
	}
}
