package de.markusfisch.android.binaryeye.actions.share

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.CzechPaymentParser
import de.markusfisch.android.binaryeye.content.EmvQrParser
import de.markusfisch.android.binaryeye.content.EpcQrParser
import de.markusfisch.android.binaryeye.content.MedicationPlanParser
import de.markusfisch.android.binaryeye.content.SerbianPaymentParser
import de.markusfisch.android.binaryeye.content.SwissQrBillParser
import de.markusfisch.android.binaryeye.content.TwoDDocParser
import de.markusfisch.android.binaryeye.content.shareText

/** For data that must not end up in a search engine, like what someone
 * takes or the account someone pays to. */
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
		TwoDDocParser::parse
	)

	override fun canExecuteOn(data: ByteArray): Boolean {
		val text = String(data)
		return parsers.any { it(text) != null }
	}

	override suspend fun execute(context: Context, data: ByteArray) =
		context.shareText(String(data))
}
