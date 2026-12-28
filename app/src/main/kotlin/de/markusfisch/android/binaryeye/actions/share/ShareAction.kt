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

	// Whoever knows these can redeem a prescription or take over a device.
	private val secrets = listOf(
		// Electronic prescriptions in Germany, on paper or in the app.
		"""^\s*\{\s*"urls"\s*:\s*\[\s*"Task/[^/"]+/\${'$'}accept\?ac=""",
		// Smart home devices, for Matter and HomeKit.
		"^MT:[0-9A-Z.*-]{19,}\\s*$",
		"^X-HM://[0-9A-Z]{9,}\\s*$"
	).map { it.toRegex() }

	override fun canExecuteOn(data: ByteArray): Boolean {
		val text = String(data)
		return parsers.any { it(text) != null } ||
				secrets.any { it.containsMatchIn(text) }
	}

	override suspend fun execute(context: Context, data: ByteArray) =
		context.shareText(String(data))
}
