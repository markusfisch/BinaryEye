package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.math.BigDecimal
import java.util.Locale

private const val REGISTER = "DEMO-CASH-BOX524"
private const val NUMBER = "366587"
private const val TIME = "2015-12-17T11:23:44"
private const val COUNTER = "8MG8C1Kr7HA="

@RunWith(RobolectricTestRunner::class)
class AustrianReceiptParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val defaultLocale = Locale.getDefault()

	// The example of the specification.
	private val receipt = AustrianReceipt(
		registerId = REGISTER,
		number = NUMBER,
		time = TIME,
		standard = BigDecimal("34.77"),
		reduced = listOf(BigDecimal("59.64"), BigDecimal("38.13")),
		untaxed = BigDecimal("0.00"),
		special = BigDecimal("0.00"),
		type = null
	)

	@Before
	fun setUp() {
		Locale.setDefault(Locale.GERMANY)
	}

	@After
	fun tearDown() {
		Locale.setDefault(defaultLocale)
	}

	@Test
	fun parsesReceipt() {
		assertEquals(receipt, AustrianReceiptParser.parse(code()))
		assertEquals(
			receipt.copy(type = "Stornobeleg"),
			AustrianReceiptParser.parse(code(counter = "U1RP"))
		)
		assertEquals(
			receipt.copy(
				standard = BigDecimal("-34.77"),
				type = "Trainingsbeleg"
			),
			AustrianReceiptParser.parse(
				code(standard = "-34,77", counter = "VFJB")
			)
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(AustrianReceiptParser.parse(""))
		assertNull(AustrianReceiptParser.parse("_R1-AT0_"))
		assertNull(AustrianReceiptParser.parse(code().drop(1)))
		assertNull(AustrianReceiptParser.parse(code() + "_"))
		assertNull(AustrianReceiptParser.parse(code(standard = "34.77")))
	}

	@Test
	fun showsReceipt() {
		val text = code()
		val parsed = parseData(context, text, text.toByteArray(), "QRCode")
		val total = "132.54 $RECEIPT_CURRENCY"

		assertEquals(ParsedContentType.AUSTRIAN_RECEIPT, parsed.type)
		assertEquals(total, parsed.valueFor(R.string.epc_amount))
		assertEquals(total, parsed.getContentPreview(text, ByteArray(0)))
		assertEquals(
			"17.12.2015 11:23:44",
			parsed.valueFor(R.string.receipt_date).toString().replace(",", "")
		)
		assertNull(parsed.valueFor(R.string.receipt_special_rate))
		assertNull(parsed.valueFor(R.string.receipt_type))
	}

	private fun code(standard: String = "34,77", counter: String = COUNTER) =
		"_R1-AT0_${REGISTER}_${NUMBER}_${TIME}_${standard}_59,64_38,13_0,00" +
				"_0,00_${counter}_20f2ed172daa09e5_xTfZvkBSTr4=" +
				"_GeWps9kci+fUqKLymS1pHlIbv0L8Oek+v6TDmZj9Ffucb8yvSijqZ8LcB" +
				"alV9lADMXQ8U3itViKkd/i1Ba22BA=="
}
