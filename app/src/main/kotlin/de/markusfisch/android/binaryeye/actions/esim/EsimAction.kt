package de.markusfisch.android.binaryeye.actions.esim

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.EsimParser
import de.markusfisch.android.binaryeye.content.startIntent
import de.markusfisch.android.binaryeye.content.startIntentOrToast

object EsimAction : Action() {
	private const val SETUP_PACKAGE = "com.google.android.gms"
	private const val SETUP_URL =
		"https://esimsetup.android.com/esim_qrcode_provisioning?carddata="

	override val iconResId: Int = R.drawable.ic_content_sim
	override val titleResId: Int = R.string.install_esim

	override fun canExecuteOn(data: ByteArray): Boolean =
		EsimParser.parse(String(data)) != null

	override suspend fun execute(context: Context, data: ByteArray): Boolean {
		val code = String(data).trim()
		// There may be an app that manages eSIMs.
		return context.startIntent(
			Intent(Intent.ACTION_VIEW, code.toUri().normalizeScheme())
		) || context.startIntentOrToast(
			// Must not open in a browser because the code is a secret.
			Intent(
				Intent.ACTION_VIEW,
				"$SETUP_URL${Uri.encode(code, ":$")}".toUri()
			).setPackage(SETUP_PACKAGE)
		)
	}
}
