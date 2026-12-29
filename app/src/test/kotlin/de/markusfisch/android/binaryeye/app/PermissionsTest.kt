package de.markusfisch.android.binaryeye.app

import android.Manifest
import android.app.Activity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class PermissionsTest {
	@Test
	@Config(sdk = [23])
	fun acceptsLegacyBluetoothPermissionBeforeAndroid12() {
		Robolectric.buildActivity(Activity::class.java).setup().use {
			val activity = it.get()
			val app = shadowOf(activity.application)
			app.denyPermissions(Manifest.permission.BLUETOOTH)
			assertFalse(activity.hasBluetoothPermission())
			app.grantPermissions(Manifest.permission.BLUETOOTH)
			assertTrue(activity.hasBluetoothPermission())
		}
	}

	@Test
	@Config(sdk = [33])
	fun requiresConnectPermissionFromAndroid12() {
		Robolectric.buildActivity(Activity::class.java).setup().use {
			val activity = it.get()
			val app = shadowOf(activity.application)
			app.grantPermissions(Manifest.permission.BLUETOOTH)
			app.denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
			assertFalse(activity.hasBluetoothPermission())
			app.grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
			assertTrue(activity.hasBluetoothPermission())
		}
	}
}
