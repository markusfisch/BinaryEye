package de.markusfisch.android.binaryeye.actions

import android.content.Context
import android.content.Intent
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.content.startIntentOrToast
import de.markusfisch.android.binaryeye.widget.toast

abstract class Action {
	abstract val iconResId: Int
	abstract val titleResId: Int

	abstract fun canExecuteOn(data: ByteArray): Boolean

	// Returns true if the action was executed. Actions are singletons,
	// so they must not keep any state of a particular execution.
	abstract suspend fun execute(context: Context, data: ByteArray): Boolean

	// For actions that depend on the barcode format, which isn't
	// always known.
	open fun canExecuteOn(data: ByteArray, format: String?): Boolean =
		canExecuteOn(data)

	open suspend fun execute(
		context: Context,
		data: ByteArray,
		format: String?
	): Boolean = execute(context, data)
}

abstract class IntentAction : Action() {
	abstract val errorMsg: Int

	final override suspend fun execute(context: Context, data: ByteArray): Boolean {
		val intent = createIntent(context, data)
		return if (intent == null) {
			context.toast(errorMsg)
			false
		} else {
			context.startIntentOrToast(intent)
		}
	}

	abstract suspend fun createIntent(
		context: Context,
		data: ByteArray
	): Intent?
}

abstract class SchemeAction : Action() {
	abstract val scheme: String
	open val buildRegex: Boolean = false

	final override fun canExecuteOn(data: ByteArray): Boolean {
		val content = String(data).trim()
		return if (buildRegex) {
			content.matches(
				"""^$scheme://[\w\W]+$""".toRegex(
					RegexOption.IGNORE_CASE
				)
			)
		} else {
			content.startsWith("$scheme://", ignoreCase = true)
		}
	}

	final override suspend fun execute(context: Context, data: ByteArray) =
		context.openUrl(String(data).trim())
}
