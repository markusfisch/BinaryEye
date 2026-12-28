package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.vtype.ADDRESS
import de.markusfisch.android.binaryeye.actions.vtype.FULL_NAME
import de.markusfisch.android.binaryeye.actions.vtype.ORGANIZATION
import de.markusfisch.android.binaryeye.actions.vtype.STRUCTURED_NAME
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ContentParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val batch = "LOT-7"
	private val serial = "SERIAL-9"
	private val format = "DataMatrix"
	private val qrCode = "QRCode"
	private val plain = "01095060001343521726123110$batch\u001d21$serial"
	private val hri = "(01)09506000134352(17)261231(10)$batch(21)$serial"

	@Test
	fun parsesGs1RawBytesWithoutChangingDisplayText() {
		val parsed = parseData(context, hri, plain.toByteArray(), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(batch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun prefersRawBytesOverAmbiguousHumanReadableValues() {
		val ambiguousBatch = "LOT(21)ABC"
		val raw = plain.replace(batch, ambiguousBatch).toByteArray()
		val text = hri.replace(batch, ambiguousBatch)
		val parsed = parseData(context, text, raw, format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(ambiguousBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
		assertEquals(serial, parsed.fields.first { it.key == R.string.gs1_serial }.value)
	}

	@Test
	fun showsDocumentedWifiAnonymousIdentity() {
		val identity = "anonymous"
		val wifi = "WIFI:T:WPA2-EAP;S:wifi;E:PEAP;AI:$identity;I:ident;P:password;;"
		val parsed = parseData(context, wifi, wifi.toByteArray(), format)

		assertEquals(ParsedContentType.WIFI_NETWORK, parsed.type)
		assertEquals(
			identity,
			parsed.fields.first { it.key == R.string.wifi_anonymous_identity }.value
		)
	}

	@Test
	fun showsPropertiesOfMeCard() {
		val phone = "511"
		val meCard = "MECARD:N:Doe,John;TEL:$phone;;"
		val parsed = parseData(context, meCard, meCard.toByteArray(), qrCode)

		assertEquals(ParsedContentType.CONTACT_CARD, parsed.type)
		assertEquals("John Doe", parsed.fields.first { it.key == "FN" }.value)
		assertEquals(phone, parsed.fields.first { it.key == "TEL" }.value)
	}

	@Test
	fun showsDecodedPropertiesOfVCard() {
		val phone = "511"
		val vCard = "BEGIN:VCARD\nVERSION:3.0\nFN:John Doe\n" +
				"ORG:ACME\\, Inc.\nitem1.TEL:$phone\nEND:VCARD"
		val parsed = parseData(context, vCard, vCard.toByteArray(), qrCode)

		assertEquals(ParsedContentType.CONTACT_CARD, parsed.type)
		assertEquals("ACME, Inc.", parsed.fields.first { it.key == "ORG" }.value)
		assertEquals(phone, parsed.fields.first { it.key == "TEL" }.value)
	}

	private val phone = "TEL:511"

	private fun parseVCard(vararg properties: String): ParsedData {
		val vCard = "BEGIN:VCARD\nVERSION:3.0\n" +
				properties.joinToString("\n") + "\nEND:VCARD"
		return parseData(context, vCard, vCard.toByteArray(), qrCode)
	}

	private fun assertName(name: String?, parsed: ParsedData) {
		assertEquals(name, parsed.name()?.toString())
		if (name != null) {
			assertEquals(name, parsed.getContentPreview("", ByteArray(0)))
		}
	}

	@Test
	fun showsNoTechnicalPropertiesOfVCard() {
		assertEquals(
			listOf(FULL_NAME, phone.substringBefore(":")),
			parseVCard("$FULL_NAME:John Doe", phone).fields.map { it.key }
		)
	}

	@Test
	fun namesContacts() {
		val fullName = "John Doe"
		val structured = "$STRUCTURED_NAME:Doe;Jane;;Dr.;"
		assertName(fullName, parseVCard(phone, structured, "$FULL_NAME:$fullName"))
		assertName("Dr. Jane Doe", parseVCard(phone, "$FULL_NAME:", structured))
		assertName(fullName, parseVCard("$FULL_NAME:$fullName", "$FULL_NAME:Johnny"))
	}

	@Test
	fun showsReadableAddressAndCompany() {
		val street = "Heidestr. 17"
		val city = "Berlin"
		val postalCode = "10115"
		val country = "DE"
		val company = "ACME"
		val department = "Sales"
		assertEquals(
			listOf("$street\n$city $postalCode\n$country", "$company, $department"),
			parseVCard(
				"$ADDRESS;TYPE=WORK:;;$street;$city;;$postalCode;$country",
				"$ORGANIZATION:$company;$department"
			).fields.map { it.value }
		)
	}

	@Test
	fun previewsFirstPropertyOfContactWithoutName() {
		val company = "ACME"
		val parsed = parseVCard("$ORGANIZATION:$company", phone)
		assertName(null, parsed)
		assertEquals(company, parsed.getContentPreview("", ByteArray(0)))
	}

	@Test
	fun fallsBackToTextWithoutRawBytes() {
		val parsed = parseData(context, hri, ByteArray(0), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
	}

	@Test
	fun parsesLegacyHumanReadableValuesWithoutRawBytes() {
		val legacyBatch = "LOT(A)"
		val text = hri.replace(batch, legacyBatch)
		val parsed = parseData(context, text, ByteArray(0), format)

		assertEquals(ParsedContentType.GS1_DATA, parsed.type)
		assertEquals(legacyBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun usesEditedBytesInsteadOfOriginalScanData() {
		val editedBatch = "EDITED"
		val edited = hri.replace(batch, editedBatch)
		val parsed = parseData(context, edited, edited.toByteArray(), format)

		assertEquals(editedBatch, parsed.fields.first { it.key == R.string.gs1_batch }.value)
	}

	@Test
	fun preservesOtherContentParsers() {
		val parsed = parseData(context, "{}", plain.toByteArray(), qrCode)

		assertEquals(ParsedContentType.JSON, parsed.type)
	}

	@Test
	fun parsesCalendarEventWithTimeZone() {
		// The lines of the event look like the data elements of a
		// driver's license.
		val event = """BEGIN:VCALENDAR
BEGIN:VTIMEZONE
TZID:America/New_York
END:VTIMEZONE
BEGIN:VEVENT
SUMMARY:Test
DTSTART;TZID=America/New_York:20270115T100000
DTEND;TZID=America/New_York:20270115T113000
DESCRIPTION:Event
END:VEVENT
END:VCALENDAR"""
		val parsed = parseData(context, event, event.toByteArray(), qrCode)

		assertEquals(ParsedContentType.CALENDAR_EVENT, parsed.type)
	}
}
