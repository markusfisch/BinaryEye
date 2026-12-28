package de.markusfisch.android.binaryeye.content

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.StringReader

data class MedicationPlan(
	val page: String?,
	val pages: String?,
	val patient: Patient?,
	val issuer: PlanIssuer?,
	val condition: PatientCondition?,
	val sections: List<PlanSection>
)

data class Patient(
	val name: String,
	val birthDate: String?,
	val sex: String?,
	val insuranceNumber: String?
)

data class PlanIssuer(
	val name: String?,
	val street: String?,
	val city: String,
	val phone: String?,
	val email: String?,
	val date: String?
)

data class PatientCondition(
	val allergies: String?,
	val weight: String?,
	val height: String?,
	val creatinine: String?,
	val pregnant: Boolean,
	val breastfeeding: Boolean,
	val note: String?
)

data class PlanSection(
	val heading: String?,
	val entries: List<PlanEntry>
)

sealed class PlanEntry

data class PlanText(val text: String) : PlanEntry()

data class PlanRecipe(val text: String, val note: String?) : PlanEntry()

/** Often there's just the number of the product (PZN) and no name. */
data class PlanMedication(
	val productNumber: String?,
	val name: String?,
	val substances: List<String>,
	val form: String?,
	val dosage: PlanDosage?,
	val hint: String?,
	val reason: String?,
	val note: String?
) : PlanEntry()

/** The schedule is what to take in the morning, at noon, in the evening
 * and at night. If there's a day, it's for that day of the week only. */
data class PlanDosage(
	val schedule: String?,
	val text: String?,
	val unit: String?,
	val weeklyOn: String?
)

/** Parses the 2D code of the German standard medication plan (BMP), as in
 * the specification according to § 31a SGB V, version 2.8. */
object MedicationPlanParser {
	private const val PLAN = "MP"
	private const val PATIENT = "P"
	private const val ISSUER = "A"
	private const val CONDITION = "O"
	private const val SECTION = "S"
	private const val MEDICATION = "M"
	private const val SUBSTANCE = "W"
	private const val RECIPE = "R"
	private const val TEXT = "X"

	private const val PRODUCT_NUMBER_LENGTH = 8
	private const val NONE = "0"
	private const val TRUE = "1"

	private val planRegex = Regex("^<$PLAN\\s")
	private val scheduleAttributes = listOf("m", "d", "v", "h")

	fun parse(s: String): MedicationPlan? {
		val xml = s.trim()
		if (!planRegex.containsMatchIn(xml)) {
			return null
		}
		return try {
			Xml.newPullParser().run {
				setInput(StringReader(xml))
				readPlan()
			}.takeIf {
				it.patient != null || it.sections.isNotEmpty()
			}
		} catch (_: XmlPullParserException) {
			null
		} catch (_: IOException) {
			null
		}
	}

	private fun XmlPullParser.readPlan(): MedicationPlan {
		nextTag()
		val page = attribute("a")
		val pages = attribute("z")
		var patient: Patient? = null
		var issuer: PlanIssuer? = null
		var condition: PatientCondition? = null
		val sections = mutableListOf<PlanSection>()
		forEachChild {
			when (name) {
				PATIENT -> patient = readPatient()
				ISSUER -> issuer = readIssuer()
				CONDITION -> condition = readCondition()
				SECTION -> sections.add(readSection())
			}
		}
		return MedicationPlan(page, pages, patient, issuer, condition, sections)
	}

	private fun XmlPullParser.readPatient() = Patient(
		// Title, first name, suffix, prefix and last name.
		name = joinAttributes("t", "g", "z", "v", "f"),
		birthDate = attribute("b"),
		sex = attribute("s"),
		insuranceNumber = attribute("egk")
	)

	private fun XmlPullParser.readIssuer() = PlanIssuer(
		name = attribute("n"),
		street = attribute("s"),
		city = joinAttributes("z", "c"),
		phone = attribute("p"),
		email = attribute("e"),
		date = attribute("t")
	)

	private fun XmlPullParser.readCondition() = PatientCondition(
		allergies = attribute("ai"),
		weight = attribute("w"),
		height = attribute("h"),
		creatinine = attribute("c"),
		pregnant = attribute("p") == TRUE,
		breastfeeding = attribute("b") == TRUE,
		note = attribute("x")
	)

	private fun XmlPullParser.readSection(): PlanSection {
		val heading = attribute("t")
			?: attribute("c")?.let { planHeadings[it] }
		val entries = mutableListOf<PlanEntry>()
		forEachChild {
			when (name) {
				MEDICATION -> entries.add(readMedication())
				RECIPE -> attribute("t")?.let {
					entries.add(PlanRecipe(it, attribute("x")))
				}

				TEXT -> attribute("t")?.let { entries.add(PlanText(it)) }
			}
		}
		return PlanSection(heading, entries)
	}

	private fun XmlPullParser.readMedication(): PlanMedication {
		val substances = mutableListOf<String>()
		// Attributes are gone when the children have been read.
		val medication = PlanMedication(
			productNumber = attribute("p")
				?.padStart(PRODUCT_NUMBER_LENGTH, '0'),
			name = attribute("a"),
			substances = substances,
			form = attribute("fd")
				?: attribute("f")?.let { planForms[it] ?: it },
			dosage = readDosage(),
			hint = attribute("i"),
			reason = attribute("r"),
			note = attribute("x")
		)
		forEachChild {
			if (name == SUBSTANCE) {
				// Name and strength.
				substances.add(joinAttributes("w", "s"))
			}
		}
		return medication
	}

	private fun XmlPullParser.readDosage(): PlanDosage? {
		val doses = scheduleAttributes.map { attribute(it) }
		val schedule = if (doses.any { it != null }) {
			doses.joinToString("-") { it ?: NONE }
		} else {
			null
		}
		val text = attribute("t")
		if (schedule == null && text == null) {
			return null
		}
		return PlanDosage(
			schedule = schedule,
			text = text,
			unit = attribute("dud")
				?: attribute("du")?.let { planUnits[it] ?: it },
			weeklyOn = attribute("wo")
		)
	}

	// Leaves the parser at the end of the current element.
	private inline fun XmlPullParser.forEachChild(read: () -> Unit) {
		val parent = depth
		while (next() != XmlPullParser.END_TAG || depth > parent) {
			if (eventType == XmlPullParser.END_DOCUMENT) {
				throw XmlPullParserException("Unexpected end")
			}
			if (eventType == XmlPullParser.START_TAG && depth == parent + 1) {
				read()
			}
		}
	}

	private fun XmlPullParser.joinAttributes(vararg names: String) =
		names.mapNotNull { attribute(it) }.joinToString(" ")

	// Line breaks are encoded as tildes.
	private fun XmlPullParser.attribute(name: String): String? =
		getAttributeValue(null, name)
			?.replace('~', '\n')
			?.trim()
			?.takeIf { it.isNotEmpty() }
}
