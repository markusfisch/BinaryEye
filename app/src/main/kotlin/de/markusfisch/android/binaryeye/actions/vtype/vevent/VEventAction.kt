package de.markusfisch.android.binaryeye.actions.vtype.vevent

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.IntentAction
import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.vtype.VTypeProperty
import de.markusfisch.android.binaryeye.content.unfoldContentLines
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object VEventAction : IntentAction() {
	override val iconResId: Int
		get() = R.drawable.ic_action_vevent
	override val titleResId: Int
		get() = R.string.vevent_add
	override val errorMsg: Int
		get() = R.string.vevent_failed

	override fun canExecuteOn(data: ByteArray): Boolean {
		val type = VTypeParser.parseVType(String(data))
		return type == "VEVENT" || type == "VCALENDAR"
	}

	override suspend fun createIntent(context: Context, data: ByteArray): Intent? {
		val info = eventProperties(String(data))

		return Intent(Intent.ACTION_EDIT).apply {
			type = "vnd.android.cursor.item/event"
			info["SUMMARY"]?.singleOrNull()?.also { title ->
				putExtra(CalendarContract.Events.TITLE, title.value)
			}
			info["DESCRIPTION"]?.singleOrNull()?.also { description ->
				putExtra(CalendarContract.Events.DESCRIPTION, description.value)
			}
			info["LOCATION"]?.singleOrNull()?.also { location ->
				putExtra(CalendarContract.Events.EVENT_LOCATION, location.value)
			}
			info["DTSTART"]?.singleOrNull()?.also { eventStart ->
				if (eventStart.info.any { it.equals("VALUE=DATE", true) }) {
					putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
				}
				eventStart.toDate()?.also {
					putExtra(
						CalendarContract.EXTRA_EVENT_BEGIN_TIME,
						it.time
					)
				}
			}
			info["DTEND"]?.singleOrNull()?.also { eventEnd ->
				eventEnd.toDate()?.also {
					putExtra(
						CalendarContract.EXTRA_EVENT_END_TIME,
						it.time
					)
				}
			}
		}
	}
}

private const val BEGIN = "BEGIN:"
private const val END = "END:"
private const val EVENT = "VEVENT"

// The properties of the first event, without those of other components
// like VTIMEZONE, which has its own DTSTART, or VALARM inside the event,
// which has its own DESCRIPTION. Falls back to all properties if there's
// no event.
internal fun eventProperties(data: String): Map<String, List<VTypeProperty>> {
	val lines = data.unfoldContentLines()
	val event = mutableListOf<String>()
	var depth = 0
	var found = false
	for (line in lines) {
		val trimmed = line.trim()
		when {
			trimmed.startsWith(BEGIN, true) -> if (depth > 0) {
				++depth
			} else if (trimmed.equals(BEGIN + EVENT, true)) {
				found = true
				depth = 1
			}

			trimmed.startsWith(END, true) -> if (depth > 0 && --depth == 0) {
				break
			}

			depth == 1 -> event.add(line)
		}
	}
	return VTypeParser.parseLines(if (found) event else lines)
}

private val dateFormats = listOf(
	"yyyy-MM-dd'T'HH:mm:ssXXX",
	"yyyy-MM-dd'T'HH:mm:ssZ",
	"yyyy-MM-dd'T'HH:mm:ssz",
	"yyyy-MM-dd'T'HH:mm:ss",
	"yyyyMMdd'T'HHmmssXXX",
	"yyyyMMdd'T'HHmmssZ",
	"yyyyMMdd'T'HHmmssz",
	"yyyyMMdd'T'HHmmss",
	"yyyy-MM-dd",
	"yyyyMMdd"
)

// A time without an offset is in the time zone given by TZID, or in
// the time zone of the device if there's none.
internal fun VTypeProperty.toDate(): Date? =
	dateFormats.simpleFindParse(value, timeZone())

private fun VTypeProperty.timeZone(): TimeZone? {
	val tzidParameter = "TZID="
	val id = info.find {
		it.startsWith(tzidParameter, true)
	}?.substring(tzidParameter.length)?.trim('"') ?: return null
	// getTimeZone() returns GMT for unknown ids.
	return TimeZone.getTimeZone(id).takeIf { it.id == id }
}

private fun List<String>.simpleFindParse(
	date: String,
	timeZone: TimeZone?
): Date? {
	for (pattern in this) {
		return SimpleDateFormat(
			pattern,
			Locale.getDefault()
		).apply {
			timeZone?.let { setTimeZone(it) }
		}.simpleParse(date) ?: continue
	}
	return null
}

private fun SimpleDateFormat.simpleParse(date: String): Date? = try {
	parse(date)
} catch (_: Exception) {
	null
}
