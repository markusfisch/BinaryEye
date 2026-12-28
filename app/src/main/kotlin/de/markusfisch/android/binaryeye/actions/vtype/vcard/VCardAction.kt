package de.markusfisch.android.binaryeye.actions.vtype.vcard

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.IntentAction
import de.markusfisch.android.binaryeye.actions.vtype.ADDRESS
import de.markusfisch.android.binaryeye.actions.vtype.FULL_NAME
import de.markusfisch.android.binaryeye.actions.vtype.ORGANIZATION
import de.markusfisch.android.binaryeye.actions.vtype.STRUCTURED_NAME
import de.markusfisch.android.binaryeye.actions.vtype.VTypeParser
import de.markusfisch.android.binaryeye.actions.vtype.VTypeProperty
import java.util.Locale

object VCardAction : IntentAction() {
	override val iconResId: Int
		get() = R.drawable.ic_action_vcard
	override val titleResId: Int
		get() = R.string.vcard_add
	override val errorMsg: Int
		get() = R.string.vcard_failed

	override fun canExecuteOn(data: ByteArray): Boolean {
		return VTypeParser.parseVType(String(data)) == "VCARD"
	}

	override suspend fun createIntent(context: Context, data: ByteArray): Intent {
		val info = VTypeParser.parseMap(String(data))
		fun firstNonBlank(key: String) = info[key]?.firstOrNull { property ->
			property.components.any { it.isNotBlank() }
		}

		return Intent(Intent.ACTION_INSERT_OR_EDIT).apply {
			type = ContactsContract.Contacts.CONTENT_ITEM_TYPE
			firstNonBlank(FULL_NAME)?.also { name ->
				putExtra(ContactsContract.Intents.Insert.NAME, name.value)
			} ?: firstNonBlank(STRUCTURED_NAME)?.also { name ->
				putExtra(ContactsContract.Intents.Insert.NAME, name.nameFormat)
			}
			info["TEL"]?.filter { it.value.isNotEmpty() }?.forEachIndexed { index, phoneProperty ->
				val (extraPhoneType, extraPhone) = when (index) {
					0 -> ContactsContract.Intents.Insert.PHONE_TYPE to
							ContactsContract.Intents.Insert.PHONE

					1 -> ContactsContract.Intents.Insert.SECONDARY_PHONE_TYPE to
							ContactsContract.Intents.Insert.SECONDARY_PHONE

					2 -> ContactsContract.Intents.Insert.TERTIARY_PHONE_TYPE to
							ContactsContract.Intents.Insert.TERTIARY_PHONE

					else -> return@forEachIndexed
				}
				phoneProperty.firstTypeOrFirstInfo?.also {
					it.phoneType?.also { phoneType ->
						putExtra(extraPhoneType, phoneType)
					} ?: putExtra(extraPhoneType, it)
				}
				putExtra(
					extraPhone,
					phoneProperty.value.lowercase(Locale.US).removePrefix("tel:")
				)
			}
			info["EMAIL"]?.forEachIndexed { index, mailProperty ->
				val (extraMailType, extraMail) = when (index) {
					0 -> ContactsContract.Intents.Insert.EMAIL_TYPE to
							ContactsContract.Intents.Insert.EMAIL

					1 -> ContactsContract.Intents.Insert.SECONDARY_EMAIL_TYPE to
							ContactsContract.Intents.Insert.SECONDARY_EMAIL

					2 -> ContactsContract.Intents.Insert.TERTIARY_EMAIL_TYPE to
							ContactsContract.Intents.Insert.TERTIARY_EMAIL

					else -> return@forEachIndexed
				}
				mailProperty.firstTypeOrFirstInfo?.also {
					it.mailType?.also { mailType ->
						putExtra(extraMailType, mailType)
					} ?: putExtra(extraMailType, it)
				}
				putExtra(extraMail, mailProperty.value)
			}
			firstNonBlank(ORGANIZATION)?.also { organization ->
				putExtra(
					ContactsContract.Intents.Insert.COMPANY,
					organization.organizationFormat
				)
			}
			firstNonBlank("TITLE")?.also { jobTitle ->
				putExtra(ContactsContract.Intents.Insert.JOB_TITLE, jobTitle.value)
			}
			info[ADDRESS]?.forEach { addr ->
				addr.firstTypeOrFirstInfo?.also {
					it.addressType?.also { addressType ->
						putExtra(ContactsContract.Intents.Insert.POSTAL_TYPE, addressType)
					} ?: putExtra(ContactsContract.Intents.Insert.POSTAL_TYPE, it)
				}
				putExtra(ContactsContract.Intents.Insert.POSTAL, addr.locationFormat)
			}
			val urls = info["URL"]?.mapNotNull {
				it.value.takeIf { url -> url.isNotBlank() }?.let { url ->
					ContentValues(2).apply {
						put(
							ContactsContract.Data.MIMETYPE,
							ContactsContract.CommonDataKinds.Website.CONTENT_ITEM_TYPE
						)
						put(ContactsContract.CommonDataKinds.Website.URL, url)
					}
				}
			}
			val bDays = info["BDAY"]?.mapNotNull {
				it.value.takeIf { day -> day.isNotBlank() }?.let { day ->
					ContentValues(3).apply {
						put(
							ContactsContract.Data.MIMETYPE,
							ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE
						)
						put(
							ContactsContract.CommonDataKinds.Event.TYPE,
							ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY
						)
						put(ContactsContract.CommonDataKinds.Event.START_DATE, day)
					}
				}
			}
			putParcelableArrayListExtra(
				ContactsContract.Intents.Insert.DATA,
				ArrayList(listOfNotNull(urls, bDays).flatten())
			)
		}
	}

	private val String.mailType: Int?
		get() = when (this.uppercase(Locale.US)) {
			"HOME" -> ContactsContract.CommonDataKinds.Email.TYPE_HOME
			"WORK" -> ContactsContract.CommonDataKinds.Email.TYPE_WORK
			"OTHER" -> ContactsContract.CommonDataKinds.Email.TYPE_OTHER
			"MOBILE" -> ContactsContract.CommonDataKinds.Email.TYPE_MOBILE
			else -> null
		}

	private val String.phoneType: Int?
		get() = when (this.uppercase(Locale.US)) {
			"HOME" -> ContactsContract.CommonDataKinds.Phone.TYPE_HOME
			"MOBILE", "CELL" -> ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
			"WORK" -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK
			"FAX_WORK" -> ContactsContract.CommonDataKinds.Phone.TYPE_FAX_WORK
			"FAX_HOME" -> ContactsContract.CommonDataKinds.Phone.TYPE_FAX_HOME
			"PAGER" -> ContactsContract.CommonDataKinds.Phone.TYPE_PAGER
			"OTHER" -> ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
			"CALLBACK" -> ContactsContract.CommonDataKinds.Phone.TYPE_CALLBACK
			"CAR" -> ContactsContract.CommonDataKinds.Phone.TYPE_CAR
			"COMPANY_MAIN" -> ContactsContract.CommonDataKinds.Phone.TYPE_COMPANY_MAIN
			"ISDN" -> ContactsContract.CommonDataKinds.Phone.TYPE_ISDN
			"MAIN" -> ContactsContract.CommonDataKinds.Phone.TYPE_MAIN
			"OTHER_FAX" -> ContactsContract.CommonDataKinds.Phone.TYPE_OTHER_FAX
			"RADIO" -> ContactsContract.CommonDataKinds.Phone.TYPE_RADIO
			"TELEX" -> ContactsContract.CommonDataKinds.Phone.TYPE_TELEX
			"TTY_TDD" -> ContactsContract.CommonDataKinds.Phone.TYPE_TTY_TDD
			"WORK_MOBILE" -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK_MOBILE
			"WORK_PAGER" -> ContactsContract.CommonDataKinds.Phone.TYPE_WORK_PAGER
			"ASSISTANT" -> ContactsContract.CommonDataKinds.Phone.TYPE_ASSISTANT
			"MMS" -> ContactsContract.CommonDataKinds.Phone.TYPE_MMS
			else -> null
		}

	private val String.addressType: Int?
		get() = when (this.uppercase()) {
			"HOME" -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_HOME
			"WORK" -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_WORK
			"OTHER" -> ContactsContract.CommonDataKinds.StructuredPostal.TYPE_OTHER
			else -> null
		}
}

// The value of a property for people, without the separators of its parts.
internal fun VTypeProperty.readableValue(name: String): String = when (name) {
	STRUCTURED_NAME -> nameFormat
	ORGANIZATION -> organizationFormat
	ADDRESS -> locationFormat
	else -> value
}

private val VTypeProperty.organizationFormat: String
	get() = components.filter { it.isNotBlank() }.joinToString(", ")

private val VTypeProperty.locationFormat: String
	get() = if (components.size > 7) {
		value
	} else {
		listOf(join(0), join(1), join(2), join(3, 5), join(4, 6))
			.filter { line -> line.isNotEmpty() }
			.joinToString("\n")
	}

// Prefix, first, additional and last name, suffix.
private val VTypeProperty.nameFormat: String
	get() = join(3, 1, 2, 0, 4)

// Joins the given parts of a structured value without the empty ones.
private fun VTypeProperty.join(vararg parts: Int) = parts
	.map { components.getOrElse(it) { "" } }
	.filter { it.isNotBlank() }
	.joinToString(" ")
