package de.markusfisch.android.binaryeye.actions.vtype.vevent

import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import org.junit.Assert.assertEquals
import org.junit.Test

class VEventPropertiesTest {
	private val start = "20261218T120000"
	private val description = "Meeting"

	@Test
	fun keepsQuotedPrintableInTheTitle() {
		val event = "BEGIN:VEVENT\nSUMMARY:QUOTED-PRINTABLE=\nDTSTART:$start\nEND:VEVENT"
		for (properties in listOf(VTypeParser.parseMap(event), eventProperties(event))) {
			assertEquals("QUOTED-PRINTABLE=", properties["SUMMARY"]?.singleOrNull()?.value)
			assertEquals(start, properties["DTSTART"]?.singleOrNull()?.value)
		}
	}

	@Test
	fun ignoresPropertiesOfOtherComponents() {
		val properties = eventProperties(
			listOf(
				"BEGIN:VCALENDAR",
				"BEGIN:VTIMEZONE",
				"TZID:Europe/Berlin",
				"BEGIN:STANDARD",
				"DTSTART:19701025T030000",
				"END:STANDARD",
				"END:VTIMEZONE",
				"BEGIN:VEVENT",
				"DTSTART;TZID=Europe/Berlin:$start",
				"DESCRIPTION:$description",
				"BEGIN:VALARM",
				"DESCRIPTION:Reminder",
				"END:VALARM",
				"END:VEVENT",
				"END:VCALENDAR"
			).joinToString("\r\n")
		)
		assertEquals(start, properties["DTSTART"]?.singleOrNull()?.value)
		assertEquals(description, properties["DESCRIPTION"]?.singleOrNull()?.value)
	}

	@Test
	fun keepsDelimitersInsideQuotedParameters() {
		val alternate = "ALTREP=\"https://example.org/a;b\""
		val properties = eventProperties(
			listOf(
				"BEGIN:VEVENT",
				"LOCATION;$alternate;LANGUAGE=en:Room 1\\, Berlin",
				"END:VEVENT"
			).joinToString("\r\n")
		)
		val location = properties["LOCATION"]?.singleOrNull()
		assertEquals("Room 1, Berlin", location?.value)
		assertEquals(listOf(alternate, "LANGUAGE=en"), location?.info)
	}

	@Test
	fun unescapesTextValues() {
		val properties = eventProperties(
			listOf(
				"BEGIN:VEVENT",
				"SUMMARY:Lunch\\, then talks",
				"LOCATION:Main Street 1\\; Room 2",
				"DESCRIPTION:First line\\nC:\\\\new",
				"END:VEVENT"
			).joinToString("\n")
		)
		assertEquals("Lunch, then talks", properties["SUMMARY"]?.singleOrNull()?.value)
		assertEquals("Main Street 1; Room 2", properties["LOCATION"]?.singleOrNull()?.value)
		assertEquals("First line\nC:\\new", properties["DESCRIPTION"]?.singleOrNull()?.value)
	}

	@Test
	fun unfoldsTextBeforeLookingForComponentBoundaries() {
		val properties = eventProperties(
			listOf(
				"BEGIN:VEVENT",
				"DESCRIPTION:WEEK",
				" END: Sunday",
				"SUMMARY:To ",
				"\tBEGIN: Monday",
				"DTSTART:$start",
				"END:VEVENT"
			).joinToString("\r\n")
		)
		assertEquals("WEEKEND: Sunday", properties["DESCRIPTION"]?.singleOrNull()?.value)
		assertEquals("To BEGIN: Monday", properties["SUMMARY"]?.singleOrNull()?.value)
		assertEquals(start, properties["DTSTART"]?.singleOrNull()?.value)
	}

	@Test
	fun ignoresAlarmsWithFoldedComponentBoundaries() {
		val properties = eventProperties(
			listOf(
				"BEGIN:VEVENT",
				"DESCRIPTION:$description",
				"BEGI",
				" N:VALARM",
				"DESCRIPTION:Reminder",
				"END:VALARM",
				"DTSTART:$start",
				"END:VEVENT"
			).joinToString("\r\n")
		)
		assertEquals(description, properties["DESCRIPTION"]?.singleOrNull()?.value)
		assertEquals(start, properties["DTSTART"]?.singleOrNull()?.value)
	}

	@Test
	fun unfoldsLongLines() {
		val properties = eventProperties(
			listOf(
				"BEGIN:VCALENDAR",
				"BEGIN:VEVENT",
				"DESCRIPTION:Bring the printed tic",
				" ket: it is checked at the door",
				"URL:https://example.org/a?b=1,2",
				"END:VEVENT",
				"END:VCALENDAR"
			).joinToString("\r\n")
		)
		assertEquals(
			"Bring the printed ticket: it is checked at the door",
			properties["DESCRIPTION"]?.singleOrNull()?.value
		)
		assertEquals("https://example.org/a?b=1,2", properties["URL"]?.singleOrNull()?.value)
	}

	@Test
	fun unescapesTheWholeCalendarForDisplay() {
		val properties = VTypeParser.parseMap(
			"BEGIN:VCALENDAR\nBEGIN:VEVENT\nSUMMARY:A\\, B\nEND:VEVENT\nEND:VCALENDAR"
		)
		assertEquals("A, B", properties["SUMMARY"]?.singleOrNull()?.value)
	}
}
