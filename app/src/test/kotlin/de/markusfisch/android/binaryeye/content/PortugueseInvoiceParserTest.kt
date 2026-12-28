package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.math.BigDecimal

private const val ISSUER = "123456789"
private const val UNKNOWN = "999999990"
private const val NUMBER = "FT AB2019/0035"
private const val UNIQUE_CODE = "CSDF7T5H-0035"
private const val DATE = "20191231"
private const val INFORMATION = "TB;PT00000000000000000000000;513500.58"

// Examples 1 and 2 of the specification.
private const val INVOICE =
	"A:$ISSUER*B:$UNKNOWN*C:PT*D:FT*E:N*F:$DATE*G:$NUMBER*H:$UNIQUE_CODE" +
			"*I1:PT*I2:12000.00*I3:15000.00*I4:900.00*I5:50000.00*I6:6500.00" +
			"*I7:80000.00*I8:18400.00*J1:PT-AC*J2:10000.00*J3:25000.56" +
			"*J4:1000.02*J5:75000.00*J6:6750.00*J7:100000.00*J8:18000.00" +
			"*K1:PT-MA*K2:5000.00*K3:12500.00*K4:625.00*K5:25000.00" +
			"*K6:3000.00*K7:40000.00*K8:8800.00*L:100.00*M:25.00" +
			"*N:64000.02*O:513600.58*P:100.00*Q:kLp0*R:9999*S:$INFORMATION"
private const val SIMPLE_INVOICE =
	"A:$ISSUER*B:$UNKNOWN*C:PT*D:FS*E:N*F:20190812*G:FS CDVF/12345" +
			"*H:CDF7T5HD-12345*I1:PT*I7:0.65*I8:0.15*N:0.15*O:0.80*Q:YhGV" +
			"*R:9999*S:NU;0.80"

@RunWith(RobolectricTestRunner::class)
class PortugueseInvoiceParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	@Test
	fun parsesInvoiceOfAllRegions() {
		assertEquals(
			PortugueseInvoice(
				type = "Fatura",
				cancelled = false,
				number = NUMBER,
				uniqueCode = UNIQUE_CODE,
				date = DATE,
				issuer = ISSUER,
				customer = null,
				total = BigDecimal("513600.58"),
				taxes = BigDecimal("64000.02"),
				standard = BigDecimal("265200.00"),
				intermediate = BigDecimal("166250.00"),
				reduced = BigDecimal("55025.58"),
				untaxed = BigDecimal("27100.00"),
				information = INFORMATION
			),
			PortugueseInvoiceParser.parse(INVOICE)
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(PortugueseInvoiceParser.parse(""))
		assertNull(PortugueseInvoiceParser.parse("A: is the first letter"))
		mapOf(
			"A:$ISSUER" to "A:1",
			"*D:FT" to "",
			"F:$DATE" to "F:today",
			"*G:$NUMBER" to "",
			"N:64000.02" to "N:64000,02",
			"*O:513600.58" to ""
		).forEach { (field, other) ->
			assertNull(
				field,
				PortugueseInvoiceParser.parse(INVOICE.replace(field, other))
			)
		}
	}

	@Test
	fun showsInvoice() {
		val customer = "500000000"
		val parsed = show(SIMPLE_INVOICE)
		val total = "0.80 $RECEIPT_CURRENCY"

		assertEquals(ParsedContentType.PORTUGUESE_INVOICE, parsed.type)
		assertEquals(total, parsed.valueFor(R.string.epc_amount))
		assertEquals(total, parsed.valueFor(R.string.receipt_standard_rate))
		assertNull(parsed.valueFor(R.string.receipt_reduced_rate))
		assertNull(parsed.valueFor(R.string.receipt_customer_tax_number))

		val cancelled = show(
			SIMPLE_INVOICE.replace("E:N", "E:A")
				.replace("B:$UNKNOWN", "B:$customer")
		)
		assertEquals(
			"Fatura simplificada, " +
					context.getString(R.string.receipt_cancelled),
			cancelled.valueFor(R.string.receipt_type)
		)
		assertEquals(
			customer,
			cancelled.valueFor(R.string.receipt_customer_tax_number)
		)
	}

	private fun show(text: String) =
		parseData(context, text, text.toByteArray(), "QRCode")
}
