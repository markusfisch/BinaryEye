package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.os.Looper
import android.widget.ListView
import android.widget.TextView
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LicensesActivityTest {
	@Test
	fun opensSourceOfEveryLibrary() {
		Robolectric.buildActivity(LicensesActivity::class.java).setup().use {
			val activity = it.get()
			val listView = activity.findViewById<ListView>(R.id.libraries)
			assertEquals(libraries.size, listView.adapter.count)
			libraries.forEachIndexed { i, library ->
				val row = listView.adapter.getView(i, null, listView)
				assertEquals(
					library.name,
					row.findViewById<TextView>(R.id.name).text
				)

				listView.performItemClick(row, i, i.toLong())
				shadowOf(Looper.getMainLooper()).idle()
				val intent = shadowOf(activity).nextStartedActivity
				assertEquals(Intent.ACTION_VIEW, intent.action)
				assertEquals(library.url, intent.dataString)
			}
		}
	}
}
