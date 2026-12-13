package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.os.Looper
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import de.markusfisch.android.binaryeye.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class LicensesActivityTest {
	@Test
	fun showsLicenseAndLinkOfEveryLibrary() {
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
				val dialog = ShadowDialog.getLatestDialog() as AlertDialog
				val text = dialog.findViewById<TextView>(android.R.id.message)!!
					.text.toString()
				assertTrue(library.name, text.length > 1000)
				library.notice?.let { notice ->
					assertTrue(library.name, text.startsWith(notice))
				}

				dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
				shadowOf(Looper.getMainLooper()).idle()
				val intent = shadowOf(activity).nextStartedActivity
				assertEquals(Intent.ACTION_VIEW, intent.action)
				assertEquals(library.url, intent.dataString)
			}
		}
	}
}
