package de.markusfisch.android.binaryeye.actions.vtype.vevent

import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.vtype.VTypeProperty
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class VEventDateTest {
	private val time = "20260701T100000"
	private val newYork = "TZID=America/New_York"
	private val utcPattern = "yyyyMMdd'T'HHmmssXXX"
	private lateinit var deviceTimeZone: TimeZone

	@Before
	fun setDeviceTimeZone() {
		deviceTimeZone = TimeZone.getDefault()
		TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
	}

	@After
	fun resetDeviceTimeZone() {
		TimeZone.setDefault(deviceTimeZone)
	}

	private fun utc(text: String) =
		SimpleDateFormat(utcPattern, Locale.US).parse(text)

	@Test
	fun usesTimeZoneOfTzid() {
		// New York is four hours behind UTC in July.
		assertEquals(
			utc("${time}Z")?.time?.plus(4 * 3600_000L),
			VTypeProperty(listOf(newYork), time).toDate()?.time
		)
	}

	@Test
	fun readsTzidFromEvent() {
		val start = VTypeParser.parseMap(
			"BEGIN:VEVENT\nDTSTART;$newYork:$time\nEND:VEVENT"
		)["DTSTART"]?.singleOrNull()
		assertEquals(
			VTypeProperty(listOf(newYork), time).toDate(),
			start?.toDate()
		)
	}

	@Test
	fun usesTimeZoneOfDeviceWithoutTzid() {
		// Berlin is two hours ahead of UTC in July.
		assertEquals(
			utc("${time}Z")?.time?.minus(2 * 3600_000L),
			VTypeProperty(emptyList(), time).toDate()?.time
		)
	}

	@Test
	fun usesTimeZoneOfDeviceForUnknownTzid() {
		assertEquals(
			VTypeProperty(emptyList(), time).toDate(),
			VTypeProperty(listOf("TZID=Not/AZone"), time).toDate()
		)
	}

	@Test
	fun explicitOffsetWins() {
		val utcTime = "${time}Z"
		assertEquals(
			utc(utcTime),
			VTypeProperty(listOf(newYork), utcTime).toDate()
		)
	}
}
