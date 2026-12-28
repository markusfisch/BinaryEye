package de.markusfisch.android.binaryeye.content

import android.text.format.DateFormat
import java.text.SimpleDateFormat
import java.util.GregorianCalendar
import java.util.Locale

private const val DAY = "MMMMd"
private const val DAY_AND_YEAR = "y$DAY"

// Omits the year if it's unknown. The current one is as good as any to
// get the day then, because it's only wrong by a day in leap years.
internal fun FlightDate.format(): String {
	val locale = Locale.getDefault()
	val date = GregorianCalendar(year ?: currentYear(), 0, 1).apply {
		set(GregorianCalendar.DAY_OF_YEAR, dayOfYear)
	}.time
	return SimpleDateFormat(
		DateFormat.getBestDateTimePattern(
			locale,
			if (year != null) DAY_AND_YEAR else DAY
		),
		locale
	).format(date)
}
