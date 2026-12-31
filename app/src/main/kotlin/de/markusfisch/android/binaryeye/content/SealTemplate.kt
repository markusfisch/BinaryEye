package de.markusfisch.android.binaryeye.content

import android.text.InputType
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.keys.EcKeyPair
import de.markusfisch.android.binaryeye.keys.country
import de.markusfisch.android.binaryeye.keys.idbReference
import de.markusfisch.android.binaryeye.keys.signerIdentifier
import de.tsenger.vdstools.EcdsaSigner
import de.tsenger.vdstools.idb.IdbSeal
import de.tsenger.vdstools.vds.VdsSeal
import kotlinx.datetime.LocalDate
import org.bouncycastle.cert.X509CertificateHolder
import java.util.IllformedLocaleException
import java.util.Locale
import java.util.MissingResourceException

private const val COUNTRY_CODE_SIZE = 3
private const val MAX_TEXT_BYTES = 90
private val sealCharacters = "[A-Z0-9 ]*".toRegex()

enum class SealInput(
	val labelResId: Int,
	// Restricted characters are packed in groups of three.
	val length: IntRange,
	val inputType: Int = InputType.TYPE_CLASS_TEXT or
			InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS,
	val isRequired: Boolean = true
) {
	DOCUMENT_NUMBER(R.string.seal_document_number, 7..9),
	DOCUMENT_REFERENCE(
		R.string.seal_document_reference,
		7..9,
		isRequired = false
	),
	EXPIRY_DATE(R.string.gs1_expiry, 0..0, isRequired = false),
	AGS(R.string.seal_ags, 8..8, InputType.TYPE_CLASS_NUMBER),
	ADDRESS(R.string.qr_bill_address, 7..27),
	POSTAL_CODE(
		R.string.contact_postal_code,
		5..5,
		InputType.TYPE_CLASS_NUMBER
	),
	SOCIAL_INSURANCE_NUMBER(R.string.seal_social_insurance_number, 12..12),
	SURNAME(R.string.contact_last_name, 1..MAX_TEXT_BYTES, NAME),
	FIRST_NAME(R.string.contact_first_name, 1..MAX_TEXT_BYTES, NAME),
	BIRTH_NAME(
		R.string.seal_birth_name,
		1..MAX_TEXT_BYTES,
		NAME,
		isRequired = false
	);

	val isDate: Boolean
		get() = this == EXPIRY_DATE

	fun normalize(value: String) = value.trim().let {
		if (inputType == NAME) it else it.uppercase(Locale.ROOT)
	}

	// Returns the message if there's something wrong. It may need the length.
	fun check(value: String): Int? = when {
		value.isEmpty() ->
			if (isRequired) R.string.error_required_field else null

		isDate -> null
		inputType == NAME -> if (value.toByteArray().size in length) {
			null
		} else {
			R.string.error_invalid_value
		}

		!value.matches(sealCharacters) -> R.string.seal_invalid_characters
		value.length !in length -> R.string.seal_invalid_length
		else -> null
	}
}

private const val NAME = InputType.TYPE_CLASS_TEXT or
		InputType.TYPE_TEXT_FLAG_CAP_WORDS

// Only seals without the machine readable zone of a passport.
enum class SealTemplate(
	val titleResId: Int,
	val inputs: List<SealInput>
) {
	IDB(
		R.string.seal_type_idb,
		listOf(
			SealInput.DOCUMENT_NUMBER,
			SealInput.DOCUMENT_REFERENCE,
			SealInput.EXPIRY_DATE
		)
	),
	ADDRESS_STICKER_ID(
		R.string.seal_type_address_sticker_id,
		listOf(SealInput.DOCUMENT_NUMBER, SealInput.AGS, SealInput.ADDRESS)
	),
	ADDRESS_STICKER_PASSPORT(
		R.string.seal_type_address_sticker_passport,
		listOf(
			SealInput.DOCUMENT_NUMBER,
			SealInput.AGS,
			SealInput.POSTAL_CODE
		)
	),
	SOCIAL_INSURANCE_CARD(
		R.string.seal_type_social_insurance_card,
		listOf(
			SealInput.SOCIAL_INSURANCE_NUMBER,
			SealInput.SURNAME,
			SealInput.FIRST_NAME,
			SealInput.BIRTH_NAME
		)
	);

	val canEmbedCertificate: Boolean
		get() = this == IDB

	// Returns a String or a ByteArray, whatever goes into the barcode.
	fun build(
		values: Map<SealInput, String>,
		keyPair: EcKeyPair,
		certificate: X509CertificateHolder,
		date: LocalDate,
		embedCertificate: Boolean = false
	): Any {
		val messages = inputs.mapNotNull { input ->
			values[input]?.takeIf { it.isNotEmpty() }?.let { input.name to it }
		}
		val signer = EcdsaSigner(
			keyPair.privateKey.encoded,
			keyPair.curveName
		)
		val country = certificate.country().toCountryCode()
		if (this == IDB) {
			return IdbSeal.Builder()
				.countryIdentifier(country)
				.certificateReference(
					certificate.idbReference().hexToByteArray()
				)
				.signingDate(date.toString())
				.apply {
					if (embedCertificate) {
						signerCertificate(certificate.encoded)
					}
					messages.forEach { (name, value) -> addMessage(name, value) }
				}
				.build(signer)
				.rawString
		}
		return VdsSeal.Builder(name)
			.issuingCountry(country)
			.signerIdentifier(certificate.signerIdentifier())
			.certificateReference(
				certificate.serialNumber.toString(16).uppercase()
			)
			.issuingDate(date)
			.sigDate(date)
			.apply {
				messages.forEach { (name, value) -> addMessage(name, value) }
			}
			.build(signer)
			.rawString
			.toByteArray(Charsets.ISO_8859_1)
	}
}

// Travel documents use codes with three letters, but not for Germany.
private fun String.toCountryCode() = if (this == "DE") {
	"D"
} else {
	try {
		Locale.Builder().setRegion(this).build().isO3Country.ifEmpty { this }
	} catch (_: IllformedLocaleException) {
		this
	} catch (_: MissingResourceException) {
		this
	}
}.padEnd(COUNTRY_CODE_SIZE, '<')
