package de.markusfisch.android.binaryeye.actions.vtype.vevent

import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.vtype.VTypeProperty
import org.junit.Assert.assertEquals
import org.junit.Test

class VEventPropertiesTest {
	private val start = "20261218T120000"
	private val description = "Meeting"
	private val lineBreak = "\r\n"
	private val summaryName = "SUMMARY"
	private val startName = "DTSTART"
	private val descriptionName = "DESCRIPTION"
	private val locationName = "LOCATION"
	private val urlName = "URL"
	private val beginCalendar = "BEGIN:VCALENDAR"
	private val endCalendar = "END:VCALENDAR"
	private val beginEvent = "BEGIN:VEVENT"
	private val endEvent = "END:VEVENT"
	private val endAlarm = "END:VALARM"
	private val alarmDescription = "$descriptionName:Reminder"

	@Test
	fun keepsQuotedPrintableInTheTitle() {
		val title = "QUOTED-PRINTABLE="
		val event = "$beginEvent\n$summaryName:$title\n$startName:$start\n$endEvent"
		for (properties in listOf(VTypeParser.parseMap(event), eventProperties(event))) {
			assertEquals(title, properties.valueOf(summaryName))
			assertEquals(start, properties.valueOf(startName))
		}
	}

	@Test
	fun ignoresPropertiesOfOtherComponents() {
		val timeZone = "Europe/Berlin"
		val properties = eventProperties(
			listOf(
				beginCalendar,
				"BEGIN:VTIMEZONE",
				"TZID:$timeZone",
				"BEGIN:STANDARD",
				"$startName:19701025T030000",
				"END:STANDARD",
				"END:VTIMEZONE",
				beginEvent,
				"$startName;TZID=$timeZone:$start",
				"$descriptionName:$description",
				"BEGIN:VALARM",
				alarmDescription,
				endAlarm,
				endEvent,
				endCalendar
			).joinToString(lineBreak)
		)
		assertEquals(start, properties.valueOf(startName))
		assertEquals(description, properties.valueOf(descriptionName))
	}

	@Test
	fun keepsDelimitersInsideQuotedParameters() {
		val language = "LANGUAGE=en"
		val alternate = "ALTREP=\"https://example.org/a;b\""
		val properties = eventProperties(
			listOf(
				beginEvent,
				"$locationName;$alternate;$language:Room 1\\, Berlin",
				endEvent
			).joinToString(lineBreak)
		)
		val location = properties[locationName]?.singleOrNull()
		assertEquals("Room 1, Berlin", location?.value)
		assertEquals(listOf(alternate, language), location?.info)
	}

	@Test
	fun unescapesTextValues() {
		val properties = eventProperties(
			listOf(
				beginEvent,
				"$summaryName:Lunch\\, then talks",
				"$locationName:Main Street 1\\; Room 2",
				"$descriptionName:First line\\nC:\\\\new",
				endEvent
			).joinToString("\n")
		)
		assertEquals("Lunch, then talks", properties.valueOf(summaryName))
		assertEquals("Main Street 1; Room 2", properties.valueOf(locationName))
		assertEquals("First line\nC:\\new", properties.valueOf(descriptionName))
	}

	@Test
	fun unfoldsTextBeforeLookingForComponentBoundaries() {
		val properties = eventProperties(
			listOf(
				beginEvent,
				"$descriptionName:WEEK",
				" END: Sunday",
				"$summaryName:To ",
				"\tBEGIN: Monday",
				"$startName:$start",
				endEvent
			).joinToString(lineBreak)
		)
		assertEquals("WEEKEND: Sunday", properties.valueOf(descriptionName))
		assertEquals("To BEGIN: Monday", properties.valueOf(summaryName))
		assertEquals(start, properties.valueOf(startName))
	}

	@Test
	fun ignoresAlarmsWithFoldedComponentBoundaries() {
		val properties = eventProperties(
			listOf(
				beginEvent,
				"$descriptionName:$description",
				"BEGI",
				" N:VALARM",
				alarmDescription,
				endAlarm,
				"$startName:$start",
				endEvent
			).joinToString(lineBreak)
		)
		assertEquals(description, properties.valueOf(descriptionName))
		assertEquals(start, properties.valueOf(startName))
	}

	@Test
	fun unfoldsLongLines() {
		val url = "https://example.org/a?b=1,2"
		val properties = eventProperties(
			listOf(
				beginCalendar,
				beginEvent,
				"$descriptionName:Bring the printed tic",
				" ket: it is checked at the door",
				"$urlName:$url",
				endEvent,
				endCalendar
			).joinToString(lineBreak)
		)
		assertEquals(
			"Bring the printed ticket: it is checked at the door",
			properties.valueOf(descriptionName)
		)
		assertEquals(url, properties.valueOf(urlName))
	}

	@Test
	fun unescapesTheWholeCalendarForDisplay() {
		val properties = VTypeParser.parseMap(
			"$beginCalendar\n$beginEvent\n$summaryName:A\\, B\n$endEvent\n$endCalendar"
		)
		assertEquals("A, B", properties.valueOf(summaryName))
	}

	private fun Map<String, List<VTypeProperty>>.valueOf(
		name: String
	): String? = this[name]?.singleOrNull()?.value
}
