package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import de.markusfisch.android.binaryeye.database.scanText
import de.markusfisch.android.zxingcpp.ZxingCpp.ContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val GS = "\u001d"
private const val RS = "\u001e"
private const val US = "\u001f"
private const val COUNTRY = "FR"
private const val TYPE = "Justificatif de domicile"
private const val NAME = "MLLE/SAMPLE/ANGELA"
private const val CITY = "METZ"
private const val SIGNATURE = "${US}3HJIYP3OAJ4LIZNQXCTZMNQ"
private const val HEADER = "DC03FR000001123F16360001"

// The proof of address in the specification.
private const val CODE = "${HEADER}26${COUNTRY}245700010$NAME$GS" +
		"20${GS}21BAT 2 ETG 3${GS}227 PLACE DES SPECIMENS${GS}23$GS" +
		"25$CITY$GS$SIGNATURE"

private const val FORMAT = "DataMatrix"

@RunWith(RobolectricTestRunner::class)
class TwoDDocParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val header4 = "DC04FR000001FFFF16360101$COUNTRY"

	@Test
	fun parsesProofOfAddress() {
		val doc = TwoDDocParser.parse(CODE)!!

		assertEquals(TYPE, doc.type)
		assertEquals(COUNTRY, doc.country)
		assertEquals("2012-10-15", doc.issueDate)
		assertEquals("2015-07-27", doc.signingDate)
		assertEquals(
			listOf(
				COUNTRY, "57000", NAME, "", "BAT 2 ETG 3",
				"7 PLACE DES SPECIMENS", "", CITY
			),
			doc.fields.map { it.second }
		)
		assertEquals(doc, TwoDDocParser.parse("$CODE\n"))
	}

	@Test
	fun decodesValues() {
		mapOf(
			// Days, date, time, boolean, hexadecimal, base 36 and base 32.
			"060A04" to "2007-01-08",
			"6912071973" to "1973-07-12",
			"70200420171405" to "2017-04-20 14:05",
			"07123456" to "12:34:56",
			"1G1" to "Oui",
			"7H30" to "48",
			"AGC" to "12",
			"0CNB2WS4Y" to "huis",
			// Not a date.
			"69XXXXXXXX" to "XXXXXXXX",
			"10ABC$RS" to "ABC…",
			"ZZ1" to "1"
		).forEach { (data, expected) ->
			assertEquals(data, expected, valuesOf(data).single())
		}
	}

	@Test
	fun readsValuesWithoutSeparator() {
		assertEquals(
			listOf("7503120521", "SPECIMEN"),
			valuesOf("6Q750312052162SPECIMEN")
		)
		assertEquals(
			listOf("12345", "SPECIMEN"),
			valuesOf("6Q12345${GS}62SPECIMEN")
		)
		assertEquals(
			listOf("12345678901", "SPECIMEN"),
			valuesOf("6Q12345678901${GS}62SPECIMEN")
		)
	}

	@Test
	fun parsesOtherVersions() {
		val fields = "24570001G1$SIGNATURE"
		for (header in listOf(
			"DC02FR000001123F163600",
			HEADER,
			header4
		)) {
			val doc = TwoDDocParser.parse(header + fields)!!
			assertEquals(header, 2, doc.fields.size)
			assertEquals(header, COUNTRY, doc.country)
		}
		// Unsigned fields are behind the signature.
		val doc = TwoDDocParser.parse("$header4$fields${GS}25$CITY")!!
		assertNull(doc.issueDate)
		assertEquals(CITY, doc.fields.last().second)
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			HEADER,
			CODE.drop(1),
			CODE.replace(US, ""),
			CODE.replace(HEADER, HEADER.dropLast(2) + "02"),
			"${HEADER}2457$US",
			"DC04FR000001FFFF1636" + US
		)) {
			assertNull(text, TwoDDocParser.parse(text))
		}
	}

	@Test
	fun showsDocument() {
		val bytes = CODE.toByteArray()
		val parsed = parseData(context, CODE, bytes, FORMAT)

		assertEquals(ParsedContentType.TWO_D_DOC, parsed.type)
		assertEquals(
			TYPE,
			parsed.getContentPreview(CODE, bytes)
		)
		assertEquals(
			context.getString(R.string.signature_not_verified),
			parsed.valueFor(R.string.idb_signature_verification)
		)
		assertSame(ShareAction, ActionRegistry.getAction(bytes))
	}

	// zxing-cpp takes content with separators for binary, and the text of
	// binary scans is empty.
	@Test
	fun showsScannedDocument() {
		val bytes = CODE.toByteArray()
		val text = scanText(ContentType.BINARY, CODE, bytes)
		val parsed = parseData(context, text, bytes, FORMAT)

		assertEquals("", text)
		assertEquals(ParsedContentType.TWO_D_DOC, parsed.type)
		assertEquals(TYPE, parsed.getContentPreview(text, bytes))
	}

	private fun valuesOf(data: String) =
		TwoDDocParser.parse("$header4$data$SIGNATURE")!!
			.fields.map { it.second }
}
