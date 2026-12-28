package de.markusfisch.android.binaryeye.actions.wifi

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.IntentAction
import de.markusfisch.android.binaryeye.content.EasyConnectParser

/** Adds another device to the Wi-Fi network this device is connected to. */
object EasyConnectAction : IntentAction() {
	override val iconResId: Int = R.drawable.ic_action_wifi
	override val titleResId: Int = R.string.connect_device
	override val errorMsg: Int = R.string.cannot_resolve_action

	override fun canExecuteOn(data: ByteArray): Boolean =
		EasyConnectParser.parse(String(data)) != null

	override suspend fun createIntent(
		context: Context,
		data: ByteArray
	): Intent? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
		null
	} else {
		// The scheme needs to stay in upper case.
		Intent(
			Settings.ACTION_PROCESS_WIFI_EASY_CONNECT_URI,
			String(data).trim().toUri()
		)
	}
}
