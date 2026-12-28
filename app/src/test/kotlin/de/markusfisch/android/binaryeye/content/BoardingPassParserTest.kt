package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val YEAR = 2026
private const val PASSENGER = "LUC DESMARAIS"
private const val HEADER = "DESMARAIS/LUC       E"
private const val BOOKING_CODE = "ABC123"
private const val DAY = 226
private const val LEG = "$BOOKING_CODE YULFRAAC 0834 ${DAY}F001A0025 1"
private const val UNIQUE = "181WW6225BAC 0014123456003"
private const val REPEATED = "2A0141234567890 1AC AC 1234567890123    4PCY"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class BoardingPassParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()

	// Example of IATA Resolution 792, with data for the airline and a
	// signature.
	private val full = "M1$HEADER${LEG}4D>6$UNIQUE${REPEATED}LX58Z" +
			"^164GIWVC5EH7JNT684FVNJ91W2QA4DVN5J8K4F0L0GEQ3DF5TGBN8709" +
			"HKT5D3DW3GBHFCVHMY7J5T6HFR41W2QA4DVN5J8K4F0L0GE"
	private val short = "M1$HEADER${LEG}00"
	private val leg = FlightLeg(
		bookingCode = BOOKING_CODE,
		from = "YUL",
		to = "FRA",
		flight = "AC 834",
		date = FlightDate(DAY, YEAR),
		compartment = "F",
		seat = "1A",
		checkInNumber = "25",
		frequentFlyer = "AC 1234567890123"
	)

	@Test
	fun parsesAllData() {
		assertEquals(
			BoardingPass(PASSENGER, listOf(leg), listOf("0014123456 (3)")),
			parse(full)
		)
	}

	@Test
	fun parsesRequiredDataOnly() {
		assertEquals(
			BoardingPass(
				PASSENGER,
				listOf(leg.copy(date = FlightDate(DAY, null), frequentFlyer = "")),
				emptyList()
			),
			parse(short)
		)
	}

	@Test
	fun parsesSeveralLegs() {
		val second = "DEF456 FRAGVALH 3664 227C012C0002 1"
		val unique = "0B1WW6225BAC "
		val size = "%02X".format(2 + unique.length + REPEATED.length)
		for ((data, frequentFlyer) in listOf(
			"00" to "",
			"2C$REPEATED" to leg.frequentFlyer
		)) {
			assertEquals(
				listOf(
					leg,
					FlightLeg(
						bookingCode = "DEF456",
						from = "FRA",
						to = "GVA",
						flight = "LH 3664",
						date = FlightDate(DAY + 1, YEAR),
						compartment = "C",
						seat = "12C",
						checkInNumber = "2",
						frequentFlyer = frequentFlyer
					)
				),
				parse("M2$HEADER$LEG$size>6$unique$REPEATED$second$data")?.legs
			)
		}
	}

	@Test
	fun findsYearOfFlight() {
		fun yearOf(issued: String, currentYear: Int) = BoardingPassParser.parse(
			full.replace("6225", issued),
			currentYear
		)!!.legs.first().date!!.year

		assertEquals(2016, yearOf("6225", 2025))
		assertEquals(YEAR, yearOf("6225", YEAR + 1))
		// Issued at the end of the year before.
		assertEquals(YEAR, yearOf("5360", YEAR))
		assertNull(yearOf("    ", YEAR))
	}

	@Test
	fun acceptsDataThatIsShorterThanItsSize() {
		for (length in short.length..full.length) {
			assertNotNull(parse(full.take(length)))
		}
	}

	@Test
	fun ignoresDataForAirline() {
		assertEquals(parse(short), parse("M1$HEADER${LEG}05LX58Z"))
	}

	@Test
	fun acceptsOpenFlights() {
		assertNull(
			parse(short.replace("0834 $DAY", "        "))!!.legs.first().date
		)
	}

	@Test
	fun rejectsOtherContent() {
		listOf(
			"",
			"M1",
			"M1 is a tank and not a boarding pass, even if this text is long enough",
			short.dropLast(1),
			short.replace("M1", "M2"),
			short.replace("M1", "M0"),
			short.replace("YUL", "Yul"),
			short.replace('/', '\n')
		).forEach {
			assertNull(it, parse(it))
		}
	}

	@Test
	fun showsBoardingPass() {
		val parsed = parseData(context, short, short.toByteArray(), "Aztec")

		assertEquals(ParsedContentType.BOARDING_PASS, parsed.type)
		assertEquals(PASSENGER, parsed.valueFor(R.string.bcbp_passenger))
		assertEquals("August 14", parsed.valueFor(R.string.bcbp_date))
		assertEquals(
			"AC 834, YUL – FRA",
			parsed.getContentPreview(short, ByteArray(0))
		)
		assertEquals("August 14, $YEAR", FlightDate(DAY, YEAR).format())
	}

	private fun parse(text: String) = BoardingPassParser.parse(text, YEAR)
}
