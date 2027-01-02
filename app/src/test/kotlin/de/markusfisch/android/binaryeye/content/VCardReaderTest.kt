package de.markusfisch.android.binaryeye.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VCardReaderTest {
	private val beginCard = "BEGIN:VCARD"
	private val endCard = "END:VCARD"
	private val fullName = "Jane Doe"

	@Test
	fun readsVCard3WithEscapesAndFolding() {
		val lastName = "Doe"
		val firstName = "Jane"
		val phone = "+49 30 123456"
		val email = "jane@example.com"
		val street = "Main Street 1"
		val city = "Berlin"
		val postalCode = "10115"
		val country = "Germany"
		val values = readVCardForForm(
			"$beginCard\r\n" +
					"VERSION:3.0\r\n" +
					"N:$lastName;$firstName;;;\r\n" +
					"FN:$fullName\r\n" +
					"ORG:ACME\\, Inc.;Sales\r\n" +
					"item1.TEL;TYPE=CELL:$phone\r\n" +
					"TEL;TYPE=WORK:+49 30 999\r\n" +
					"EMAIL:$email\r\n" +
					"ADR;TYPE=HOME:;;$street;$city;;$postalCode;$country\r\n" +
					"NOTE:First line\\nsecond\r\n" +
					"  line\r\n" +
					"PHOTO;ENCODING=b;TYPE=JPEG:AAAA\r\n" +
					"$endCard\r\n"
		)
		assertEquals(
			mapOf(
				KEY_LAST_NAME to lastName,
				KEY_FIRST_NAME to firstName,
				KEY_ORGANIZATION to "ACME, Inc.",
				KEY_PHONE to phone,
				KEY_EMAIL to email,
				KEY_STREET to street,
				KEY_CITY to city,
				KEY_POSTAL_CODE to postalCode,
				KEY_COUNTRY to country,
				KEY_NOTE to "First line\nsecond line"
			),
			values
		)
	}

	@Test
	fun readsQuotedPrintableVCard21() {
		val phone = "0123"
		val values = readVCardForForm(
			"$beginCard\n" +
					"VERSION:2.1\n" +
					"N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:M=C3=BCller;J=C3=\n" +
					"=BCrgen;;;\n" +
					"TEL;CELL:$phone\n" +
					endCard
		)
		assertEquals("Müller", values?.get(KEY_LAST_NAME))
		assertEquals("Jürgen", values?.get(KEY_FIRST_NAME))
		assertEquals(phone, values?.get(KEY_PHONE))
	}

	@Test
	fun onlyJoinsSoftLineBreaksForQuotedPrintableValues() {
		val note = "1+1="
		val values = readVCardForForm(
			"$beginCard\n" +
					"VERSION:2.1\n" +
					"NOTE;X-LABEL=QUOTED-PRINTABLE:$note\n" +
					"FN;quoted-printable:Jane=20=\n" +
					"Doe\n" +
					endCard
		)
		assertEquals(note, values?.get(KEY_NOTE))
		assertEquals(fullName, values?.get(KEY_FIRST_NAME))
	}

	@Test
	fun keepsWhiteSpaceAfterSoftLineBreaks() {
		val first = "Hello"
		for (second in listOf(" World", "\tWorld")) {
			val values = readVCardForForm(
				"$beginCard\n" +
						"NOTE;ENCODING=QUOTED-PRINTABLE:$first=\n" +
						"$second\n" +
						endCard
			)
			assertEquals(first + second, values?.get(KEY_NOTE))
		}
	}

	@Test
	fun ignoresEncodingNamesInsideQuotedParameters() {
		val note = "A=20B="
		for (closingQuote in listOf("\"", "")) {
			val values = readVCardForForm(
				"$beginCard\n" +
						"NOTE;X-LABEL=\"a;QUOTED-PRINTABLE;b$closingQuote:$note\n" +
						"FN:$fullName\n" +
						endCard
			)
			assertEquals(note, values?.get(KEY_NOTE))
			assertEquals(fullName, values?.get(KEY_FIRST_NAME))
		}
	}

	@Test
	fun keepsEqualsSignInFoldedQuotedParameter() {
		val prefix = "NOTE;X-LABEL=\"a;QUOTED-PRINTABLE;b:c="
		val suffix = "d\":Hello"
		val lines = "$prefix\r\n $suffix".unfoldContentLines()
		assertEquals(listOf(prefix + suffix), lines)
	}

	@Test
	fun keepsPropertiesWithUnclosedQuotes() {
		for (note in listOf("Hello: World", "Size 5\"", "A \"quoted\" word")) {
			val values = readVCardForForm(
				"$beginCard\nNOTE;X-LABEL=\"a;b:$note\n$endCard"
			)
			assertEquals(note, values?.get(KEY_NOTE))
		}
	}

	@Test
	fun fallsBackToFormattedNameAndTelUri() {
		val phone = "+1-555-0100"
		val values = readVCardForForm(
			"$beginCard\nVERSION:4.0\nFN:$fullName\nTEL;VALUE=uri:tel:$phone\n$endCard"
		)
		assertEquals(fullName, values?.get(KEY_FIRST_NAME))
		assertEquals(phone, values?.get(KEY_PHONE))
	}

	@Test
	fun roundTripsTheContactForm() {
		val firstName = "Jane"
		val organization = "A; B, C"
		val note = "Two\nlines"
		val content = (ContentTemplate.CONTACT.validateAndBuild(
			mapOf(
				KEY_FIRST_NAME to firstName,
				KEY_ORGANIZATION to organization,
				KEY_NOTE to note
			)
		) as TemplateResult.Content).text
		val values = readVCardForForm(content)
		assertEquals(firstName, values?.get(KEY_FIRST_NAME))
		assertEquals(organization, values?.get(KEY_ORGANIZATION))
		assertEquals(note, values?.get(KEY_NOTE))
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(readVCardForForm("Hello"))
		assertNull(readVCardForForm("BEGIN:VEVENT\nSUMMARY:x\nEND:VEVENT"))
		assertNull(
			readVCardForForm(
				"$beginCard\nFN:A\n$endCard\n$beginCard\nFN:B\n$endCard"
			)
		)
	}
}
