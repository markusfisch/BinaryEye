package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.Locale

private const val ALLERGY = "Penicillin"
private const val WEIGHT = "85.0"
private const val ON_DEMAND = "Bedarfsmedikation"
private const val REASON = "Bluthochdruck"
private const val HINT = "während der Mahlzeit"
private const val SUBSTANCE = "Ramipril"
private const val STRENGTH = "5 mg"
private const val PIECE = "Stück"
private const val MAXIMUM = "max. 3"
private const val REMARK = "Bitte messen Sie Ihren Blutdruck täglich!"
private const val PATIENT =
	"<P g=\"Michaela\" f=\"Musterhausen\" b=\"19361213\" s=\"W\" t=\"Dr.\"" +
			" v=\"von\" z=\"Freifrau\"/>"
private const val PATIENT_NAME = "Dr. Michaela Freifrau von Musterhausen"

@RunWith(RobolectricTestRunner::class)
class MedicationPlanParserTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val defaultLocale = Locale.getDefault()

	// Shortened example of the specification.
	private val example = plan(
		"""$PATIENT<A lanr="123456667" n="Dr. Manfred Überall"
 s="Hauptstraße 55" z="01234" c="Am Ort" p="04562-12345"
 e="m.ue@praxis-ueberall.de" t="2023-04-01T12:00:00"/>
<O ai="$ALLERGY" w="$WEIGHT"/>
<S><M f="TAB" m="1" du="1" i="$HINT" r="$REASON"><W w="$SUBSTANCE"
 s="$STRENGTH"/></M><M p="544786" m="20" v="10" dud="IE"/></S>
<S t="$ON_DEMAND"><M p="11084508" t="$MAXIMUM" du="5"/></S>
<S c="422"><X t="$REMARK"/></S>"""
	)

	@Before
	fun setUp() {
		Locale.setDefault(Locale.GERMANY)
	}

	@After
	fun tearDown() {
		Locale.setDefault(defaultLocale)
	}

	@Test
	fun parsesExample() {
		val medication = PlanMedication(
			productNumber = null,
			name = null,
			substances = listOf("$SUBSTANCE $STRENGTH"),
			form = "Tabletten",
			dosage = PlanDosage("1-0-0-0", null, PIECE, null),
			hint = HINT,
			reason = REASON,
			note = null
		)
		val unnamed = medication.copy(
			substances = emptyList(),
			form = null,
			hint = null,
			reason = null
		)
		assertEquals(
			MedicationPlan(
				page = null,
				pages = null,
				patient = Patient(PATIENT_NAME, "19361213", "W", null),
				issuer = PlanIssuer(
					"Dr. Manfred Überall",
					"Hauptstraße 55",
					"01234 Am Ort",
					"04562-12345",
					"m.ue@praxis-ueberall.de",
					"2023-04-01T12:00:00"
				),
				condition = PatientCondition(
					ALLERGY, WEIGHT, null, null,
					pregnant = false,
					breastfeeding = false,
					note = null
				),
				sections = listOf(
					PlanSection(
						null, listOf(
							medication,
							unnamed.copy(
								productNumber = "00544786",
								dosage = PlanDosage("20-0-10-0", null, "IE", null)
							)
						)
					),
					PlanSection(
						ON_DEMAND, listOf(
							unnamed.copy(
								productNumber = "11084508",
								dosage = PlanDosage(null, MAXIMUM, "Hub", null)
							)
						)
					),
					PlanSection("Wichtige Angaben", listOf(PlanText(REMARK)))
				)
			),
			MedicationPlanParser.parse(example)
		)
	}

	@Test
	fun rejectsOtherContent() {
		assertNull(MedicationPlanParser.parse(""))
		assertNull(MedicationPlanParser.parse("<MPX v=\"1\"/>"))
		assertNull(MedicationPlanParser.parse(plan("")))
		// Incomplete because a part of the medication may be missing.
		assertNull(MedicationPlanParser.parse(example.dropLast(1)))
		assertNull(MedicationPlanParser.parse(example.substringBefore("<X")))
	}

	@Test
	fun showsExample() {
		val parsed = show(example)

		assertEquals(ParsedContentType.MEDICATION_PLAN, parsed.type)
		assertEquals(PATIENT_NAME, parsed.getContentPreview("", ByteArray(0)))
		assertEquals(
			listOf(
				"$SUBSTANCE $STRENGTH",
				"Tabletten",
				label(R.string.medication_schedule, "1-0-0-0 $PIECE"),
				label(R.string.medication_hint, HINT),
				label(R.string.medication_reason, REASON)
			).joinToString("\n"),
			parsed.valueFor(R.string.medication)
		)
		assertEquals(
			"PZN 11084508\n" +
					label(R.string.medication_dosage, "$MAXIMUM Hub"),
			parsed.valueFor(ON_DEMAND)
		)
		assertEquals(
			label(R.string.medication_allergies, ALLERGY) + "\n$WEIGHT kg",
			parsed.valueFor(R.string.medication_patient_condition)
		)
		assertEquals(
			"13. Dezember 1936",
			parsed.valueFor(R.string.idl_date_of_birth)
		)
	}

	@Test
	fun showsDayOfWeeklyDosage() {
		mapOf(
			"1" to "Montag",
			"3" to "Mittwoch",
			"7" to "Sonntag",
			// Must not get lost.
			"8" to "8"
		).forEach { (day, dayName) ->
			val weekly = label(R.string.medication_weekly, dayName)
			val schedule = label(R.string.medication_schedule, "0-0-2-0 $PIECE")
			assertEquals(
				"Methotrexat\n$weekly\n$schedule",
				show(
					plan(
						"<S><M a=\"Methotrexat\" v=\"2\" du=\"1\" wo=\"$day\"/></S>"
					)
				).valueFor(R.string.medication)
			)
		}
	}

	@Test
	fun showsPageAndIncompleteDate() {
		val year = "19360000"
		val parsed = show(
			"<MP v=\"028\" a=\"1\" z=\"2\"><P f=\"M\" b=\"$year\"/></MP>"
		)
		assertEquals("1 / 2", parsed.valueFor(R.string.medication_page))
		assertEquals(year, parsed.valueFor(R.string.idl_date_of_birth))
	}

	private fun plan(content: String) =
		"<MP v=\"027\" U=\"F5FDC0E5E10E44EFBAC1D4A2B540A957\" l=\"de-DE\">" +
				"$content</MP>"

	private fun show(text: String) =
		parseData(context, text, text.toByteArray(), "DataMatrix")

	private fun label(resId: Int, value: String) =
		"${context.getString(resId)}: $value"
}
