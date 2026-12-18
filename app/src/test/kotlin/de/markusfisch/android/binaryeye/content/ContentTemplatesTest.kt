package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.wifi.WifiConnector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ContentTemplatesTest {
	private val berlin = TimeZone.getTimeZone("Europe/Berlin")

	private fun ContentTemplate.content(vararg values: Pair<String, String>) =
		when (val result = validateAndBuild(mapOf(*values), berlin)) {
			is TemplateResult.Content -> result.text
			is TemplateResult.Invalid -> throw AssertionError(
				"unexpected invalid ${result.key}"
			)
		}

	private fun ContentTemplate.invalid(vararg values: Pair<String, String>) =
		validateAndBuild(mapOf(*values), berlin) as TemplateResult.Invalid

	@Test
	fun buildsWifiAndEscapesSpecialCharacters() {
		val content = ContentTemplate.WIFI.content(
			KEY_SSID to "My;Net",
			KEY_SECURITY to "0",
			KEY_PASSWORD to "pa:ss\\word",
			KEY_HIDDEN to "true"
		)
		assertEquals("WIFI:T:WPA;S:My\\;Net;P:pa\\:ss\\\\word;H:true;;", content)
		val map = WifiConnector.parseMap(content)!!
		assertEquals("WPA", map["T"])
	}

	@Test
	fun buildsOpenWifiWithoutPassword() {
		assertEquals(
			"WIFI:T:nopass;S:Cafe;;",
			ContentTemplate.WIFI.content(
				KEY_SSID to "Cafe",
				KEY_SECURITY to WifiSecurity.NONE.ordinal.toString(),
				KEY_PASSWORD to "ignored"
			)
		)
	}

	@Test
	fun buildsWpa3WifiAsSae() {
		assertEquals(
			"WIFI:T:SAE;S:Net;P:secret123;;",
			ContentTemplate.WIFI.content(
				KEY_SSID to "Net",
				KEY_SECURITY to WifiSecurity.SAE.ordinal.toString(),
				KEY_PASSWORD to "secret123"
			)
		)
	}

	@Test
	fun keepsSurroundingSpacesInWifiPassword() {
		assertTrue(
			ContentTemplate.WIFI.content(
				KEY_SSID to "Net",
				KEY_PASSWORD to " secret pass "
			).contains("P: secret pass ;")
		)
	}

	@Test
	fun rejectsShortWpaPassword() {
		assertEquals(
			KEY_PASSWORD,
			ContentTemplate.WIFI.invalid(
				KEY_SSID to "Net",
				KEY_PASSWORD to "short"
			).key
		)
	}

	@Test
	fun requiresSsid() {
		val invalid = ContentTemplate.WIFI.invalid(KEY_SSID to " ")
		assertEquals(KEY_SSID, invalid.key)
		assertEquals(R.string.error_required_field, invalid.messageResId)
	}

	@Test
	fun buildsVCard() {
		val content = ContentTemplate.CONTACT.content(
			KEY_FIRST_NAME to "Jane",
			KEY_LAST_NAME to "Doe",
			KEY_ORGANIZATION to "ACME, Inc.",
			KEY_PHONE to "+49 (30) 123-456",
			KEY_EMAIL to "jane@example.com",
			KEY_CITY to "Berlin",
			KEY_NOTE to "Line 1\nLine 2"
		)
		assertEquals(
			"BEGIN:VCARD\n" +
					"VERSION:3.0\n" +
					"N:Doe;Jane;;;\n" +
					"FN:Jane Doe\n" +
					"ORG:ACME\\, Inc.\n" +
					"TEL:+4930123456\n" +
					"EMAIL:jane@example.com\n" +
					"ADR:;;;Berlin;;;\n" +
					"NOTE:Line 1\\nLine 2\n" +
					"END:VCARD",
			content
		)
		assertEquals("VCARD", VTypeParser.parseVType(content))
	}

	@Test
	fun requiresNameOrOrganizationForVCard() {
		assertEquals(
			KEY_FIRST_NAME,
			ContentTemplate.CONTACT.invalid(KEY_PHONE to "123").key
		)
		assertTrue(
			ContentTemplate.CONTACT.content(
				KEY_ORGANIZATION to "ACME"
			).contains("FN:ACME\n")
		)
	}

	@Test
	fun buildsTimedEventInUtc() {
		// 2026-12-08 14:00 in Berlin is 13:00 UTC.
		val start = 1796734800000L
		val content = ContentTemplate.EVENT.content(
			KEY_TITLE to "Meeting; Planning",
			KEY_START to start.toString(),
			KEY_END to (start + 90 * 60 * 1000).toString(),
			KEY_LOCATION to "Room 1"
		)
		assertEquals(
			"BEGIN:VEVENT\n" +
					"SUMMARY:Meeting\\; Planning\n" +
					"DTSTART:20261208T130000Z\n" +
					"DTEND:20261208T143000Z\n" +
					"LOCATION:Room 1\n" +
					"END:VEVENT",
			content
		)
		assertEquals("VEVENT", VTypeParser.parseVType(content))
	}

	@Test
	fun buildsAllDayEventWithExclusiveEnd() {
		val start = 1796734800000L
		val content = ContentTemplate.EVENT.content(
			KEY_TITLE to "Holiday",
			KEY_ALL_DAY to "true",
			KEY_START to start.toString(),
			KEY_END to (start + 24 * 60 * 60 * 1000).toString()
		)
		assertTrue(content.contains("DTSTART;VALUE=DATE:20261208\n"))
		assertTrue(content.contains("DTEND;VALUE=DATE:20261210\n"))
	}

	@Test
	fun rejectsEventEndingBeforeStart() {
		val invalid = ContentTemplate.EVENT.invalid(
			KEY_TITLE to "Oops",
			KEY_START to "2000",
			KEY_END to "1000"
		)
		assertEquals(KEY_END, invalid.key)
		assertEquals(R.string.error_end_before_start, invalid.messageResId)
	}

	@Test
	fun buildsEpcQrCode() {
		val name = "Wikimedia Foerdergesellschaft"
		val text = "Donation"
		val content = ContentTemplate.EPC.content(
			KEY_NAME to name,
			KEY_IBAN to "de33 1002 0500 0001 1947 00",
			KEY_BIC to "bfswde33ber",
			KEY_AMOUNT to "12,5",
			KEY_TEXT to text
		)
		assertEquals(
			"BCD\n002\n1\nSCT\nBFSWDE33BER\n$name\n" +
					"DE33100205000001194700\nEUR12.50\n\n\n$text",
			content
		)
		val parsed = EpcQrParser.parse(content)!!
		assertEquals("12.50", parsed[EpcQrElement.AMOUNT])
		assertEquals(text, parsed[EpcQrElement.TEXT])
	}

	@Test
	fun omitsTrailingEmptyEpcElements() {
		assertEquals(
			"BCD\n002\n1\nSCT\n\nJane Doe\nDE33100205000001194700",
			ContentTemplate.EPC.content(
				KEY_NAME to "Jane Doe",
				KEY_IBAN to "DE33100205000001194700"
			)
		)
	}

	@Test
	fun validatesEpcInput() {
		val name = "Jane Doe"
		val iban = "DE33100205000001194700"
		assertEquals(
			KEY_IBAN,
			ContentTemplate.EPC.invalid(
				KEY_NAME to name,
				KEY_IBAN to "DE34100205000001194700"
			).key
		)
		assertEquals(
			KEY_AMOUNT,
			ContentTemplate.EPC.invalid(
				KEY_NAME to name,
				KEY_IBAN to iban,
				KEY_AMOUNT to "0"
			).key
		)
		assertEquals(
			R.string.error_epc_reference_and_text,
			ContentTemplate.EPC.invalid(
				KEY_NAME to name,
				KEY_IBAN to iban,
				KEY_REFERENCE to "RF18539007547034",
				KEY_TEXT to "Invoice"
			).messageResId
		)
	}

	@Test
	fun parsesEpcWithLongestReference() {
		val prefix = "RF18"
		val reference = prefix + "5".repeat(EPC_MAX_REFERENCE_LENGTH - prefix.length)
		val content = ContentTemplate.EPC.content(
			KEY_NAME to "Jane Doe",
			KEY_IBAN to "DE33100205000001194700",
			KEY_REFERENCE to reference
		)
		assertEquals(reference, EpcQrParser.parse(content)?.get(EpcQrElement.REFERENCE))
	}

	@Test
	fun validatesIbanChecksum() {
		assertTrue("GB82WEST12345698765432".isValidIban())
		assertFalse("GB82WEST12345698765433".isValidIban())
	}

	@Test
	fun buildsGeoUri() {
		assertEquals(
			"geo:52.520008,-13.404954",
			ContentTemplate.LOCATION.content(
				KEY_LATITUDE to "+52,520008",
				KEY_LONGITUDE to "-13.404954"
			)
		)
		assertEquals(
			KEY_LATITUDE,
			ContentTemplate.LOCATION.invalid(
				KEY_LATITUDE to "91",
				KEY_LONGITUDE to "0"
			).key
		)
	}

	@Test
	fun buildsPhoneAndSms() {
		val phone = "0123"
		val message = "Hello: you"
		assertEquals(
			"tel:+4930123456",
			ContentTemplate.PHONE.content(KEY_PHONE to "+49 30 123456")
		)
		assertEquals(
			"SMSTO:$phone:$message",
			ContentTemplate.SMS.content(
				KEY_PHONE to phone,
				KEY_MESSAGE to message
			)
		)
		assertEquals(
			"SMSTO:$phone",
			ContentTemplate.SMS.content(KEY_PHONE to phone)
		)
		assertEquals(
			KEY_PHONE,
			ContentTemplate.PHONE.invalid(KEY_PHONE to "call me").key
		)
	}

	@Test
	fun buildsMailtoWithEncodedParameters() {
		val address = "jane@example.com"
		assertEquals(
			"mailto:$address?subject=Hi%20%26%20bye&body=A%0AB%3F",
			ContentTemplate.EMAIL.content(
				KEY_TO to address,
				KEY_SUBJECT to "Hi & bye",
				KEY_BODY to "A\nB?\n"
			)
		)
		assertEquals(
			"mailto:$address",
			ContentTemplate.EMAIL.content(KEY_TO to address)
		)
		assertEquals(
			KEY_TO,
			ContentTemplate.EMAIL.invalid(KEY_TO to "jane").key
		)
	}
}
