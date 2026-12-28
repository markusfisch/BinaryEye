package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Currency
import java.util.Locale

private const val NETWORK = "BR.GOV.BCB.PIX"
private const val KEY = "123e4567-e12b-12d1-a456-426655440000"
private const val MERCHANT = "Fulano de Tal"
private const val CITY = "BRASILIA"
private const val COUNTRY = "BR"
private const val AMOUNT = "10.50"

private const val FORMAT_ID = "00"
private const val VALUE_ID = "01"
private const val REFERENCE_ID = "05"
private const val CURRENCY_ID = "53"
private const val COUNTRY_ID = "58"
private const val CITY_ID = "60"
private const val ACCOUNT_ID = "26"
private const val NAME_ID = "59"
private const val ADDITIONAL_ID = "62"

private val header = tlv(FORMAT_ID, "01")
private val account = tlv(ACCOUNT_ID, tlv(FORMAT_ID, NETWORK) + tlv(VALUE_ID, KEY))
private const val REAL = "986"
private val currency = tlv(CURRENCY_ID, REAL)
private val country = tlv(COUNTRY_ID, COUNTRY)
private val name = tlv(NAME_ID, MERCHANT)
private val required = header + account + currency + country

// Without spaces, so it looks like a colloquial URL.
internal const val PIX_MERCHANT = "Fulano"
internal val PIX = withCrc(required + tlv(NAME_ID, PIX_MERCHANT) + tlv(CITY_ID, CITY))

private fun tlv(id: String, value: String) =
	id + value.length.toString().padStart(2, '0') + value

private fun withCrc(data: String) = "${data}6304".let {
	it + "%04X".format(EmvQrParser.crc16(it.toByteArray()))
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EmvQrParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	@Test
	fun matchesPublishedChecksum() {
		// The check value of CRC-16/CCITT-FALSE.
		assertEquals(0x29B1, EmvQrParser.crc16("123456789".toByteArray()))
	}

	@Test
	fun parsesExampleOfCentralBank() {
		// From the manual of the Banco Central do Brasil.
		val payment = EmvQrParser.parse(
			"00020126580014br.gov.bcb.pix0136123e4567-e12b-12d1-a456-426655440000" +
					"5204000053039865802BR5913Fulano de Tal6008BRASILIA" +
					"62070503***63041D3D"
		)!!

		assertEquals(MERCHANT, payment.name)
		assertTrue(payment.validChecksum)
	}

	@Test
	fun parsesPayment() {
		val reference = "INV-7"
		val bill = "42"
		val purpose = "Lunch"
		val payment = parse(
			required + name + tlv(CITY_ID, CITY) + tlv("54", AMOUNT) +
					tlv(ADDITIONAL_ID, tlv(VALUE_ID, bill) + tlv(REFERENCE_ID, reference) + tlv("08", purpose))
		)

		assertEquals(MERCHANT, payment.name)
		assertEquals(CITY, payment.city)
		assertEquals(COUNTRY, payment.country)
		assertEquals(AMOUNT, payment.amount)
		assertEquals("BRL", payment.currency)
		assertEquals(listOf("$NETWORK\n$KEY"), payment.accounts)
		assertEquals(bill, payment.billNumber)
		assertEquals(reference, payment.reference)
		assertEquals(purpose, payment.purpose)
		assertTrue(payment.validChecksum)
	}

	@Test
	fun ignoresPlaceholders() {
		assertNull(parse(required + tlv(ADDITIONAL_ID, tlv(REFERENCE_ID, "***"))).reference)
	}

	@Test
	fun countsCharactersInsteadOfBytes() {
		val umlauts = "Café Müller"
		val payment = parse(required + tlv(NAME_ID, umlauts))

		assertEquals(umlauts, payment.name)
		assertTrue(payment.validChecksum)
	}

	@Test
	fun acceptsPlainAccounts() {
		val card = "4111111111111111"
		assertEquals(
			listOf(card),
			parse(header + tlv("02", card) + currency + country).accounts
		)
	}

	@Test
	fun acceptsCodesWithoutMerchant() {
		assertNull(parse(required).name)
	}

	@Test
	@Config(sdk = [23])
	fun showsNumberOfCurrencyBeforeNougat() {
		assertEquals(REAL, parse(required).currency)
	}

	@Test
	fun picksCurrencyOfCountryIfNumberIsAmbiguous() {
		// Number of both the Antillean and the Caribbean guilder.
		val guilder = "532"
		val curacao = "CW"
		assertEquals(
			Currency.getInstance(Locale("", curacao)).currencyCode,
			parse(header + account + tlv(CURRENCY_ID, guilder) + tlv(COUNTRY_ID, curacao)).currency
		)
	}

	@Test
	fun showsUnknownCurrencyAsIs() {
		val unknown = "000"
		assertEquals(
			unknown,
			parse(header + account + tlv(CURRENCY_ID, unknown) + country).currency
		)
	}

	@Test
	fun reportsWrongChecksum() {
		val other = PIX.replace(CITY, CITY.reversed())
		assertFalse(EmvQrParser.parse(other)!!.validChecksum)

		val warning = context.getString(R.string.error_invalid_value)
		assertEquals(warning, checksumOf(other))
		assertNull(checksumOf(PIX))
	}

	@Test
	fun rejectsOtherContent() {
		listOf(
			"",
			"000201",
			"0002",
			"00020",
			"example.org",
			"4006381333931",
			withCrc(header),
			withCrc(header + currency + country),
			withCrc(header + account + country),
			withCrc(header + account + currency),
			withCrc(account + header + currency + country),
			withCrc(tlv(FORMAT_ID, "02") + account + currency + country),
			withCrc(required + country),
			withCrc(required + "5999$MERCHANT"),
			withCrc(required) + name,
			withCrc(required).dropLast(1),
			required
		).forEach {
			assertNull(it, EmvQrParser.parse(it))
		}
	}

	@Test
	fun acceptsSurroundingWhitespace() {
		assertNotNull(EmvQrParser.parse("$PIX\n"))
	}

	private fun parse(data: String) = EmvQrParser.parse(withCrc(data))!!

	private fun checksumOf(text: String) = parseData(
		context,
		text,
		text.toByteArray(),
		"QRCode"
	).also {
		assertEquals(ParsedContentType.EMV_PAYMENT, it.type)
	}.valueFor(R.string.emv_checksum)
}
