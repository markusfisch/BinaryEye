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
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private const val REGISTER = "AMA-2642"
private const val RECEIPT_V1 = "Kassenbeleg-V1"
private const val TYPE = "Beleg"
private const val STANDARD = "4.05"
private const val REDUCED = "3.00"
private const val ZERO = "0.00"
private const val TOTAL = "7.05"
private const val TURNOVERS = "${STANDARD}_${REDUCED}_${ZERO}_${ZERO}_$ZERO"
private const val AMOUNTS = "$TURNOVERS^$TOTAL:Bar"
private const val TRANSACTION = "13"
private const val COUNTER = "44131"
private const val START = "2019-11-22T11:29:48.000Z"
private const val END = "2019-11-22T11:29:49.000Z"
private const val START_MILLIS = 1574422188000L
private const val PUBLIC_KEY =
	"BBXNYQErM4d9sk9Iy+0T6A4sdTocijml5X78Gq/At2uXTcs/3bZNNpyuHd+dpmY59yLh0x" +
			"Zcr9osHhkDAxsQumgjmtb3d9GIVnTaPCslEki84P1iHPiHKHfcszeQajPk3A=="
private const val SECURITY_MODULE =
	"bf1b13c1cf8a6f7958c190201daf9e18b850cf2cdc0885078d48868f625955e3"

@RunWith(RobolectricTestRunner::class)
class GermanReceiptParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val defaultLocale = Locale.getDefault()
	private val defaultTimeZone = TimeZone.getDefault()

	// The example of the DSFinV-K.
	private val receipt = GermanReceipt(
		type = TYPE,
		turnovers = ReceiptTurnovers(
			BigDecimal(STANDARD),
			BigDecimal(REDUCED),
			listOf(BigDecimal(ZERO), BigDecimal(ZERO)),
			BigDecimal(ZERO)
		),
		payments = listOf(payment(TOTAL, true)),
		start = ReceiptTime(START, Date(START_MILLIS)),
		end = ReceiptTime(END, Date(START_MILLIS + 1000L)),
		registerSerial = REGISTER,
		securityModuleSerial = SECURITY_MODULE,
		transactionNumber = TRANSACTION,
		signatureCounter = COUNTER
	)

	@Before
	fun setUp() {
		Locale.setDefault(Locale.GERMANY)
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
	}

	@After
	fun tearDown() {
		Locale.setDefault(defaultLocale)
		TimeZone.setDefault(defaultTimeZone)
	}

	@Test
	fun parsesReceipt() {
		assertEquals(receipt, GermanReceiptParser.parse(code()))
	}

	@Test
	fun parsesReceiptOfVersion2() {
		// Names may contain separators.
		for (table in listOf("", "Tisch 12", "A;B^C_D")) {
			assertEquals(
				receipt.copy(type = "Kassenbeleg"),
				GermanReceiptParser.parse(
					code("Kassenbeleg-V2", "\"154587\"_\"$table\"_\"\"_\"\"^$AMOUNTS")
				)
			)
		}
	}

	@Test
	fun parsesPayments() {
		val cash = "10.00"
		val foreign = "5.00"
		val cashless = "-64.30"
		val currency = "CHF"
		assertEquals(
			listOf(
				payment(cash, true),
				payment(foreign, true, currency),
				payment(cashless, false)
			),
			GermanReceiptParser.parse(
				code(
					data = "$TYPE^$TURNOVERS^" +
							"$cash:Bar_$foreign:Bar:${currency}_$cashless:Unbar"
				)
			)?.payments
		)
		assertEquals(
			receipt.copy(payments = emptyList()),
			GermanReceiptParser.parse(code(data = "$TYPE^$TURNOVERS^"))
		)
	}

	@Test
	fun parsesOrder() {
		val order = "Bestellung"
		assertEquals(
			receipt.copy(
				type = order,
				turnovers = null,
				payments = emptyList()
			),
			GermanReceiptParser.parse(
				code("$order-V1", "2;\"Eisbecher\";3.99\r1;\"Eiskaffee\";2.99")
			)
		)
	}

	@Test
	fun keepsUnknownTime() {
		val time = "1574422188"
		assertEquals(
			receipt.copy(start = ReceiptTime(time, null)),
			GermanReceiptParser.parse(code(start = time))
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(GermanReceiptParser.parse(""))
		assertNull(GermanReceiptParser.parse("V0;a;b;c"))
		assertNull(GermanReceiptParser.parse(code().replace("V0", "V9")))
		assertNull(GermanReceiptParser.parse(code(type = "")))
		assertNull(GermanReceiptParser.parse(code(transaction = "")))
		assertNull(GermanReceiptParser.parse(code().substringBeforeLast(";")))
	}

	@Test
	fun showsReceipt() {
		val text = code()
		val parsed = parseData(context, text, text.toByteArray(), "QRCode")
		val total = "$TOTAL $RECEIPT_CURRENCY"

		assertEquals(ParsedContentType.GERMAN_RECEIPT, parsed.type)
		assertEquals(total, parsed.valueFor(R.string.epc_amount))
		assertEquals(total, parsed.valueFor(R.string.receipt_paid_cash))
		assertEquals(
			"$REDUCED $RECEIPT_CURRENCY",
			parsed.valueFor(R.string.receipt_reduced_rate)
		)
		assertNull(parsed.valueFor(R.string.receipt_average_rate))
		assertNull(parsed.valueFor(R.string.receipt_untaxed))
		// In local time.
		assertEquals(
			"22.11.2019 12:29:48",
			parsed.valueFor(R.string.event_start).toString().replace(",", "")
		)
		assertEquals(total, parsed.getContentPreview(text, ByteArray(0)))
	}

	private fun payment(
		amount: String,
		cash: Boolean,
		currency: String = RECEIPT_CURRENCY
	) = ReceiptPayment(BigDecimal(amount), cash, currency)

	private fun code(
		type: String = RECEIPT_V1,
		data: String = "$TYPE^$AMOUNTS",
		transaction: String = TRANSACTION,
		start: String = START
	) = listOf(
		"V0", REGISTER, type, data, transaction, COUNTER, start, END,
		"ecdsa-plain-SHA384", "unixTime", "K8zsZ6NjsBzo", PUBLIC_KEY
	).joinToString(";")
}
