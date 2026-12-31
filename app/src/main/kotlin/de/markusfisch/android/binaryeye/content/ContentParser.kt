package de.markusfisch.android.binaryeye.content

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.actions.ActionRegistry
import de.markusfisch.android.binaryeye.actions.mail.MatMsg
import de.markusfisch.android.binaryeye.actions.mail.MatMsgAction
import de.markusfisch.android.binaryeye.actions.otpauth.OtpauthAction
import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.vtype.vcard.VCardAction
import de.markusfisch.android.binaryeye.actions.vtype.vcard.readableValue
import de.markusfisch.android.binaryeye.actions.vtype.vevent.VEventAction
import de.markusfisch.android.binaryeye.actions.web.WebAction
import de.markusfisch.android.binaryeye.actions.wifi.WifiAction
import de.markusfisch.android.binaryeye.actions.wifi.WifiConnector
import de.markusfisch.android.binaryeye.database.contentBytes
import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal
import java.text.DateFormat

enum class ParsedContentType(
	val resId: Int
) {
	UNKNOWN(0),
	DEUTSCHE_POST(R.string.parsed_type_deutsche_post),
	JSON(R.string.parsed_type_json),
	INTERNATIONAL_DRIVER_LICENSE(
		R.string.parsed_type_international_driver_license
	),
	DIGITAL_SEAL(R.string.parsed_type_digital_seal),
	SEPA_EPC_QR(R.string.parsed_type_sepa_epc_qr),
	EMV_PAYMENT(R.string.parsed_type_emv_payment),
	SWISS_QR_BILL(R.string.parsed_type_swiss_qr_bill),
	EMAIL(R.string.parsed_type_email),
	URL(R.string.parsed_type_url),
	OTP(R.string.parsed_type_otp),
	CONTACT_CARD(R.string.parsed_type_contact_card),
	CALENDAR_EVENT(R.string.parsed_type_calendar_event),
	WIFI_NETWORK(R.string.parsed_type_wifi_network),
	GS1_DATA(R.string.parsed_type_gs1_data),
	GS1_PRODUCT(R.string.parsed_type_gs1_product),
	BOARDING_PASS(R.string.parsed_type_boarding_pass),
	GERMAN_RECEIPT(R.string.parsed_type_german_receipt),
	MEDICATION_PLAN(R.string.parsed_type_medication_plan),
	ESIM(R.string.parsed_type_esim),
	EASY_CONNECT(R.string.parsed_type_easy_connect),
	OTP_EXPORT(R.string.parsed_type_otp_export),
	AUSTRIAN_RECEIPT(R.string.parsed_type_austrian_receipt),
	PORTUGUESE_INVOICE(R.string.parsed_type_portuguese_invoice),
	CZECH_PAYMENT(R.string.parsed_type_emv_payment),
	SERBIAN_PAYMENT(R.string.parsed_type_emv_payment),
	UPI_PAYMENT(R.string.parsed_type_emv_payment),
	BITCOIN_PAYMENT(R.string.parsed_type_bitcoin_payment),
	NANO_PAYMENT(R.string.parsed_type_nano_payment),
	TWO_D_DOC(R.string.parsed_type_2d_doc),
	PHARMACY_PRODUCT(R.string.parsed_type_pharmacy_product);
}

data class ParsedData(
	val type: ParsedContentType,
	val fields: List<ParsedField>,
	val sealStatus: SealStatus? = null
)

data class ParsedField(
	val key: Any,
	val value: CharSequence?,
	val link: String? = null,
	// Hidden until tapped, so nobody can read it in passing.
	val isSecret: Boolean = false
)

// Properties that don't say anything about the contact.
private val vCardEnvelope = setOf("BEGIN", "VERSION", "END")

fun parseData(
	context: Context,
	text: String,
	rawBytes: ByteArray,
	format: String,
	action: Action? = null
): ParsedData {
	val bytes = contentBytes(text, rawBytes)
	val resolvedAction = action ?: ActionRegistry.getAction(bytes, format)
	val fields = mutableListOf<ParsedField>()

	DeutschePostParser.parse(bytes, format)?.let {
		fields.addField(
			context.getString(R.string.tracking_number),
			it.label,
			it.link,
		)
		return ParsedData(ParsedContentType.DEUTSCHE_POST, fields)
	}

	val medication = Gs1MedicationParser.parse(text, bytes, format)
	if (medication != null) {
		fields.addField(R.string.gs1_gtin, medication.gtin)
		fields.addField(R.string.gs1_expiry, medication.expiry)
		fields.addField(R.string.gs1_batch, medication.batch)
		fields.addField(R.string.gs1_serial, medication.serial)
		medication.nationalIdentifiers.forEach { (ai, value) ->
			fields.addField(R.string.gs1_national_id, "AI $ai: $value")
		}
		return ParsedData(ParsedContentType.GS1_DATA, fields)
	}

	try {
		fields.addField(R.string.formatted_json, JSONObject(text).toString(2))
		return ParsedData(ParsedContentType.JSON, fields)
	} catch (_: JSONException) {
		// Ignore
	}

	IdlParser.parse(String(bytes))?.takeIf {
		// Prevents other data from being interpreted as IDL.
		it.elements.size > 2
	}?.let {
		fields.addField("IIN", it.iin)
		it.elements.forEach { (id, value) ->
			fields.addField(context.idlToRes(id), value)
		}
		return ParsedData(ParsedContentType.INTERNATIONAL_DRIVER_LICENSE, fields)
	}

	SealParser.parse(context, bytes)?.let { seal ->
		seal.fields.forEach { vf ->
			fields.addField(vf.name, vf.value)
		}
		return ParsedData(ParsedContentType.DIGITAL_SEAL, fields, seal.status)
	}

	EpcQrParser.parse(text)?.let {
		fields.addAll(it.map { (id, value) ->
			ParsedField(context.epcQrToRes(id), value)
		})
		return ParsedData(ParsedContentType.SEPA_EPC_QR, fields)
	}

	SwissQrBillParser.parse(text)?.let { bill ->
		fields.addField(R.string.epc_name, bill.payee.name)
		fields.addField(R.string.qr_bill_address, bill.payee.address)
		fields.addField(R.string.epc_iban, bill.iban)
		fields.addField(R.string.epc_amount, bill.amount)
		fields.addField(R.string.emv_currency, bill.currency)
		fields.addField(R.string.epc_reference, bill.reference)
		fields.addField(R.string.epc_text, bill.message)
		bill.debtor?.let {
			fields.addField(
				R.string.qr_bill_payable_by,
				"${it.name}\n${it.address}".trim()
			)
		}
		bill.information.forEach {
			fields.addField(R.string.epc_information, it)
		}
		return ParsedData(ParsedContentType.SWISS_QR_BILL, fields)
	}

	EmvQrParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		fields.addField(R.string.epc_amount, payment.amount)
		fields.addField(R.string.emv_currency, payment.currency)
		fields.addField(R.string.contact_city, payment.city)
		fields.addField(R.string.contact_country, payment.country)
		payment.accounts.forEach {
			fields.addField(R.string.emv_account, it)
		}
		fields.addField(R.string.emv_bill_number, payment.billNumber)
		fields.addField(R.string.epc_reference, payment.reference)
		fields.addField(R.string.epc_purpose, payment.purpose)
		if (!payment.validChecksum) {
			fields.addField(
				R.string.emv_checksum,
				context.getString(R.string.error_invalid_value)
			)
		}
		return ParsedData(ParsedContentType.EMV_PAYMENT, fields)
	}

	Gs1Parser.parse(text, bytes, format)?.let { elements ->
		fields.addAll(elements.map { it.toField() })
		return ParsedData(ParsedContentType.GS1_PRODUCT, fields)
	}

	BoardingPassParser.parse(text)?.let { pass ->
		fields.addField(R.string.bcbp_passenger, pass.passenger)
		pass.legs.forEach { leg ->
			fields.addField(R.string.bcbp_flight, leg.flight)
			fields.addField(R.string.bcbp_route, "${leg.from} – ${leg.to}")
			fields.addField(R.string.bcbp_date, leg.date?.format())
			fields.addField(R.string.bcbp_seat, leg.seat)
			fields.addField(R.string.bcbp_class, leg.compartment)
			fields.addField(R.string.bcbp_booking_code, leg.bookingCode)
			fields.addField(R.string.bcbp_check_in_number, leg.checkInNumber)
			fields.addField(R.string.bcbp_frequent_flyer, leg.frequentFlyer)
		}
		pass.baggageTags.forEach {
			fields.addField(R.string.bcbp_baggage_tag, it)
		}
		return ParsedData(ParsedContentType.BOARDING_PASS, fields)
	}

	GermanReceiptParser.parse(text)?.let { receipt ->
		receipt.turnovers?.run {
			fields.addField(R.string.epc_amount, total.withCurrency())
			fields.addTurnover(R.string.receipt_standard_rate, standard)
			fields.addTurnover(R.string.receipt_reduced_rate, reduced)
			average.forEach {
				fields.addTurnover(R.string.receipt_average_rate, it)
			}
			fields.addTurnover(R.string.receipt_untaxed, untaxed)
		}
		receipt.payments.forEach {
			fields.addField(
				if (it.cash) {
					R.string.receipt_paid_cash
				} else {
					R.string.receipt_paid_cashless
				},
				it.amount.withCurrency(it.currency)
			)
		}
		fields.addField(R.string.event_start, receipt.start.format())
		fields.addField(R.string.event_end, receipt.end.format())
		fields.addField(R.string.receipt_type, receipt.type)
		fields.addField(
			R.string.receipt_register_serial,
			receipt.registerSerial
		)
		fields.addField(
			R.string.receipt_security_module_serial,
			receipt.securityModuleSerial
		)
		fields.addField(
			R.string.receipt_transaction_number,
			receipt.transactionNumber
		)
		fields.addField(
			R.string.receipt_signature_counter,
			receipt.signatureCounter
		)
		return ParsedData(ParsedContentType.GERMAN_RECEIPT, fields)
	}

	AustrianReceiptParser.parse(text)?.run {
		fields.addField(R.string.epc_amount, total.withCurrency())
		fields.addTurnover(R.string.receipt_standard_rate, standard)
		reduced.forEach {
			fields.addTurnover(R.string.receipt_reduced_rate, it)
		}
		fields.addTurnover(R.string.receipt_special_rate, special)
		fields.addTurnover(R.string.receipt_untaxed, untaxed)
		fields.addField(
			R.string.receipt_date,
			time.formatDate(DATE_TIME_PATTERN, ::mediumDateTimeFormat)
		)
		fields.addField(R.string.receipt_type, type)
		fields.addField(R.string.receipt_number, number)
		fields.addField(R.string.receipt_register_serial, registerId)
		return ParsedData(ParsedContentType.AUSTRIAN_RECEIPT, fields)
	}

	PortugueseInvoiceParser.parse(text)?.run {
		fields.addField(R.string.epc_amount, total.withCurrency())
		fields.addField(
			R.string.receipt_type,
			listOfNotNull(
				type,
				context.getString(R.string.receipt_cancelled)
					.takeIf { cancelled }
			).joinToString(", ")
		)
		fields.addTurnover(R.string.receipt_standard_rate, standard)
		fields.addTurnover(R.string.receipt_intermediate_rate, intermediate)
		fields.addTurnover(R.string.receipt_reduced_rate, reduced)
		fields.addTurnover(R.string.receipt_untaxed, untaxed)
		fields.addTurnover(R.string.receipt_taxes, taxes)
		fields.addField(
			R.string.receipt_date,
			date.formatDate(DATE_PATTERN, ::mediumDateFormat)
		)
		fields.addField(R.string.receipt_number, number)
		fields.addField("ATCUD", uniqueCode)
		fields.addField(R.string.receipt_issuer_tax_number, issuer)
		fields.addField(R.string.receipt_customer_tax_number, customer)
		fields.addField(R.string.epc_information, information)
		return ParsedData(ParsedContentType.PORTUGUESE_INVOICE, fields)
	}

	MedicationPlanParser.parse(text)?.let { plan ->
		return ParsedData(
			ParsedContentType.MEDICATION_PLAN,
			plan.toFields(context)
		)
	}

	EsimParser.parse(text)?.let { esim ->
		fields.addField(R.string.esim_server, esim.server)
		fields.addField(R.string.esim_activation_code, esim.matchingId)
		fields.addField("OID", esim.serverOid)
		if (esim.needsConfirmationCode) {
			fields.addField(
				R.string.esim_confirmation_code,
				context.getString(R.string.esim_required)
			)
		}
		return ParsedData(ParsedContentType.ESIM, fields)
	}

	EasyConnectParser.parse(text)?.let { device ->
		fields.addField(R.string.epc_information, device.information)
		fields.addField(R.string.easy_connect_mac_address, device.macAddress)
		fields.addField(R.string.easy_connect_channels, device.channels)
		fields.addField(R.string.epc_version, device.version)
		fields.addField(R.string.easy_connect_public_key, device.publicKey)
		return ParsedData(ParsedContentType.EASY_CONNECT, fields)
	}

	OtpExportParser.parse(text)?.let { export ->
		if (export.parts > 1) {
			fields.addField(
				R.string.otp_export_part,
				"${export.part} / ${export.parts}"
			)
		}
		export.accounts.forEach { fields.addAccount(it) }
		return ParsedData(ParsedContentType.OTP_EXPORT, fields)
	}

	CzechPaymentParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		fields.addField(R.string.epc_iban, payment.iban)
		fields.addField(R.string.epc_bic, payment.bic)
		fields.addField(R.string.epc_amount, payment.amount)
		fields.addField(R.string.emv_currency, payment.currency)
		fields.addField(R.string.epc_text, payment.message)
		payment.symbols.forEach { (name, value) ->
			fields.addField(name, value)
		}
		fields.addField(R.string.epc_reference, payment.reference)
		fields.addField(
			R.string.gs1_due_date,
			payment.dueDate?.formatDate(DATE_PATTERN, ::mediumDateFormat)
		)
		payment.otherAccounts.forEach {
			fields.addField(R.string.emv_account, it)
		}
		return ParsedData(ParsedContentType.CZECH_PAYMENT, fields)
	}

	SerbianPaymentParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		fields.addField(R.string.epc_amount, payment.amount)
		fields.addField(R.string.emv_currency, payment.currency)
		fields.addField(R.string.emv_account, payment.account)
		fields.addField(R.string.epc_text, payment.purpose)
		fields.addField(R.string.epc_reference, payment.reference)
		fields.addField(R.string.epc_purpose, payment.paymentCode)
		fields.addField(R.string.qr_bill_payable_by, payment.payer)
		return ParsedData(ParsedContentType.SERBIAN_PAYMENT, fields)
	}

	UpiPaymentParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		fields.addField(R.string.epc_amount, payment.amount)
		fields.addField(R.string.emv_currency, payment.currency)
		fields.addField(R.string.emv_account, payment.address)
		fields.addField(R.string.epc_text, payment.note)
		fields.addField(R.string.epc_reference, payment.reference)
		fields.addField(R.string.parsed_type_url, payment.url)
		return ParsedData(ParsedContentType.UPI_PAYMENT, fields)
	}

	BitcoinPaymentParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		payment.amount?.let {
			fields.addField(R.string.epc_amount, it)
			fields.addField(
				R.string.emv_currency,
				BitcoinPaymentParser.CURRENCY
			)
		}
		fields.addField(R.string.epc_text, payment.message)
		fields.addField(R.string.emv_account, payment.address)
		payment.alternatives.forEach { (name, value) ->
			fields.addField(name, value)
		}
		return ParsedData(ParsedContentType.BITCOIN_PAYMENT, fields)
	}

	NanoPaymentParser.parse(text)?.let { payment ->
		fields.addField(R.string.epc_name, payment.name)
		payment.amount?.let {
			fields.addField(R.string.epc_amount, it)
			fields.addField(
				R.string.emv_currency,
				NanoPaymentParser.CURRENCY
			)
		}
		fields.addField(R.string.epc_text, payment.message)
		fields.addField(R.string.emv_account, payment.address)
		return ParsedData(ParsedContentType.NANO_PAYMENT, fields)
	}

	TwoDDocParser.parse(String(bytes))?.let { doc ->
		fields.addField(R.string.vds_document_type, doc.type)
		doc.fields.forEach { (name, value) ->
			fields.addField(name, value)
		}
		fields.addField(R.string.idl_date_of_issue, doc.issueDate)
		fields.addField(R.string.vds_signing_date, doc.signingDate)
		fields.addField(R.string.vds_issuing_country, doc.country)
		fields.addField(
			R.string.idb_signature_verification,
			context.getString(R.string.signature_not_verified)
		)
		return ParsedData(ParsedContentType.TWO_D_DOC, fields)
	}

	PharmacyProductParser.parse(String(bytes))?.let { product ->
		fields.addField(PZN, product.pzn)
		fields.addField(R.string.gs1_expiry, product.expiry)
		fields.addField(R.string.gs1_batch, product.batch)
		fields.addField(R.string.gs1_serial, product.serial)
		fields.addField(
			R.string.gs1_production_date,
			product.productionDate
		)
		product.gtins.forEach {
			fields.addField(R.string.gs1_gtin, it)
		}
		return ParsedData(ParsedContentType.PHARMACY_PRODUCT, fields)
	}

	when (resolvedAction) {
		is MatMsgAction -> MatMsg(text).run {
			fields.addField(R.string.email_to, to)
			fields.addField(R.string.email_subject, sub)
			fields.addField(R.string.email_body, body)
			return ParsedData(ParsedContentType.EMAIL, fields)
		}

		is VCardAction -> {
			(VTypeParser.parseMap(text) - vCardEnvelope).forEach { (key, properties) ->
				fields.addField(key, properties.joinToString("\n") {
					it.readableValue(key)
				})
			}
			return ParsedData(ParsedContentType.CONTACT_CARD, fields)
		}

		is VEventAction -> {
			VTypeParser.parseMap(text).forEach { (key, properties) ->
				fields.addField(key, properties.joinToString("\n") { it.value })
			}
			return ParsedData(ParsedContentType.CALENDAR_EVENT, fields)
		}

		is WebAction -> try {
			text.toUri().run {
				fields.addField(R.string.scheme, scheme)
				fields.addField(R.string.host, host)
				fields.addField(R.string.query, query)
				gs1Elements()?.let { elements ->
					fields.addAll(elements.map { it.toField() })
				}
			}
			return ParsedData(ParsedContentType.URL, fields)
		} catch (_: Exception) {
			// Ignore
		}

		is OtpauthAction -> try {
			text.toUri().run {
				val label = pathSegments.firstOrNull()?.let {
					Uri.decode(it)
				} ?: ""
				val colonIdx = label.indexOf(':')
				val issuerFromLabel = if (colonIdx >= 0) {
					label.substring(0, colonIdx)
				} else {
					null
				}
				val account = if (colonIdx >= 0) {
					label.substring(colonIdx + 1).trim()
				} else {
					label
				}
				val issuer = getQueryParameter("issuer") ?: issuerFromLabel
				fields.addField(R.string.entry_type, host?.uppercase())
				fields.addField(R.string.otp_account, account)
				fields.addField(R.string.otp_issuer, issuer)
				fields.addField(R.string.otp_algorithm, getQueryParameter("algorithm"))
				fields.addField(R.string.otp_digits, getQueryParameter("digits"))
				if (host == "totp") {
					fields.addField(R.string.otp_period, getQueryParameter("period"))
				} else {
					fields.addField(R.string.otp_counter, getQueryParameter("counter"))
				}
			}
			return ParsedData(ParsedContentType.OTP, fields)
		} catch (_: Exception) {
			// Ignore
		}

		is WifiAction -> WifiConnector.parseMap(text)?.let { wifiData ->
			fields.addField(R.string.wifi_ssid, wifiData["S"])
			fields.addField(R.string.wifi_password, wifiData["P"])
			fields.addField(R.string.wifi_type, wifiData["T"])
			fields.addField(R.string.wifi_hidden, wifiData["H"])
			fields.addField(R.string.wifi_eap, wifiData["E"])
			fields.addField(R.string.wifi_identity, wifiData["I"])
			fields.addField(
				R.string.wifi_anonymous_identity,
				WifiConnector.anonymousIdentity(wifiData)
			)
			fields.addField(R.string.wifi_phase2, wifiData["PH2"])
			return ParsedData(ParsedContentType.WIFI_NETWORK, fields)
		}
	}
	return ParsedData(ParsedContentType.UNKNOWN, emptyList())
}

private fun BigDecimal.withCurrency(currency: String = RECEIPT_CURRENCY) =
	"${toPlainString()} $currency"

// Rates that weren't used are zero.
private fun MutableList<ParsedField>.addTurnover(
	key: Int,
	amount: BigDecimal
) {
	if (amount.signum() != 0) {
		addField(key, amount.withCurrency())
	}
}

private fun ReceiptTime.format(): String = date?.let {
	mediumDateTimeFormat().format(it)
} ?: text

private fun mediumDateFormat() =
	DateFormat.getDateInstance(DateFormat.MEDIUM)

private fun mediumDateTimeFormat() = DateFormat.getDateTimeInstance(
	DateFormat.MEDIUM,
	DateFormat.MEDIUM
)

private fun MutableList<ParsedField>.addAccount(account: OtpAccount) {
	account.run {
		addField(
			R.string.otp_account,
			// The name often starts with the issuer already.
			if (issuer.isEmpty() || name.startsWith(issuer)) {
				name
			} else {
				"$issuer: $name"
			}
		)
		addField(R.string.otp_secret, secret, isSecret = true)
		// Only what differs from what authenticator apps assume.
		if (type != OtpAccount.TOTP) {
			addField(R.string.entry_type, type)
			addField(R.string.otp_counter, counter.toString())
		}
		if (algorithm != OtpAccount.DEFAULT_ALGORITHM) {
			addField(R.string.otp_algorithm, algorithm)
		}
		if (digits != OtpAccount.DEFAULT_DIGITS) {
			addField(R.string.otp_digits, digits.toString())
		}
	}
}

private fun Uri.gs1Elements(): List<Gs1Element>? = if (isHierarchical) {
	Gs1Parser.parseLink(
		pathSegments,
		queryParameterNames.map { it to getQueryParameter(it).orEmpty() }
	)
} else {
	null
}

fun parsedContentTypeFromName(
	name: String?
): ParsedContentType = try {
	ParsedContentType.valueOf(name ?: "")
} catch (_: IllegalArgumentException) {
	ParsedContentType.UNKNOWN
}

fun getContentPreview(
	context: Context,
	text: String,
	bytes: ByteArray,
	format: String,
	action: Action? = null
): CharSequence {
	val parsedData = parseData(context, text, bytes, format, action)
	return parsedData.getContentPreview(text, bytes)
}

internal fun ParsedData.getContentPreview(
	text: String,
	bytes: ByteArray
): CharSequence = when (type) {
	ParsedContentType.UNKNOWN -> text.ifEmpty {
		bytes.toHexString()
	}

	ParsedContentType.URL -> valueFor(R.string.host)
		?: text

	ParsedContentType.WIFI_NETWORK -> valueFor(R.string.wifi_ssid)
		?: firstValue()
		?: text

	ParsedContentType.EMAIL -> valueFor(R.string.email_to)
		?: valueFor(R.string.email_subject)
		?: firstValue()
		?: text

	ParsedContentType.OTP -> valueFor(R.string.otp_account)
		?: firstValue()
		?: text

	ParsedContentType.OTP_EXPORT -> fields
		.filter { it.key == R.string.otp_account }
		.joinToString(", ") { it.value.toString() }

	ParsedContentType.GS1_PRODUCT -> valueFor(R.string.gs1_gtin)
		?: firstValue()
		?: text

	ParsedContentType.PHARMACY_PRODUCT -> "$PZN ${valueFor(PZN)}"

	ParsedContentType.BOARDING_PASS -> listOfNotNull(
		valueFor(R.string.bcbp_flight),
		valueFor(R.string.bcbp_route)
	).joinToString(", ")

	ParsedContentType.CONTACT_CARD -> name()
		?: firstValue()
		?: text

	else -> firstValue() ?: text
}

internal fun ParsedData.valueFor(key: Any): CharSequence? =
	fields.firstValue { it.key == key }

private fun ParsedData.firstValue(): CharSequence? =
	fields.firstValue()

private fun List<ParsedField>.firstValue(
	predicate: (ParsedField) -> Boolean = { true }
): CharSequence? = firstOrNull {
	predicate(it) && !it.value.isNullOrBlank()
}?.value

internal fun MutableList<ParsedField>.addField(
	key: Any,
	value: CharSequence?,
	link: String? = null,
	isSecret: Boolean = false
) {
	add(ParsedField(key, value, link, isSecret))
}
