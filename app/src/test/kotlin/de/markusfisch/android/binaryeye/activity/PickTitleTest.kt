package de.markusfisch.android.binaryeye.activity

import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.textView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PickTitleTest {
	@Test
	fun showsTitleInToolbar() {
		// Without an image, the activity finishes, but not before
		// it's created.
		Robolectric.buildActivity(PickActivity::class.java).create().use {
			val activity = it.get()
			val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
			val title = toolbar.textView(activity.getString(R.string.pick_code_to_scan))!!
			assertTrue(title.isVisible)
			assertEquals(2, title.maxLines)
		}
	}
}
