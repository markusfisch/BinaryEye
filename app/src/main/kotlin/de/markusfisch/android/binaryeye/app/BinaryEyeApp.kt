package de.markusfisch.android.binaryeye.app

import android.app.Application
import com.google.android.material.color.DynamicColors
import de.markusfisch.android.binaryeye.database.Database
import de.markusfisch.android.binaryeye.keys.MasterListSchedule
import de.markusfisch.android.binaryeye.preference.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

val db = Database()
val prefs = Preferences()

class BinaryEyeApp : Application() {
	override fun onCreate() {
		super.onCreate()
		prefs.init(this)
		DynamicColors.applyToActivitiesIfAvailable(
			this,
			DynamicColors.Precondition { _, _ -> prefs.dynamicColors }
		)
		db.open(this)
		updateMasterList()
	}

	private fun updateMasterList() {
		val schedule = MasterListSchedule(this)
		if (schedule.isDue()) {
			CoroutineScope(Dispatchers.IO).launch { schedule.updateIfDue() }
		}
	}
}
