package de.markusfisch.android.binaryeye.actions.vtype.vevent

import org.junit.Assert.assertEquals
import org.junit.Test

class VEventPropertiesTest {
	private val start = "20261218T120000"
	private val description = "Meeting"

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
}
