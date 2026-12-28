package de.markusfisch.android.binaryeye.actions.share

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.CzechPaymentParser
import de.markusfisch.android.binaryeye.content.EmvQrParser
import de.markusfisch.android.binaryeye.content.EpcQrParser
import de.markusfisch.android.binaryeye.content.MedicationPlanParser
import de.markusfisch.android.binaryeye.content.PharmacyProductParser
import de.markusfisch.android.binaryeye.content.SerbianPaymentParser
import de.markusfisch.android.binaryeye.content.SwissQrBillParser
import de.markusfisch.android.binaryeye.content.TwoDDocParser
import de.markusfisch.android.binaryeye.content.shareText

// Electronic prescriptions in Germany, on paper or in the app.
private val prescriptionRegex =
	"""^\s*\{\s*"urls"\s*:\s*\[\s*"Task/[^/"]+/\${'$'}accept\?ac=""".toRegex()

// Smart home devices, for Matter and HomeKit.
private val smartDeviceRegex =
	"^(MT:[0-9A-Z.*-]{19,}|X-HM://[0-9A-Z]{9,})\\s*$".toRegex()

/** Whoever knows it can redeem the prescription. */
fun isPrescription(text: String) = prescriptionRegex.containsMatchIn(text)

/** Whoever knows it can take over the device. */
fun isSmartDevice(text: String) = smartDeviceRegex.containsMatchIn(text)

/** For data that must not end up in a search engine, like what someone
 * takes, the account someone pays to, or a secret. */
object ShareAction : Action() {
	override val iconResId: Int = R.drawable.ic_action_share
	override val titleResId: Int = R.string.share

	private val parsers = listOf<(String) -> Any?>(
		MedicationPlanParser::parse,
		EpcQrParser::parse,
		SwissQrBillParser::parse,
		EmvQrParser::parse,
		CzechPaymentParser::parse,
		SerbianPaymentParser::parse,
		TwoDDocParser::parse,
		PharmacyProductParser::parse
	)

	override fun canExecuteOn(data: ByteArray): Boolean {
		val text = String(data)
		return parsers.any { it(text) != null } ||
				isPrescription(text) || isSmartDevice(text)
	}

	override suspend fun execute(context: Context, data: ByteArray) =
		context.shareText(String(data))
}
