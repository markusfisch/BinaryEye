package de.markusfisch.android.binaryeye.keys

import android.content.Context
import android.net.wifi.SupplicantState
import android.net.wifi.WifiManager
import androidx.core.content.edit
import java.util.concurrent.TimeUnit

private val interval = TimeUnit.DAYS.toMillis(30)

// Not part of the profiles, because there's only one list for all of them.
class MasterListSchedule(private val context: Context) {
	private val preferences = context.getSharedPreferences(
		"master_list",
		Context.MODE_PRIVATE
	)

	// Nobody expects this app to go online by itself, so it's off.
	var enabled: Boolean
		get() = preferences.getBoolean(ENABLED, false)
		set(value) = preferences.edit { putBoolean(ENABLED, value) }

	fun isDue(now: Long = System.currentTimeMillis()) =
		// Also if the clock was wrong the last time.
		enabled && now - preferences.getLong(LAST_UPDATE, 0) !in 0 until interval

	fun updateIfDue(now: Long = System.currentTimeMillis()) {
		if (isDue(now) && context.isConnectedToWifi()) {
			update(now)
		}
	}

	fun update(
		now: Long = System.currentTimeMillis(),
		update: () -> MasterListUpdate = MasterLists(context)::update
	): MasterListUpdate = update().also {
		if (it != MasterListUpdate.FAILED) {
			preferences.edit { putLong(LAST_UPDATE, now) }
		}
	}

	private companion object {
		const val ENABLED = "enabled"
		const val LAST_UPDATE = "last_update"
	}
}

// ConnectivityManager would require another permission.
@Suppress("DEPRECATION")
private fun Context.isConnectedToWifi() = (
		applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
		).connectionInfo?.supplicantState == SupplicantState.COMPLETED
