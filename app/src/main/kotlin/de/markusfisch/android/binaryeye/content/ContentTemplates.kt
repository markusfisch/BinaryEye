package de.markusfisch.android.binaryeye.content

import android.text.InputType
import de.markusfisch.android.binaryeye.R
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class FieldKind { TEXT, MULTILINE, CHOICE, CHECK, DATE_TIME }

class TemplateField(
	val key: String,
	val labelResId: Int,
	val kind: FieldKind = FieldKind.TEXT,
	val required: Boolean = false,
	val inputType: Int = TEXT_INPUT,
	// Remove surrounding white space from single line input.
	val trim: Boolean = kind == FieldKind.TEXT,
	val choices: List<Int> = emptyList(),
	// Hide the field if this returns false for the current values.
	val visibleIf: ((Map<String, String>) -> Boolean)? = null,
	// Only for DATE_TIME: hide the time part if this returns true.
	val dateOnlyIf: ((Map<String, String>) -> Boolean)? = null,
	// Initial value, given the current time in milliseconds.
	val initialValue: ((Long) -> String)? = null
)

sealed class TemplateResult {
	class Content(val text: String) : TemplateResult()
	class Invalid(val key: String, val messageResId: Int) : TemplateResult()
}

enum class ContentTemplate(
	val titleResId: Int,
	val fields: List<TemplateField>
) {
	TEXT(R.string.create_text_or_numbers, emptyList()) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		): TemplateResult = TemplateResult.Content(values[KEY_TEXT] ?: "")
	},
	WIFI(
		R.string.parsed_type_wifi_network, listOf(
			TemplateField(KEY_SSID, R.string.wifi_ssid, required = true, trim = false),
			TemplateField(
				KEY_SECURITY,
				R.string.wifi_type,
				FieldKind.CHOICE,
				choices = WifiSecurity.entries.map { it.labelResId }
			),
			TemplateField(
				KEY_PASSWORD,
				R.string.wifi_password,
				inputType = InputType.TYPE_CLASS_TEXT or
						InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
				trim = false,
				visibleIf = { it.wifiSecurity() != WifiSecurity.NONE }
			),
			TemplateField(KEY_HIDDEN, R.string.wifi_hidden, FieldKind.CHECK)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildWifi(values)
	},
	CONTACT(
		R.string.parsed_type_contact_card, listOf(
			TemplateField(KEY_FIRST_NAME, R.string.contact_first_name, inputType = NAME_INPUT),
			TemplateField(KEY_LAST_NAME, R.string.contact_last_name, inputType = NAME_INPUT),
			TemplateField(KEY_ORGANIZATION, R.string.contact_organization),
			TemplateField(
				KEY_PHONE,
				R.string.template_phone,
				inputType = InputType.TYPE_CLASS_PHONE
			),
			TemplateField(KEY_EMAIL, R.string.parsed_type_email, inputType = EMAIL_INPUT),
			TemplateField(KEY_WEBSITE, R.string.contact_website, inputType = URI_INPUT),
			TemplateField(KEY_STREET, R.string.contact_street, inputType = ADDRESS_INPUT),
			TemplateField(KEY_POSTAL_CODE, R.string.contact_postal_code, inputType = ADDRESS_INPUT),
			TemplateField(KEY_CITY, R.string.contact_city, inputType = ADDRESS_INPUT),
			TemplateField(KEY_COUNTRY, R.string.contact_country, inputType = ADDRESS_INPUT),
			TemplateField(KEY_NOTE, R.string.contact_note, FieldKind.MULTILINE)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildVCard(values)
	},
	EVENT(
		R.string.parsed_type_calendar_event, listOf(
			TemplateField(KEY_TITLE, R.string.event_title, required = true),
			TemplateField(KEY_ALL_DAY, R.string.event_all_day, FieldKind.CHECK),
			TemplateField(
				KEY_START,
				R.string.event_start,
				FieldKind.DATE_TIME,
				dateOnlyIf = { it[KEY_ALL_DAY] == "true" },
				initialValue = { nextFullHour(it).toString() }
			),
			TemplateField(
				KEY_END,
				R.string.event_end,
				FieldKind.DATE_TIME,
				dateOnlyIf = { it[KEY_ALL_DAY] == "true" },
				initialValue = { (nextFullHour(it) + HOUR).toString() }
			),
			TemplateField(KEY_LOCATION, R.string.template_location),
			TemplateField(KEY_DESCRIPTION, R.string.event_description, FieldKind.MULTILINE)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildVEvent(values, timeZone)
	},
	EPC(
		R.string.parsed_type_sepa_epc_qr, listOf(
			TemplateField(KEY_NAME, R.string.epc_name, required = true, inputType = NAME_INPUT),
			TemplateField(KEY_IBAN, R.string.epc_iban, required = true, inputType = CAPS_INPUT),
			TemplateField(KEY_BIC, R.string.epc_bic, inputType = CAPS_INPUT),
			TemplateField(
				KEY_AMOUNT,
				R.string.epc_amount,
				inputType = InputType.TYPE_CLASS_NUMBER or
						InputType.TYPE_NUMBER_FLAG_DECIMAL
			),
			TemplateField(KEY_TEXT, R.string.epc_text),
			TemplateField(KEY_REFERENCE, R.string.epc_reference, inputType = CAPS_INPUT)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildEpc(values)
	},
	LOCATION(
		R.string.template_location, listOf(
			TemplateField(
				KEY_LATITUDE,
				R.string.geo_latitude,
				required = true,
				inputType = COORDINATE_INPUT
			),
			TemplateField(
				KEY_LONGITUDE,
				R.string.geo_longitude,
				required = true,
				inputType = COORDINATE_INPUT
			)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildGeo(values)
	},
	PHONE(
		R.string.template_phone, listOf(
			TemplateField(
				KEY_PHONE,
				R.string.template_phone,
				required = true,
				inputType = InputType.TYPE_CLASS_PHONE
			)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		): TemplateResult {
			val number = values.phoneNumber(KEY_PHONE, true)
			return if (number is TemplateResult.Content) {
				TemplateResult.Content("tel:${number.text}")
			} else number
		}
	},
	SMS(
		R.string.template_sms, listOf(
			TemplateField(
				KEY_PHONE,
				R.string.template_phone,
				required = true,
				inputType = InputType.TYPE_CLASS_PHONE
			),
			TemplateField(KEY_MESSAGE, R.string.sms_message, FieldKind.MULTILINE)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		): TemplateResult {
			val number = values.phoneNumber(KEY_PHONE, true)
			if (number !is TemplateResult.Content) {
				return number
			}
			val message = values[KEY_MESSAGE] ?: ""
			return TemplateResult.Content(
				if (message.isEmpty()) {
					"SMSTO:${number.text}"
				} else {
					"SMSTO:${number.text}:$message"
				}
			)
		}
	},
	EMAIL(
		R.string.parsed_type_email, listOf(
			TemplateField(KEY_TO, R.string.email_to, required = true, inputType = EMAIL_INPUT),
			TemplateField(KEY_SUBJECT, R.string.email_subject),
			TemplateField(KEY_BODY, R.string.email_body, FieldKind.MULTILINE)
		)
	) {
		override fun build(
			values: Map<String, String>,
			timeZone: TimeZone
		) = buildMailto(values)
	};

	abstract fun build(
		values: Map<String, String>,
		timeZone: TimeZone = TimeZone.getDefault()
	): TemplateResult

	// Check required fields first, so every template can rely on them.
	fun validateAndBuild(
		values: Map<String, String>,
		timeZone: TimeZone = TimeZone.getDefault()
	): TemplateResult {
		for (field in fields) {
			if (field.required &&
				field.visibleIf?.invoke(values) != false &&
				values[field.key].isNullOrBlank()
			) {
				return TemplateResult.Invalid(
					field.key,
					R.string.error_required_field
				)
			}
		}
		return build(
			values.mapValues { (key, value) ->
				if (fields.find { it.key == key }?.trim == true) {
					value.trim()
				} else {
					value
				}
			},
			timeZone
		)
	}
}

enum class WifiSecurity(val labelResId: Int, val type: String) {
	WPA(R.string.wifi_security_wpa, "WPA"),
	SAE(R.string.wifi_security_sae, "SAE"),
	WEP(R.string.wifi_security_wep, "WEP"),
	NONE(R.string.wifi_security_none, "nopass")
}

const val KEY_TEXT = "text"
const val KEY_SSID = "ssid"
const val KEY_SECURITY = "security"
const val KEY_PASSWORD = "password"
const val KEY_HIDDEN = "hidden"
const val KEY_FIRST_NAME = "first_name"
const val KEY_LAST_NAME = "last_name"
const val KEY_ORGANIZATION = "organization"
const val KEY_PHONE = "phone"
const val KEY_EMAIL = "email"
const val KEY_WEBSITE = "website"
const val KEY_STREET = "street"
const val KEY_POSTAL_CODE = "postal_code"
const val KEY_CITY = "city"
const val KEY_COUNTRY = "country"
const val KEY_NOTE = "note"
const val KEY_TITLE = "title"
const val KEY_ALL_DAY = "all_day"
const val KEY_START = "start"
const val KEY_END = "end"
const val KEY_LOCATION = "location"
const val KEY_DESCRIPTION = "description"
const val KEY_NAME = "name"
const val KEY_IBAN = "iban"
const val KEY_BIC = "bic"
const val KEY_AMOUNT = "amount"
const val KEY_REFERENCE = "reference"
const val KEY_LATITUDE = "latitude"
const val KEY_LONGITUDE = "longitude"
const val KEY_MESSAGE = "message"
const val KEY_TO = "to"
const val KEY_SUBJECT = "subject"
const val KEY_BODY = "body"

private const val HOUR = 60L * 60L * 1000L
private const val TEXT_INPUT = InputType.TYPE_CLASS_TEXT
private const val NAME_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_VARIATION_PERSON_NAME or
		InputType.TYPE_TEXT_FLAG_CAP_WORDS
private const val ADDRESS_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS or
		InputType.TYPE_TEXT_FLAG_CAP_WORDS
private const val EMAIL_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
private const val URI_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_VARIATION_URI
private const val CAPS_INPUT = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
		InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
private const val COORDINATE_INPUT = InputType.TYPE_CLASS_NUMBER or
		InputType.TYPE_NUMBER_FLAG_DECIMAL or
		InputType.TYPE_NUMBER_FLAG_SIGNED

private fun nextFullHour(now: Long) = (now / HOUR + 1) * HOUR

private fun Map<String, String>.wifiSecurity() = WifiSecurity.entries.getOrElse(
	this[KEY_SECURITY]?.toIntOrNull() ?: 0
) { WifiSecurity.WPA }

private fun Map<String, String>.text(key: String) = this[key] ?: ""

private fun invalid(key: String, resId: Int = R.string.error_invalid_value) =
	TemplateResult.Invalid(key, resId)

private fun buildWifi(values: Map<String, String>): TemplateResult {
	val security = values.wifiSecurity()
	val ssid = values.text(KEY_SSID)
	val password = values.text(KEY_PASSWORD)
	if (ssid.isBlank()) {
		return invalid(KEY_SSID, R.string.error_required_field)
	}
	if (security != WifiSecurity.NONE && password.isEmpty()) {
		return invalid(KEY_PASSWORD, R.string.error_required_field)
	}
	when (security) {
		WifiSecurity.WPA -> if (!password.isValidWpaPassphrase()) {
			return invalid(KEY_PASSWORD)
		}

		// SAE has no raw hex keys.
		WifiSecurity.SAE -> if (
			password.length !in 8..63 ||
			password.any { it.code !in 32..126 }
		) {
			return invalid(KEY_PASSWORD)
		}

		WifiSecurity.WEP -> if (!password.isValidWepKey()) {
			return invalid(KEY_PASSWORD)
		}

		WifiSecurity.NONE -> Unit
	}
	val sb = StringBuilder("WIFI:T:${security.type};S:${ssid.escapeWifi()};")
	if (security != WifiSecurity.NONE) {
		sb.append("P:${password.escapeWifi()};")
	}
	if (values[KEY_HIDDEN] == "true") {
		sb.append("H:true;")
	}
	sb.append(';')
	return TemplateResult.Content(sb.toString())
}

private fun String.isValidWpaPassphrase() = when (length) {
	in 8..63 -> all { it.code in 32..126 }
	64 -> all { it.isHexDigit() }
	else -> false
}

private fun String.isValidWepKey() = when (length) {
	5, 13, 16 -> all { it.code in 32..126 }
	10, 26, 32 -> all { it.isHexDigit() }
	else -> false
}

private fun Char.isHexDigit() = this in '0'..'9' ||
		this in 'a'..'f' ||
		this in 'A'..'F'

private fun String.escapeWifi() = buildString {
	for (c in this@escapeWifi) {
		if (c in "\\;,:\"") {
			append('\\')
		}
		append(c)
	}
}

private fun buildVCard(values: Map<String, String>): TemplateResult {
	val first = values.text(KEY_FIRST_NAME)
	val last = values.text(KEY_LAST_NAME)
	val organization = values.text(KEY_ORGANIZATION)
	if (first.isEmpty() && last.isEmpty() && organization.isEmpty()) {
		return invalid(KEY_FIRST_NAME, R.string.error_required_field)
	}
	var phone = ""
	if (values.text(KEY_PHONE).isNotEmpty()) {
		when (val number = values.phoneNumber(KEY_PHONE, false)) {
			is TemplateResult.Content -> phone = number.text
			is TemplateResult.Invalid -> return number
		}
	}
	val email = values.text(KEY_EMAIL)
	if (email.isNotEmpty() && !email.isEmailAddress()) {
		return invalid(KEY_EMAIL)
	}
	val fullName = listOf(first, last).filter {
		it.isNotEmpty()
	}.joinToString(" ").ifEmpty { organization }
	val lines = mutableListOf(
		"BEGIN:VCARD",
		"VERSION:3.0",
		"N:${last.escapeVType()};${first.escapeVType()};;;",
		"FN:${fullName.escapeVType()}"
	)
	if (organization.isNotEmpty()) {
		lines.add("ORG:${organization.escapeVType()}")
	}
	if (phone.isNotEmpty()) {
		lines.add("TEL:$phone")
	}
	if (email.isNotEmpty()) {
		lines.add("EMAIL:${email.escapeVType()}")
	}
	values.text(KEY_WEBSITE).takeIf { it.isNotEmpty() }?.let {
		lines.add("URL:${it.escapeVType()}")
	}
	val street = values.text(KEY_STREET)
	val postalCode = values.text(KEY_POSTAL_CODE)
	val city = values.text(KEY_CITY)
	val country = values.text(KEY_COUNTRY)
	if (listOf(street, postalCode, city, country).any { it.isNotEmpty() }) {
		// PO box;extended address;street;locality;region;postal code;country
		lines.add(
			"ADR:;;${street.escapeVType()};${city.escapeVType()};;" +
					"${postalCode.escapeVType()};${country.escapeVType()}"
		)
	}
	values.text(KEY_NOTE).takeIf { it.isNotBlank() }?.let {
		lines.add("NOTE:${it.trim().escapeVType()}")
	}
	lines.add("END:VCARD")
	return TemplateResult.Content(lines.joinToString("\n"))
}

private fun buildVEvent(
	values: Map<String, String>,
	timeZone: TimeZone
): TemplateResult {
	val start = values[KEY_START]?.toLongOrNull() ?: return invalid(KEY_START)
	val end = values[KEY_END]?.toLongOrNull() ?: return invalid(KEY_END)
	val allDay = values[KEY_ALL_DAY] == "true"
	val lines = mutableListOf(
		"BEGIN:VEVENT",
		"SUMMARY:${values.text(KEY_TITLE).escapeVType()}"
	)
	if (allDay) {
		val startDay = startOfDay(start, timeZone)
		val endDay = startOfDay(end, timeZone)
		if (endDay < startDay) {
			return invalid(KEY_END, R.string.error_end_before_start)
		}
		val format = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
			this.timeZone = timeZone
		}
		// DTEND is exclusive, so it's the day after the last day.
		lines.add("DTSTART;VALUE=DATE:${format.format(startDay)}")
		lines.add("DTEND;VALUE=DATE:${format.format(addDays(endDay, 1, timeZone))}")
	} else {
		if (end < start) {
			return invalid(KEY_END, R.string.error_end_before_start)
		}
		val format = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
			this.timeZone = TimeZone.getTimeZone("UTC")
		}
		lines.add("DTSTART:${format.format(start)}")
		lines.add("DTEND:${format.format(end)}")
	}
	values.text(KEY_LOCATION).takeIf { it.isNotEmpty() }?.let {
		lines.add("LOCATION:${it.escapeVType()}")
	}
	values.text(KEY_DESCRIPTION).takeIf { it.isNotBlank() }?.let {
		lines.add("DESCRIPTION:${it.trim().escapeVType()}")
	}
	lines.add("END:VEVENT")
	return TemplateResult.Content(lines.joinToString("\n"))
}

private fun startOfDay(time: Long, timeZone: TimeZone) =
	Calendar.getInstance(timeZone).apply {
		timeInMillis = time
		set(Calendar.HOUR_OF_DAY, 0)
		set(Calendar.MINUTE, 0)
		set(Calendar.SECOND, 0)
		set(Calendar.MILLISECOND, 0)
	}.timeInMillis

private fun addDays(time: Long, days: Int, timeZone: TimeZone) =
	Calendar.getInstance(timeZone).apply {
		timeInMillis = time
		add(Calendar.DAY_OF_MONTH, days)
	}.timeInMillis

// RFC 6350/5545 text escaping.
private fun String.escapeVType() = buildString {
	for (c in this@escapeVType.replace("\r\n", "\n")) {
		when (c) {
			'\\' -> append("\\\\")
			';' -> append("\\;")
			',' -> append("\\,")
			'\n', '\r' -> append("\\n")
			else -> append(c)
		}
	}
}

private fun buildEpc(values: Map<String, String>): TemplateResult {
	val name = values.text(KEY_NAME)
	if (name.length > EPC_MAX_NAME_LENGTH) {
		return invalid(KEY_NAME)
	}
	val iban = values.text(KEY_IBAN).filterNot { it.isWhitespace() }.uppercase(Locale.US)
	if (!iban.isValidIban()) {
		return invalid(KEY_IBAN)
	}
	val bic = values.text(KEY_BIC).filterNot { it.isWhitespace() }.uppercase(Locale.US)
	if (bic.isNotEmpty() && !bic.matches(BIC_REGEX)) {
		return invalid(KEY_BIC)
	}
	val amount = values.text(KEY_AMOUNT).let {
		if (it.isEmpty()) {
			""
		} else {
			"EUR" + (it.toEpcAmount() ?: return invalid(KEY_AMOUNT))
		}
	}
	val reference = values.text(KEY_REFERENCE).filterNot {
		it.isWhitespace()
	}.uppercase(Locale.US)
	val text = values.text(KEY_TEXT)
	if (reference.isNotEmpty() && text.isNotEmpty()) {
		return invalid(KEY_REFERENCE, R.string.error_epc_reference_and_text)
	}
	if (reference.length > EPC_MAX_REFERENCE_LENGTH) {
		return invalid(KEY_REFERENCE)
	}
	if (text.length > EPC_MAX_TEXT_LENGTH) {
		return invalid(KEY_TEXT)
	}
	val lines = listOf(
		"BCD",
		"002",
		"1", // UTF-8
		"SCT",
		bic,
		name,
		iban,
		amount,
		"", // Purpose
		reference,
		text
	).dropLastWhile { it.isEmpty() }
	return TemplateResult.Content(lines.joinToString("\n"))
}

private val BIC_REGEX = "[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?".toRegex()
private val IBAN_REGEX = "[A-Z]{2}[0-9]{2}[A-Z0-9]{11,30}".toRegex()

internal fun String.isValidIban(): Boolean {
	if (!matches(IBAN_REGEX)) {
		return false
	}
	val rearranged = substring(4) + substring(0, 4)
	val digits = buildString {
		for (c in rearranged) {
			if (c.isDigit()) {
				append(c)
			} else {
				append(c - 'A' + 10)
			}
		}
	}
	return BigInteger(digits).mod(BigInteger.valueOf(97)) == BigInteger.ONE
}

private fun String.toEpcAmount(): String? {
	val normalized = replace(',', '.')
	if (!normalized.matches("\\d{1,9}(\\.\\d{1,2})?".toRegex())) {
		return null
	}
	val value = BigDecimal(normalized).setScale(2)
	if (value < BigDecimal("0.01")) {
		return null
	}
	return value.toPlainString()
}

private fun buildGeo(values: Map<String, String>): TemplateResult {
	val latitude = values.text(KEY_LATITUDE).toCoordinate(90.0)
		?: return invalid(KEY_LATITUDE)
	val longitude = values.text(KEY_LONGITUDE).toCoordinate(180.0)
		?: return invalid(KEY_LONGITUDE)
	return TemplateResult.Content("geo:$latitude,$longitude")
}

private fun String.toCoordinate(limit: Double): String? {
	val normalized = replace(',', '.')
	if (!normalized.matches("[+-]?\\d{1,3}(\\.\\d+)?".toRegex())) {
		return null
	}
	val value = normalized.toDouble()
	return if (value in -limit..limit) normalized.removePrefix("+") else null
}

private fun Map<String, String>.phoneNumber(
	key: String,
	required: Boolean
): TemplateResult {
	val number = text(key).filterNot { it in " -/().\t" }
	return if (number.matches("\\+?[0-9]+".toRegex())) {
		TemplateResult.Content(number)
	} else if (number.isEmpty() && required) {
		invalid(key, R.string.error_required_field)
	} else {
		invalid(key)
	}
}

private val EMAIL_REGEX = "[^\\s@,;:<>]+@[^\\s@,;:<>]+\\.[^\\s@,;:<>]+".toRegex()

private fun String.isEmailAddress() = matches(EMAIL_REGEX)

private fun buildMailto(values: Map<String, String>): TemplateResult {
	val to = values.text(KEY_TO)
	if (!to.isEmailAddress()) {
		return invalid(KEY_TO)
	}
	val params = listOf(
		"subject" to values.text(KEY_SUBJECT),
		"body" to values.text(KEY_BODY).trimEnd()
	).filter {
		it.second.isNotEmpty()
	}.joinToString("&") { (name, value) ->
		"$name=${value.encodeUriComponent()}"
	}
	return TemplateResult.Content(
		if (params.isEmpty()) "mailto:$to" else "mailto:$to?$params"
	)
}

private fun String.encodeUriComponent(): String = URLEncoder.encode(
	this,
	"UTF-8"
).replace("+", "%20")
