package de.markusfisch.android.binaryeye.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VCardReaderTest {
	@Test
	fun readsVCard3WithEscapesAndFolding() {
		val values = readVCardForForm(
			"BEGIN:VCARD\r\n" +
					"VERSION:3.0\r\n" +
					"N:Doe;Jane;;;\r\n" +
					"FN:Jane Doe\r\n" +
					"ORG:ACME\\, Inc.;Sales\r\n" +
					"item1.TEL;TYPE=CELL:+49 30 123456\r\n" +
					"TEL;TYPE=WORK:+49 30 999\r\n" +
					"EMAIL:jane@example.com\r\n" +
					"ADR;TYPE=HOME:;;Main Street 1;Berlin;;10115;Germany\r\n" +
					"NOTE:First line\\nsecond\r\n" +
					"  line\r\n" +
					"PHOTO;ENCODING=b;TYPE=JPEG:AAAA\r\n" +
					"END:VCARD\r\n"
		)
		assertEquals(
			mapOf(
				KEY_LAST_NAME to "Doe",
				KEY_FIRST_NAME to "Jane",
				KEY_ORGANIZATION to "ACME, Inc.",
				KEY_PHONE to "+49 30 123456",
				KEY_EMAIL to "jane@example.com",
				KEY_STREET to "Main Street 1",
				KEY_CITY to "Berlin",
				KEY_POSTAL_CODE to "10115",
				KEY_COUNTRY to "Germany",
				KEY_NOTE to "First line\nsecond line"
			),
			values
		)
	}

	@Test
	fun readsQuotedPrintableVCard21() {
		val values = readVCardForForm(
			"BEGIN:VCARD\n" +
					"VERSION:2.1\n" +
					"N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:M=C3=BCller;J=C3=\n" +
					"=BCrgen;;;\n" +
					"TEL;CELL:0123\n" +
					"END:VCARD"
		)
		assertEquals("Müller", values?.get(KEY_LAST_NAME))
		assertEquals("Jürgen", values?.get(KEY_FIRST_NAME))
		assertEquals("0123", values?.get(KEY_PHONE))
	}

	@Test
	fun onlyJoinsSoftLineBreaksForQuotedPrintableValues() {
		val values = readVCardForForm(
			"BEGIN:VCARD\n" +
					"VERSION:2.1\n" +
					"NOTE;X-LABEL=QUOTED-PRINTABLE:1+1=\n" +
					"FN;quoted-printable:Jane=20=\n" +
					"Doe\n" +
					"END:VCARD"
		)
		assertEquals("1+1=", values?.get(KEY_NOTE))
		assertEquals("Jane Doe", values?.get(KEY_FIRST_NAME))
	}

	@Test
	fun keepsWhiteSpaceAfterSoftLineBreaks() {
		val first = "Hello"
		for (second in listOf(" World", "\tWorld")) {
			val values = readVCardForForm(
				"BEGIN:VCARD\n" +
						"NOTE;ENCODING=QUOTED-PRINTABLE:$first=\n" +
						"$second\n" +
						"END:VCARD"
			)
			assertEquals(first + second, values?.get(KEY_NOTE))
		}
	}

	@Test
	fun ignoresEncodingNamesInsideQuotedParameters() {
		val values = readVCardForForm(
			"BEGIN:VCARD\n" +
					"NOTE;X-LABEL=\"a;QUOTED-PRINTABLE;b\":A=20B=\n" +
					"FN:Jane Doe\n" +
					"END:VCARD"
		)
		assertEquals("A=20B=", values?.get(KEY_NOTE))
		assertEquals("Jane Doe", values?.get(KEY_FIRST_NAME))
	}

	@Test
	fun keepsPropertiesWithUnclosedQuotes() {
		for (note in listOf("Hello: World", "Size 5\"", "A \"quoted\" word")) {
			val values = readVCardForForm(
				"BEGIN:VCARD\nNOTE;X-LABEL=\"a;b:$note\nEND:VCARD"
			)
			assertEquals(note, values?.get(KEY_NOTE))
		}
	}

	@Test
	fun fallsBackToFormattedNameAndTelUri() {
		val values = readVCardForForm(
			"BEGIN:VCARD\nVERSION:4.0\nFN:Jane Doe\nTEL;VALUE=uri:tel:+1-555-0100\nEND:VCARD"
		)
		assertEquals("Jane Doe", values?.get(KEY_FIRST_NAME))
		assertEquals("+1-555-0100", values?.get(KEY_PHONE))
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
				"BEGIN:VCARD\nFN:A\nEND:VCARD\nBEGIN:VCARD\nFN:B\nEND:VCARD"
			)
		)
	}
}
