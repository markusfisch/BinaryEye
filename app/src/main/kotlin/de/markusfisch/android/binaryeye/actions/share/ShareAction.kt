package de.markusfisch.android.binaryeye.actions.share

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.MedicationPlanParser
import de.markusfisch.android.binaryeye.content.shareText

/** For personal data that must not end up in a search engine. */
object ShareAction : Action() {
	override val iconResId: Int = R.drawable.ic_action_share
	override val titleResId: Int = R.string.share

	override fun canExecuteOn(data: ByteArray): Boolean =
		MedicationPlanParser.parse(String(data)) != null

	override suspend fun execute(context: Context, data: ByteArray) =
		context.shareText(String(data))
}
