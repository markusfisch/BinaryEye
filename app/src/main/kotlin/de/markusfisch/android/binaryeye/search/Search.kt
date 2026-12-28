package de.markusfisch.android.binaryeye.search

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.product.gtinOf
import de.markusfisch.android.binaryeye.app.alertDialog
import de.markusfisch.android.binaryeye.app.pickSearchTarget
import de.markusfisch.android.binaryeye.content.openUrl

/** Looks up the content with the given target, or asks for one. Returns
 * true if something was opened. */
suspend fun Context.search(
	content: String,
	format: String?,
	targetId: String = "",
	confirm: suspend (SearchTarget) -> Boolean = { true }
): Boolean {
	val gtin = gtinOf(content, format)
	val isProduct = gtin != null
	val targets = searchTargets()
	val target = targets.findDefault(targetId, isProduct)
		?: pickSearchTarget(
			content,
			targets.filter { it.enabled && (isProduct || !it.productsOnly) }
		)
		?: return false
	if (!confirm(target)) {
		return false
	}
	return openUrl(
		target.urlFor(
			// Databases need the expanded code.
			gtin?.takeIf { target.productsOnly } ?: content
		)
	)
}

/** Asks before secret content is passed on. */
suspend fun Context.confirmSecret(
	content: String,
	target: SearchTarget
): Boolean {
	val reason = secretReasonOf(content) ?: return true
	return alertDialog(this) { resume ->
		setTitle(R.string.secret_title)
		setMessage(
			listOf(
				getString(reason),
				getString(R.string.secret_receiver, target.name)
			).joinToString(" ")
		)
		setNegativeButton(android.R.string.cancel) { _, _ -> resume(false) }
		setPositiveButton(R.string.secret_continue) { _, _ -> resume(true) }
	} ?: false
}
