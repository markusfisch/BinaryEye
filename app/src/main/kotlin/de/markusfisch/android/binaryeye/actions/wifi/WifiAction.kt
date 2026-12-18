package de.markusfisch.android.binaryeye.actions.wifi

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object WifiAction : Action() {
	override val iconResId = R.drawable.ic_action_wifi
	override val titleResId = R.string.connect_to_wifi

	override fun canExecuteOn(data: ByteArray): Boolean {
		// Just check if the data can be parsed as the app should also
		// show invalid configurations so users can still access them.
		val inputMap = WifiConnector.parseMap(String(data)) ?: return false
		return !inputMap["S"].isNullOrEmpty()
	}

	fun getPassword(content: String): String? =
		WifiConnector.parseMap(content)?.get("P")

	override suspend fun execute(context: Context, data: ByteArray) =
		withContext(Dispatchers.IO) {
			val config = WifiConnector.parse(String(data))
			val result = if (config == null) false else WifiConnector.addNetwork(context, config)
			if (result == null) {
				return@withContext false
			}
			withContext(Dispatchers.Main) {
				context.toast(
					if (result) {
						R.string.wifi_added
					} else {
						R.string.wifi_config_failed
					}
				)
			}
			result
		}
}
