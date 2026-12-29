package de.markusfisch.android.binaryeye.actions.search

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.hasAmbiguousPaymentQuery
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.search.search
import de.markusfisch.android.binaryeye.widget.toast

object OpenOrSearchAction : Action() {
	override val iconResId: Int = R.drawable.ic_action_search
	override val titleResId: Int = R.string.search_web

	override fun canExecuteOn(data: ByteArray): Boolean = false

	override suspend fun execute(context: Context, data: ByteArray) =
		execute(context, data, null)

	override suspend fun execute(
		context: Context,
		data: ByteArray,
		format: String?
	): Boolean {
		val content = String(data)
		// A rejected payment must not reach a wallet via the fallback.
		if (hasAmbiguousPaymentQuery(content)) {
			context.toast(R.string.ambiguous_payment)
			return false
		}
		return context.openUrl(content, silent = true) ||
				context.search(content, format, prefs.searchSettings.defaultId)
	}
}
