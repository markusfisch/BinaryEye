package de.markusfisch.android.binaryeye.content

import android.app.Activity
import android.content.Intent
import de.markusfisch.android.binaryeye.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareTest {
	@Test
	fun doesNotGrantAccessToScannedContentUri() {
		val uri = "content://${BuildConfig.APPLICATION_ID}.provider/external_files/Download/scans.db"
		Robolectric.buildActivity(Activity::class.java).setup().use {
			val activity = it.get()
			activity.openUrl(uri)
			val intent = shadowOf(activity).nextStartedActivity
			assertEquals(uri, intent.dataString)
			assertEquals(0, intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
		}
	}
}
