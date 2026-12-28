package de.markusfisch.android.binaryeye.content

import android.content.Context
import de.markusfisch.android.binaryeye.R
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun MedicationPlan.toFields(context: Context): List<ParsedField> {
	val fields = mutableListOf<ParsedField>()
	patient?.run {
		fields.addField(R.string.epc_name, name)
	}
	if (page != null) {
		fields.addField(
			R.string.medication_page,
			listOfNotNull(page, pages).joinToString(" / ")
		)
	}
	sections.forEach { section ->
		section.entries.forEach {
			fields.addField(
				section.heading ?: if (it is PlanText) {
					R.string.epc_information
				} else {
					R.string.medication
				},
				it.format(context)
			)
		}
	}
	patient?.run {
		fields.addField(
			R.string.idl_date_of_birth,
			birthDate?.formatDate("yyyyMMdd") {
				DateFormat.getDateInstance(DateFormat.LONG)
			}
		)
		fields.addField(R.string.idl_sex, sex)
		fields.addField(R.string.medication_insurance_number, insuranceNumber)
	}
	fields.addField(
		R.string.medication_patient_condition,
		condition?.format(context)
	)
	issuer?.run {
		fields.addField(
			R.string.medication_printed_by,
			joinLines(name, street, city, phone, email)
		)
		fields.addField(
			R.string.medication_printed_on,
			date?.formatDate("yyyy-MM-dd'T'HH:mm:ss") {
				DateFormat.getDateTimeInstance(
					DateFormat.LONG,
					DateFormat.SHORT
				)
			}
		)
	}
	return fields
}

private fun PlanEntry.format(context: Context): String = when (this) {
	is PlanText -> text
	is PlanRecipe -> joinLines(text, note)
	is PlanMedication -> joinLines(
		joinLines(name, substances.joinToString(" / "), form),
		productNumber?.let { "PZN $it" },
		dosage?.format(context),
		context.label(R.string.medication_hint, hint),
		context.label(R.string.medication_reason, reason),
		note
	)
}

private fun PlanDosage.format(context: Context): String = joinLines(
	// Comes first because taking it every day may be dangerous.
	context.label(R.string.medication_weekly, weeklyOn?.let(::dayOfWeek)),
	context.label(R.string.medication_schedule, schedule?.withUnit(unit)),
	context.label(R.string.medication_dosage, text?.withUnit(unit))
)

private fun PatientCondition.format(context: Context): String = joinLines(
	context.label(R.string.medication_allergies, allergies),
	context.getString(R.string.medication_pregnant).takeIf { pregnant },
	context.getString(R.string.medication_breastfeeding)
		.takeIf { breastfeeding },
	weight?.withUnit("kg"),
	height?.withUnit("cm"),
	context.label(
		R.string.medication_creatinine,
		creatinine?.withUnit("mg/dl")
	),
	note
)

private fun String.withUnit(unit: String?) =
	if (unit != null) "$this $unit" else this

private fun Context.label(resId: Int, value: String?): String? =
	value?.let { "${getString(resId)}: $it" }

private fun joinLines(vararg lines: String?) = lines
	.filterNot { it.isNullOrEmpty() }
	.joinToString("\n")

// Monday is one in the plan. What isn't a day is better shown than hidden.
private fun dayOfWeek(day: String): String = when (day.toIntOrNull()) {
	in 1..6 -> day.toInt() + 1
	7 -> Calendar.SUNDAY
	else -> null
}?.let { DateFormatSymbols.getInstance().weekdays[it] } ?: day

// Dates may be incomplete.
private fun String.formatDate(
	pattern: String,
	format: () -> DateFormat
): String = parseDate(pattern)?.let { format().format(it) } ?: this

private fun String.parseDate(pattern: String): Date? = try {
	SimpleDateFormat(pattern, Locale.US).apply {
		isLenient = false
	}.parse(this)
} catch (_: ParseException) {
	null
}
