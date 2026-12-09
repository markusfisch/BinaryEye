package de.markusfisch.android.binaryeye.app

import android.content.ComponentName
import android.content.Intent
import de.markusfisch.android.binaryeye.activity.CameraActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ProfileShortcutsTest {
	private val context = RuntimeEnvironment.getApplication()

	@Test
	fun profileAliasIsNotExported() {
		val info = context.packageManager.getActivityInfo(
			ComponentName(context, PROFILE_SCAN_ACTIVITY),
			0
		)
		assertFalse(info.exported)
		assertEquals(CameraActivity::class.java.name, info.targetActivity)
	}

	@Test
	fun onlyAcceptsProfileFromAlias() {
		val shortcut = Intent()
			.setComponent(ComponentName(context, PROFILE_SCAN_ACTIVITY))
			.putExtra(EXTRA_PROFILE, "work")
		assertEquals("work", shortcut.shortcutProfile())

		val direct = Intent(context, CameraActivity::class.java)
			.putExtra(EXTRA_PROFILE, "work")
		assertNull(direct.shortcutProfile())
	}
}
