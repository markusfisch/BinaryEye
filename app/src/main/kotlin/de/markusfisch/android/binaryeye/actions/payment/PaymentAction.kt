package de.markusfisch.android.binaryeye.actions.payment

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.BitcoinPaymentParser
import de.markusfisch.android.binaryeye.content.NanoPaymentParser
import de.markusfisch.android.binaryeye.content.UpiPaymentParser
import de.markusfisch.android.binaryeye.content.startIntentOrToast

/** Hands payment links to an app that asks for confirmation. */
object PaymentAction : Action() {
	override val iconResId: Int = R.drawable.ic_content_payment
	override val titleResId: Int = R.string.pay

	override fun canExecuteOn(data: ByteArray): Boolean {
		val text = String(data)
		return UpiPaymentParser.parse(text) != null ||
				BitcoinPaymentParser.parse(text) != null ||
				NanoPaymentParser.parse(text) != null
	}

	override suspend fun execute(context: Context, data: ByteArray): Boolean =
		canExecuteOn(data) && context.startIntentOrToast(
			Intent(
				Intent.ACTION_VIEW,
				String(data).trim().toUri().normalizeScheme()
			)
		)
}
