package de.markusfisch.android.binaryeye.content

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdlParserTest {
	@Test
	fun parsesAamvaData() {
		val iin = "636014"
		val familyName = "SAMPLE"
		val firstName = "JOHN"
		val info = IdlParser.parse(
			"@\n\u001e\rANSI ${iin}090102DL00410278ZC03190024" +
					"DLDAQD1234562\nDCS$familyName\nDAC$firstName\nDBC1\n" +
					"DBB01011980\r"
		)
		assertEquals(iin, info?.iin)
		assertEquals(familyName, info?.elements?.get("DCS"))
		assertEquals(firstName, info?.elements?.get("DAC"))
		assertEquals("M", info?.elements?.get("DBC"))
	}

	@Test
	fun parsesOlderAamvaData() {
		val familyName = "SAMPLE"
		val info = IdlParser.parse(
			"@\n\u001e\rAAMVA6360140101DL00290180DLDCS$familyName\n" +
					"DCTJOHN\nDBC2\r"
		)
		assertEquals(familyName, info?.elements?.get("DCS"))
		assertEquals("F", info?.elements?.get("DBC"))
	}

	@Test
	fun ignoresDataWithoutHeader() {
		// Lines of a calendar event start like element ids, but it's
		// no driver's license.
		assertNull(
			IdlParser.parse(
				"BEGIN:VCALENDAR\nBEGIN:VEVENT\n" +
						"DTSTART;TZID=America/New_York:20270115T100000\n" +
						"DTEND;TZID=America/New_York:20270115T113000\n" +
						"DESCRIPTION:Event\nEND:VEVENT\nEND:VCALENDAR"
			)
		)
		assertNull(IdlParser.parse("DEAR JOHN\nDEAR MARY\nDEAR SUE"))
		assertNull(IdlParser.parse("ZIP 12345\nZONE A\nZAP"))
	}
}
