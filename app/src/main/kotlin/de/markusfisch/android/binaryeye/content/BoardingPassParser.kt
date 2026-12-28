package de.markusfisch.android.binaryeye.content

data class BoardingPass(
	val passenger: String,
	val legs: List<FlightLeg>,
	val baggageTags: List<String>
)

data class FlightLeg(
	val bookingCode: String,
	val from: String,
	val to: String,
	val flight: String,
	val date: FlightDate?,
	val compartment: String,
	val seat: String,
	val checkInNumber: String,
	val frequentFlyer: String
)

// Boarding passes don't have the year of the flight, but may have the
// year they were issued.
data class FlightDate(val dayOfYear: Int, val year: Int?)

/** Parses bar coded boarding passes (BCBP), IATA Resolution 792. */
object BoardingPassParser {
	private const val HEADER_LENGTH = 23
	private const val LEG_LENGTH = 37

	// Every character of fields of fixed length, blank if not used.
	private val headerRegex = Regex("M[1-9]([^\\p{Cntrl}]{20})[A-Z ]")
	private val legRegex = Regex(
		"([A-Z0-9 ]{7})" + // Booking code.
				"([A-Z]{3})([A-Z]{3})" + // Airports.
				"([A-Z0-9 ]{3})([0-9 ]{4}[A-Z ])" + // Carrier, flight.
				"([0-9]{3}| {3})" + // Day of the year.
				"([A-Z ])" + // Compartment.
				"([A-Z0-9 ]{4})" + // Seat.
				"([A-Z0-9 ]{5})" + // Check-in sequence number.
				"[A-Z0-9 ]" + // Passenger status.
				"([0-9A-Fa-f]{2})" // Size of the optional data.
	)

	private const val VERSION_MARK = '>'
	private const val SIZE_LENGTH = 2

	// Within the optional data that's there once.
	private const val ISSUE_DATE = 3
	private const val ISSUE_DATE_LENGTH = 4
	private const val BAGGAGE_TAGS = 11
	private const val BAGGAGE_TAG_LENGTH = 13
	private const val BAGGAGE_NUMBER_LENGTH = 10

	// Within the optional data of every leg.
	private const val FREQUENT_FLYER_AIRLINE = 18
	private const val FREQUENT_FLYER_NUMBER = 21
	private const val FREQUENT_FLYER_END = 37

	fun parse(text: String): BoardingPass? = parse(text, currentYear())

	internal fun parse(text: String, currentYear: Int): BoardingPass? {
		val header = headerRegex.matchEntire(text.take(HEADER_LENGTH))
			?: return null
		val legs = mutableListOf<FlightLeg>()
		var unique = ""
		var offset = HEADER_LENGTH
		repeat(text[1] - '0') { index ->
			val optional = offset + LEG_LENGTH
			val fields = legRegex.matchEntire(
				text.slice(offset, optional)
			)?.groupValues?.drop(1) ?: return null
			offset = optional + fields.last().toInt(16)
			var data = text.slice(optional, offset)
			if (index == 0) {
				// Without a version, there's only data for the airline.
				data = if (data.startsWith(VERSION_MARK)) data.drop(2) else ""
				unique = data.sized()
				data = data.drop(SIZE_LENGTH + unique.length)
			}
			legs.add(legFrom(fields, data.sized(), unique, currentYear))
		}
		return BoardingPass(
			passenger = passengerName(header.groupValues[1]),
			legs = legs,
			baggageTags = unique.drop(BAGGAGE_TAGS)
				.chunked(BAGGAGE_TAG_LENGTH)
				.mapNotNull(::baggageTag)
		)
	}

	private fun legFrom(
		fields: List<String>,
		optional: String,
		unique: String,
		currentYear: Int
	): FlightLeg {
		val (bookingCode, from, to, carrier, flight) = fields
		val (day, compartment, seat, checkInNumber) = fields.drop(5)
		return FlightLeg(
			bookingCode = bookingCode.trim(),
			from = from,
			to = to,
			flight = "${carrier.trim()} ${flight.withoutLeadingZeros()}".trim(),
			date = flightDate(
				day,
				unique.slice(ISSUE_DATE, ISSUE_DATE + ISSUE_DATE_LENGTH),
				currentYear
			),
			compartment = compartment.trim(),
			seat = seat.withoutLeadingZeros(),
			checkInNumber = checkInNumber.withoutLeadingZeros(),
			frequentFlyer = listOf(
				optional.slice(FREQUENT_FLYER_AIRLINE, FREQUENT_FLYER_NUMBER),
				optional.slice(FREQUENT_FLYER_NUMBER, FREQUENT_FLYER_END)
			).joinToString(" ") { it.trim() }.trim()
		)
	}

	private fun flightDate(
		day: String,
		issued: String,
		currentYear: Int
	): FlightDate? {
		val dayOfYear = day.toDayOfYear() ?: return null
		val issueDay = issued.drop(1).toDayOfYear()
		val issueYear = issued.take(1).toIntOrNull()
		if (issueDay == null || issueYear == null) {
			return FlightDate(dayOfYear, null)
		}
		// There's only the last digit of the year.
		val year = currentYear - (currentYear - issueYear) % 10
		return FlightDate(
			dayOfYear,
			// Issued before the turn of the year.
			if (dayOfYear < issueDay) year + 1 else year
		)
	}

	private fun String.toDayOfYear() = toIntOrNull()?.takeIf { it in 1..366 }

	// The last name comes first.
	private fun passengerName(name: String) = name.trim()
		.split('/', limit = 2)
		.reversed()
		.joinToString(" ") { it.trim() }
		.trim()

	// The tag of the first bag and how many bags with consecutive tags
	// there are.
	private fun baggageTag(field: String): String? {
		if (field.length < BAGGAGE_TAG_LENGTH || !field.isAsciiDigits()) {
			return null
		}
		val number = field.take(BAGGAGE_NUMBER_LENGTH)
		val count = field.drop(BAGGAGE_NUMBER_LENGTH).toInt()
		return if (count > 1) "$number ($count)" else number
	}

	private fun String.withoutLeadingZeros() = trim().trimStart('0')

	// Returns the data after its size.
	private fun String.sized(): String {
		val size = take(SIZE_LENGTH).toIntOrNull(16) ?: return ""
		return slice(SIZE_LENGTH, SIZE_LENGTH + size)
	}

	// Some boarding passes are shorter than they claim to be.
	private fun String.slice(start: Int, end: Int) = substring(
		start.coerceAtMost(length),
		end.coerceIn(start.coerceAtMost(length), length)
	)
}
