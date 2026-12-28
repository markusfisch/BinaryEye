package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.actions.geo.GeoAction
import de.markusfisch.android.binaryeye.actions.mail.MailAction
import de.markusfisch.android.binaryeye.actions.product.ProductAction
import de.markusfisch.android.binaryeye.actions.product.gtinOf
import de.markusfisch.android.binaryeye.actions.sms.SmsAction
import de.markusfisch.android.binaryeye.actions.tel.TelAction
import de.markusfisch.android.binaryeye.actions.vtype.FULL_NAME
import de.markusfisch.android.binaryeye.actions.vtype.STRUCTURED_NAME
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat

private val productFormats = setOf(
	BarcodeFormat.EAN8,
	BarcodeFormat.EAN13,
	BarcodeFormat.UPCA,
	BarcodeFormat.UPCE
).map { it.name }

// What the content is for people. Not every kind has parsed fields, so
// there are more kinds than there are types of parsed content.
enum class ContentKind(val titleResId: Int, val iconResId: Int) {
	TEXT(R.string.template_text, R.drawable.ic_content_text),
	BINARY(R.string.binary_data, R.drawable.ic_action_pick_file),
	WEBSITE(R.string.parsed_type_url, R.drawable.ic_content_website),
	WIFI(R.string.parsed_type_wifi_network, R.drawable.ic_action_wifi),
	CONTACT(R.string.parsed_type_contact_card, R.drawable.ic_action_vcard),
	EVENT(R.string.parsed_type_calendar_event, R.drawable.ic_action_vevent),
	EMAIL(R.string.parsed_type_email, R.drawable.ic_action_mail),
	PHONE(R.string.template_phone, R.drawable.ic_action_tel),
	SMS(R.string.template_sms, R.drawable.ic_action_sms),
	LOCATION(R.string.template_location, R.drawable.ic_action_location),
	PRODUCT(R.string.content_kind_product, R.drawable.ic_action_product),
	PAYMENT(R.string.parsed_type_sepa_epc_qr, R.drawable.ic_content_payment),
	SWISS_QR_BILL(
		R.string.parsed_type_swiss_qr_bill,
		R.drawable.ic_content_payment
	),
	MERCHANT_PAYMENT(
		R.string.parsed_type_emv_payment,
		R.drawable.ic_content_payment
	),
	BITCOIN_PAYMENT(
		R.string.parsed_type_bitcoin_payment,
		R.drawable.ic_content_payment
	),
	OTP(R.string.parsed_type_otp, R.drawable.ic_action_otpauth),
	OTP_EXPORT(
		R.string.parsed_type_otp_export,
		R.drawable.ic_action_otpauth
	),
	MEDICATION(R.string.parsed_type_gs1_data, R.drawable.ic_action_product),
	GS1_PRODUCT(
		R.string.parsed_type_gs1_product,
		R.drawable.ic_action_product
	),
	PHARMACY_PRODUCT(
		R.string.parsed_type_pharmacy_product,
		R.drawable.ic_action_product
	),
	BOARDING_PASS(
		R.string.parsed_type_boarding_pass,
		R.drawable.ic_content_flight
	),
	GERMAN_RECEIPT(
		R.string.parsed_type_german_receipt,
		R.drawable.ic_content_receipt
	),
	AUSTRIAN_RECEIPT(
		R.string.parsed_type_austrian_receipt,
		R.drawable.ic_content_receipt
	),
	PORTUGUESE_INVOICE(
		R.string.parsed_type_portuguese_invoice,
		R.drawable.ic_content_receipt
	),
	MEDICATION_PLAN(
		R.string.parsed_type_medication_plan,
		R.drawable.ic_content_medication
	),
	EASY_CONNECT(
		R.string.parsed_type_easy_connect,
		R.drawable.ic_action_wifi
	),
	ESIM(R.string.parsed_type_esim, R.drawable.ic_content_sim),
	POSTAGE(R.string.parsed_type_deutsche_post, R.drawable.ic_action_mail),
	JSON(R.string.parsed_type_json, R.drawable.ic_content_text),
	DRIVER_LICENSE(
		R.string.parsed_type_international_driver_license,
		R.drawable.ic_action_vcard
	),
	SEAL(R.string.parsed_type_digital_seal, R.drawable.ic_action_info),
	TWO_D_DOC(R.string.parsed_type_2d_doc, R.drawable.ic_action_info)
}

fun contentKind(
	type: ParsedContentType,
	action: Action,
	text: String,
	format: String
): ContentKind = when (type) {
	ParsedContentType.UNKNOWN -> when {
		text.isEmpty() -> ContentKind.BINARY
		// There's only an action for products if a database is set.
		format in productFormats && gtinOf(text, format) != null ->
			ContentKind.PRODUCT

		else -> when (action) {
			is GeoAction -> ContentKind.LOCATION
			is MailAction -> ContentKind.EMAIL
			is ProductAction -> ContentKind.PRODUCT
			is SmsAction -> ContentKind.SMS
			is TelAction -> ContentKind.PHONE
			else -> ContentKind.TEXT
		}
	}

	ParsedContentType.DEUTSCHE_POST -> ContentKind.POSTAGE
	ParsedContentType.JSON -> ContentKind.JSON
	ParsedContentType.INTERNATIONAL_DRIVER_LICENSE -> ContentKind.DRIVER_LICENSE
	ParsedContentType.DIGITAL_SEAL -> ContentKind.SEAL
	ParsedContentType.SEPA_EPC_QR -> ContentKind.PAYMENT
	ParsedContentType.EMV_PAYMENT -> ContentKind.MERCHANT_PAYMENT
	ParsedContentType.SWISS_QR_BILL -> ContentKind.SWISS_QR_BILL
	ParsedContentType.EMAIL -> ContentKind.EMAIL
	ParsedContentType.URL -> ContentKind.WEBSITE
	ParsedContentType.OTP -> ContentKind.OTP
	ParsedContentType.CONTACT_CARD -> ContentKind.CONTACT
	ParsedContentType.CALENDAR_EVENT -> ContentKind.EVENT
	ParsedContentType.WIFI_NETWORK -> ContentKind.WIFI
	ParsedContentType.GS1_DATA -> ContentKind.MEDICATION
	ParsedContentType.GS1_PRODUCT -> ContentKind.GS1_PRODUCT
	ParsedContentType.BOARDING_PASS -> ContentKind.BOARDING_PASS
	ParsedContentType.GERMAN_RECEIPT -> ContentKind.GERMAN_RECEIPT
	ParsedContentType.MEDICATION_PLAN -> ContentKind.MEDICATION_PLAN
	ParsedContentType.ESIM -> ContentKind.ESIM
	ParsedContentType.EASY_CONNECT -> ContentKind.EASY_CONNECT
	ParsedContentType.OTP_EXPORT -> ContentKind.OTP_EXPORT
	ParsedContentType.AUSTRIAN_RECEIPT -> ContentKind.AUSTRIAN_RECEIPT
	ParsedContentType.PORTUGUESE_INVOICE -> ContentKind.PORTUGUESE_INVOICE
	ParsedContentType.CZECH_PAYMENT -> ContentKind.MERCHANT_PAYMENT
	ParsedContentType.SERBIAN_PAYMENT -> ContentKind.MERCHANT_PAYMENT
	ParsedContentType.UPI_PAYMENT -> ContentKind.MERCHANT_PAYMENT
	ParsedContentType.BITCOIN_PAYMENT -> ContentKind.BITCOIN_PAYMENT
	ParsedContentType.TWO_D_DOC -> ContentKind.TWO_D_DOC
	ParsedContentType.PHARMACY_PRODUCT -> ContentKind.PHARMACY_PRODUCT
}

// What identifies the content best, if there's something better than its
// kind. The other parsed fields are listed below anyway.
fun ParsedData.name(): CharSequence? = when (type) {
	ParsedContentType.URL -> valueFor(R.string.host)
	ParsedContentType.WIFI_NETWORK -> valueFor(R.string.wifi_ssid)
	ParsedContentType.OTP -> valueFor(R.string.otp_issuer)
		?: valueFor(R.string.otp_account)

	// There may be more than one name.
	ParsedContentType.CONTACT_CARD -> (
			valueFor(FULL_NAME) ?: valueFor(STRUCTURED_NAME)
			)?.lines()?.first { it.isNotBlank() }

	else -> null
}
