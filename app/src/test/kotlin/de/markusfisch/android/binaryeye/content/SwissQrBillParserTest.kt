package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val IBAN = "CH4431999123000889012"
private const val PAYEE = "Max Muster & Söhne"
private const val DEBTOR = "Simon Muster"
private const val AMOUNT = "1949.75"
private const val CURRENCY = "CHF"
private const val REFERENCE = "210000000003139471430009017"
private const val MESSAGE = "Order from 15.10.2020"
private const val BILLING =
	"//S1/10/1234/11/201021/30/102673386/32/7.7/40/0:30"
private const val E_BILL = "eBill/B/simon.muster@example.com"

@RunWith(RobolectricTestRunner::class)
class SwissQrBillParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	// Example 2 of the Implementation Guidelines.
	private val header = listOf("SPC", "0200", "1", IBAN)
	private val payee =
		listOf("S", PAYEE, "Musterstrasse", "123", "8000", "Seldwyla", "CH")
	private val debtor =
		listOf("S", DEBTOR, "Musterstrasse", "1", "8000", "Seldwyla", "CH")
	private val nobody = List(7) { "" }
	private val trailer = "EPD"
	private val lines = header + payee + nobody + AMOUNT + CURRENCY + debtor +
			"QRR" + REFERENCE + MESSAGE + trailer + BILLING + E_BILL
	private val bill = SwissQrBill(
		iban = IBAN,
		payee = QrBillParty(PAYEE, "Musterstrasse 123\n8000 Seldwyla\nCH"),
		amount = AMOUNT,
		currency = CURRENCY,
		debtor = QrBillParty(DEBTOR, "Musterstrasse 1\n8000 Seldwyla\nCH"),
		reference = REFERENCE,
		message = MESSAGE,
		information = listOf(BILLING, E_BILL)
	)

	@Test
	fun parsesAllLineBreaks() {
		for (lineBreak in listOf("\n", "\r\n", "\r")) {
			assertEquals(bill, parse(lines, lineBreak))
			assertEquals(bill, parse(lines + "", lineBreak))
		}
	}

	@Test
	fun parsesDonation() {
		val donation = header + payee + nobody + "" + CURRENCY + nobody +
				"NON" + "" + "" + trailer
		assertEquals(
			bill.copy(
				amount = "",
				debtor = null,
				reference = "",
				message = "",
				information = emptyList()
			),
			parse(donation)
		)
	}

	@Test
	fun parsesAddressInTwoLines() {
		val street = "Musterstrasse 123"
		val city = "8000 Seldwyla"
		val country = "CH"
		val combined = listOf("K", PAYEE, street, city, "", "", country)
		assertEquals(
			QrBillParty(PAYEE, "$street\n$city\n$country"),
			parse(header + combined + lines.drop(header.size + combined.size))?.payee
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(SwissQrBillParser.parse(""))
		assertNull(SwissQrBillParser.parse("SPC is an abbreviation"))
		assertNull(parse(lines.take(lines.indexOf(trailer))))
		mapOf(
			"SPC" to "SPCX",
			"0200" to "0100",
			"1" to "2",
			IBAN to IBAN.replace("CH", "DE"),
			PAYEE to "",
			AMOUNT to "1'949.75",
			CURRENCY to "USD",
			trailer to ""
		).forEach { (line, other) ->
			val index = lines.indexOf(line)
			assertNull(
				line,
				parse(lines.mapIndexed { i, value ->
					if (i == index) other else value
				})
			)
		}
	}

	@Test
	fun showsBill() {
		val text = lines.joinToString("\n")
		val parsed = parseData(context, text, text.toByteArray(), "QRCode")

		assertEquals(ParsedContentType.SWISS_QR_BILL, parsed.type)
		assertEquals(AMOUNT, parsed.valueFor(R.string.epc_amount))
		assertEquals(
			"$DEBTOR\n${bill.debtor?.address}",
			parsed.valueFor(R.string.qr_bill_payable_by)
		)
		assertEquals(PAYEE, parsed.getContentPreview(text, ByteArray(0)))
	}

	private fun parse(lines: List<String>, lineBreak: String = "\n") =
		SwissQrBillParser.parse(lines.joinToString(lineBreak))
}
