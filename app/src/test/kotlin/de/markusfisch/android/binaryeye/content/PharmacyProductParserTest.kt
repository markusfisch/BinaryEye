package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.share.ShareAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

private const val GS = "\u001d"
private const val HEADER = "[)>\u001e06"
private const val TRAILER = "\u001e\u0004"
private const val NUMBER = "03752864"
private const val PRODUCT = "${GS}9N11${NUMBER}14"
private const val BATCH = "12345ABCD"
private const val SERIAL = "12345ABCDEF98765"
private const val EXPIRY = "${GS}D210600"

// The values of the examples in the specification.
private const val CODE =
	"$HEADER$PRODUCT${GS}1T$BATCH$EXPIRY${GS}S$SERIAL$TRAILER"

@RunWith(RobolectricTestRunner::class)
class PharmacyProductParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val product = PharmacyProduct(
		pzn = NUMBER,
		expiry = "2021-06-30",
		batch = BATCH,
		serial = SERIAL,
		productionDate = null,
		gtins = emptyList()
	)

	@Test
	fun parsesProduct() {
		val gtin = "08701234567896"
		val otherGtin = "03400912345676"
		mapOf(
			CODE to product,
			"$CODE\n" to product,
			CODE.removeSuffix(TRAILER) to product,
			CODE.replace(EXPIRY, "${GS}D210615") to
					product.copy(expiry = "2021-06-15"),
			CODE.replace(EXPIRY, "") to product.copy(expiry = null),
			CODE.replace(
				TRAILER,
				"${GS}8P$gtin${GS}16D20200229${GS}8P$otherGtin" +
						"${GS}33Lhttp://example.com$TRAILER"
			) to product.copy(
				productionDate = "2020-02-29",
				gtins = listOf(gtin, otherGtin)
			),
			"$HEADER$PRODUCT$TRAILER" to
					PharmacyProduct(NUMBER, null, null, null, null, emptyList())
		).forEach { (code, expected) ->
			assertEquals(code, expected, PharmacyProductParser.parse(code, 2026))
		}
	}

	@Test
	fun rejectsOtherContent() {
		for (text in listOf(
			"",
			HEADER,
			CODE.drop(1),
			CODE.replace(HEADER, "[)>\u001e05"),
			CODE.replace(PRODUCT, ""),
			// Wrong check digits.
			CODE.replace(PRODUCT, PRODUCT.dropLast(1) + "5"),
			// Something else, like the parts of a car.
			"$HEADER${GS}P1234567${GS}Q10$TRAILER"
		)) {
			assertNull(text, PharmacyProductParser.parse(text))
		}
	}

	@Test
	fun showsProduct() {
		val bytes = CODE.toByteArray()
		val parsed = parseData(context, CODE, bytes, "DataMatrix")

		assertEquals(ParsedContentType.PHARMACY_PRODUCT, parsed.type)
		assertEquals(NUMBER, parsed.valueFor(PZN))
		assertEquals("$PZN $NUMBER", parsed.getContentPreview(CODE, bytes))
		assertEquals(BATCH, parsed.valueFor(R.string.gs1_batch))
		assertSame(ShareAction, ActionRegistry.getAction(bytes))
	}
}
