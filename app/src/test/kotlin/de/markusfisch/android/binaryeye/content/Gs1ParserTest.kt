package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.web.WebAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val GTIN = "09506000134352"
private const val BATCH = "LOT-7"
private const val BEST_BEFORE = "261231"
private const val BEST_BEFORE_ISO = "2026-12-31"
private const val CODE_128 = "Code128"
private const val DATA_BAR_EXPANDED = "DataBarExp"
private const val QR_CODE = "QRCode"
private const val NET_WEIGHT = "3103"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class Gs1ParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val gtin = GS1_GTIN + GTIN
	private val food = gtin + GS1_BEST_BEFORE + BEST_BEFORE +
			NET_WEIGHT + "001750" + GS1_BATCH + BATCH

	@Test
	fun showsFood() {
		assertEquals(
			listOf(
				R.string.gs1_gtin to GTIN,
				R.string.gs1_best_before to BEST_BEFORE_ISO,
				R.string.gs1_net_weight to "1.750 kg",
				R.string.gs1_batch to BATCH
			),
			fieldsOf(food)
		)
	}

	@Test
	fun acceptsAllCarriersAndIdentifiers() {
		val expected = Gs1Parser.parse(food, CODE_128)
		for (format in listOf(QR_CODE, "DataMatrix", DATA_BAR_EXPANDED)) {
			assertEquals(expected, Gs1Parser.parse(food, format))
		}
		assertEquals(expected, Gs1Parser.parse("]C1$food", CODE_128))
		for (format in listOf("Code39Std", "ITF", "EAN13", null)) {
			assertNull(format, Gs1Parser.parse(food, format))
		}
	}

	@Test
	fun parsesHumanReadableForm() {
		assertEquals(
			Gs1Parser.parse(food, CODE_128),
			Gs1Parser.parse(
				"($GS1_GTIN)$GTIN($GS1_BEST_BEFORE)$BEST_BEFORE" +
						"($NET_WEIGHT)001750($GS1_BATCH)$BATCH",
				CODE_128
			)
		)
	}

	@Test
	fun showsShippingUnit() {
		// The example of GS1 for an SSCC.
		val sscc = "106141412345678908"
		val count = "24"
		assertEquals(
			listOf(
				R.string.gs1_sscc to sscc,
				R.string.gs1_content to GTIN,
				R.string.gs1_count to count,
				"AI 400" to BATCH
			),
			fieldsOf(
				GS1_SSCC + sscc + GS1_CONTENT + GTIN +
						GS1_CONTENT_COUNT + count + GS1_SEPARATOR + "400" + BATCH
			)
		)
	}

	@Test
	fun showsPrices() {
		val digits = "1299"
		val price = "12.99"
		assertEquals(
			listOf(
				R.string.gs1_gtin to GTIN,
				R.string.gs1_price to "$price EUR",
				R.string.epc_amount to price
			),
			fieldsOf("${gtin}3932978$digits${GS1_SEPARATOR}3902$digits")
		)
	}

	@Test
	fun needsKeyUnlessFormatIsAlwaysGs1() {
		val date = GS1_BEST_BEFORE + BEST_BEFORE
		assertNull(Gs1Parser.parse(date, CODE_128))
		assertEquals(
			listOf(Gs1Element(GS1_BEST_BEFORE, BEST_BEFORE)),
			Gs1Parser.parse(date, DATA_BAR_EXPANDED)
		)
	}

	@Test
	fun rejectsOtherContent() {
		listOf(
			"",
			"01",
			"Just some text",
			"10 Downing Street",
			"RR473124829DE",
			"4006381333931",
			PIX,
			gtin.dropLast(1),
			// Wrong check digit.
			gtin.dropLast(1) + "3",
			// Not an AI.
			gtin + "05123",
			gtin + GS1_BATCH,
			gtin + GS1_BATCH + "A".repeat(21),
			gtin + GS1_BATCH + "A B",
			gtin + GS1_BATCH + "A" + GS1_SEPARATOR + GS1_BATCH + "B"
		).forEach {
			assertNull(it, Gs1Parser.parse(it, CODE_128))
			assertNotEquals(it, ParsedContentType.GS1_PRODUCT, parse(it).type)
		}
	}

	@Test
	fun acceptsRepeatedElements() {
		assertEquals(
			listOf(Gs1Element(GS1_GTIN, GTIN)),
			Gs1Parser.parse(gtin + gtin, CODE_128)
		)
	}

	@Test
	fun showsInvalidDateAsIs() {
		val invalid = "261332"
		assertEquals(
			invalid,
			parse(gtin + GS1_EXPIRY + invalid).valueFor(R.string.gs1_expiry)
		)
	}

	@Test
	fun isNoWebsite() {
		// Looks like a host name.
		val data = gtin + GS1_BATCH + "LOT.AB"
		assertEquals(ParsedContentType.GS1_PRODUCT, parse(data).type)
		assertNotEquals(
			WebAction,
			ActionRegistry.getAction(data.toByteArray(), CODE_128)
		)
	}

	@Test
	fun showsDataOfDigitalLink() {
		val host = "id.example.org"
		val path = "/$GS1_GTIN/$GTIN/$GS1_BATCH/$BATCH"
		for (prefix in listOf("", "/shop")) {
			val parsed = parse(
				"https://$host$prefix$path?$GS1_BEST_BEFORE=$BEST_BEFORE&lang=de&99=",
				QR_CODE
			)
			assertEquals(ParsedContentType.URL, parsed.type)
			assertEquals(host, parsed.valueFor(R.string.host))
			assertEquals(GTIN, parsed.valueFor(R.string.gs1_gtin))
			assertEquals(BATCH, parsed.valueFor(R.string.gs1_batch))
			assertEquals(BEST_BEFORE_ISO, parsed.valueFor(R.string.gs1_best_before))
		}
	}

	@Test
	fun leavesOtherLinksAlone() {
		listOf(
			"https://example.org/2026/01/02/news?10=a",
			"https://example.org/01/12345678901234",
			"https://example.org/01",
			"https://example.org",
			"URL:https://example.org/$GS1_GTIN/$GTIN"
		).forEach { link ->
			val parsed = parse(link, QR_CODE)
			assertEquals(link, ParsedContentType.URL, parsed.type)
			assertNull(link, parsed.valueFor(R.string.gs1_gtin))
		}
	}

	@Test
	fun previewsGtin() {
		val data = GS1_BEST_BEFORE + BEST_BEFORE + gtin
		assertEquals(GTIN, parse(data).getContentPreview(data, ByteArray(0)))
	}

	private fun fieldsOf(text: String) = parse(text).also {
		assertEquals(ParsedContentType.GS1_PRODUCT, it.type)
	}.fields.map { it.key to it.value }

	private fun parse(text: String, format: String = CODE_128) =
		parseData(context, text, text.toByteArray(), format)
}
