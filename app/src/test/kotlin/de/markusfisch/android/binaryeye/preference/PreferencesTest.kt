package de.markusfisch.android.binaryeye.preference

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class PreferencesTest {
	@Test
	fun profilePreviewDoesNotSaveSettings() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val settings = context.getSharedPreferences("imported", 0)
		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"imported","use_history":true}"""
		))

		assertFalse("imported" in prefs.profiles)
		assertFalse(settings.contains("use_history"))

		assertTrue(prefs.importProfile(context, profile))
		assertTrue("imported" in prefs.profiles)
		assertTrue(settings.getBoolean("use_history", false))
	}

	@Test
	fun importedForwardingRequiresConsentForEachDestination() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val text = """
			{
				"type": "binaryeye_profile",
				"name": "forwarding_import",
				"send_scan_active": true,
				"send_scan_url": "https://example.com",
				"send_scan_bluetooth": true,
				"send_scan_bluetooth_host": "00:11:22:33:44:55",
				"send_scan_kde_connect": true,
				"open_immediately": true,
				"open_with_url": "https://example.org/?q=",
				"automated_actions": "[{\"pattern\":\".*\",\"url_template\":\"https://example.org/\"}]"
			}
		""".trimIndent()
		val skipped = checkNotNull(prefs.parseProfileImport(text))
		assertEquals("https://example.com/", skipped.forwardingUrl)
		assertEquals("00:11:22:33:44:55", skipped.bluetoothHost)
		assertEquals("https://example.org/?q=", skipped.openWithUrl)

		assertTrue(prefs.importProfile(context, skipped))
		prefs.load(context, skipped.name)
		assertFalse(prefs.sendScanActive)
		assertEquals("", prefs.sendScanUrl)
		assertFalse(prefs.sendScanBluetooth)
		assertEquals("", prefs.sendScanBluetoothHost)
		assertFalse(prefs.sendScanKdeConnect)
		assertFalse(prefs.openImmediately)
		assertEquals("https://example.org/?q=", prefs.openWithUrl)
		assertFalse(prefs.automatedActions.single().enabled)

		val urlOnly = checkNotNull(prefs.parseProfileImport(text.replace("forwarding_import", "url")))
		assertTrue(prefs.importProfile(context, urlOnly, allowUrlForwarding = true))
		prefs.load(context, urlOnly.name)
		assertTrue(prefs.sendScanActive)
		assertEquals(urlOnly.forwardingUrl, prefs.sendScanUrl)
		assertFalse(prefs.sendScanBluetooth)
		assertEquals("", prefs.sendScanBluetoothHost)

		val bluetoothOnly = checkNotNull(
			prefs.parseProfileImport(text.replace("forwarding_import", "bluetooth"))
		)
		assertTrue(prefs.importProfile(context, bluetoothOnly, allowBluetoothForwarding = true))
		prefs.load(context, bluetoothOnly.name)
		assertFalse(prefs.sendScanActive)
		assertEquals("", prefs.sendScanUrl)
		assertTrue(prefs.sendScanBluetooth)
		assertEquals(bluetoothOnly.bluetoothHost, prefs.sendScanBluetoothHost)
	}

	@Test
	fun profilePreviewRejectsInvalidForwardingTargets() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val profile = checkNotNull(prefs.parseProfileImport(
			"""
				{
					"type": "binaryeye_profile",
					"send_scan_active": true,
					"send_scan_url": "file:///example",
					"send_scan_bluetooth": true,
					"send_scan_bluetooth_host": "unknown"
				}
			""".trimIndent()
		))
		assertNull(profile.forwardingUrl)
		assertNull(profile.bluetoothHost)
	}

	@Test
	fun recreatedProfileUsesTheSameSettingsAsANewProfile() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val workSettings = context.getSharedPreferences("Work", 0)

		prefs.loadExpertProfile(context)
		prefs.showCropHandle = true
		prefs.showCrosshairs = false

		assertTrue(prefs.addProfile(context, "Work"))
		prefs.load(context, "Work")
		prefs.showCropHandle = false
		prefs.showCrosshairs = true

		prefs.loadExpertProfile(context)
		assertTrue(prefs.removeProfile(context, "Work"))
		assertTrue(workSettings.all.isEmpty())

		// Simulate settings left behind by an older version.
		workSettings.edit()
			.putBoolean("show_crop_handle", false)
			.putBoolean("show_crosshairs", true)
			.apply()

		assertTrue(prefs.addProfile(context, "Work"))
		prefs.load(context, "Work")
		assertTrue(prefs.showCropHandle)
		assertFalse(prefs.showCrosshairs)
	}

	@Test
	fun historyDoesNotCarryOverBetweenProfiles() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		prefs.load(context, "with_history")
		prefs.useHistory = true

		prefs.load(context, "empty")
		assertFalse(prefs.useHistory)

		prefs.load(context, "with_history")
		assertTrue(prefs.useHistory)
	}

	@Test
	fun invalidBulkModeDelayUsesDefault() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val settings = context.getSharedPreferences("invalid_delay", 0)
		settings.edit().putString("bulk_mode_delay", "-1").apply()

		prefs.load(context, "invalid_delay")
		assertEquals(500, prefs.bulkModeDelay)

		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"delay","bulk_mode_delay":"invalid"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		val importedSettings = context.getSharedPreferences(profile.name, 0)
		assertEquals("500", importedSettings.getString("bulk_mode_delay", null))
	}

	@Test
	fun forwardingDoesNotCarryOverBetweenProfiles() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		prefs.load(context, "forwarding")
		prefs.sendScanActive = true
		prefs.sendScanUrl = "https://example.com"
		prefs.sendScanType = "3"
		prefs.sendScanDeviceId = "office"
		prefs.sendScanBluetooth = true
		prefs.sendScanBluetoothHost = "receiver"
		prefs.sendScanKdeConnect = true

		prefs.load(context, "empty")

		assertFalse(prefs.sendScanActive)
		assertEquals("", prefs.sendScanUrl)
		assertEquals("0", prefs.sendScanType)
		assertEquals("", prefs.sendScanDeviceId)
		assertFalse(prefs.sendScanBluetooth)
		assertEquals("", prefs.sendScanBluetoothHost)
		assertFalse(prefs.sendScanKdeConnect)

		prefs.load(context, "forwarding")
		assertEquals("https://example.com", prefs.sendScanUrl)
	}

	@Test
	fun galleryScanResolutionIsProfileSpecificAndExported() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"gallery","gallery_scan_resolution":"12"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		prefs.load(context, profile.name)
		assertEquals(GalleryScanResolution.MP_12, prefs.galleryScanResolution)
		assertEquals("12", JSONObject(prefs.toJson(context, profile.name))
			.getString(Preferences.GALLERY_SCAN_RESOLUTION))

		prefs.load(context, "empty")
		assertEquals(GalleryScanResolution.DEFAULT, prefs.galleryScanResolution)
		prefs.load(context, profile.name)
		assertEquals(GalleryScanResolution.MP_12, prefs.galleryScanResolution)
	}

	@Test
	fun invalidGalleryScanResolutionUsesDefault() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		context.getSharedPreferences("bad_gallery", 0).edit()
			.putString(Preferences.GALLERY_SCAN_RESOLUTION, "-1").apply()
		prefs.load(context, "bad_gallery")
		assertEquals(GalleryScanResolution.DEFAULT, prefs.galleryScanResolution)

		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"invalid_gallery","gallery_scan_resolution":"unknown"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		prefs.load(context, profile.name)
		assertEquals(GalleryScanResolution.DEFAULT, prefs.galleryScanResolution)
	}

	@Test
	fun galleryScanStrategyIsProfileSpecificAndExported() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"gallery_strategy","gallery_scan_strategy":"maximum_quality"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		prefs.load(context, profile.name)
		assertEquals(GalleryScanStrategy.MAXIMUM_QUALITY, prefs.galleryScanStrategy)
		assertEquals("maximum_quality", JSONObject(prefs.toJson(context, profile.name))
			.getString(Preferences.GALLERY_SCAN_STRATEGY))

		prefs.load(context, "empty")
		assertEquals(GalleryScanStrategy.AUTOMATIC, prefs.galleryScanStrategy)
		prefs.load(context, profile.name)
		assertEquals(GalleryScanStrategy.MAXIMUM_QUALITY, prefs.galleryScanStrategy)
	}

	@Test
	fun invalidGalleryScanStrategyUsesDefault() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		context.getSharedPreferences("bad_gallery_strategy", 0).edit()
			.putString(Preferences.GALLERY_SCAN_STRATEGY, "unknown").apply()
		prefs.load(context, "bad_gallery_strategy")
		assertEquals(GalleryScanStrategy.AUTOMATIC, prefs.galleryScanStrategy)

		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"invalid_gallery_strategy","gallery_scan_strategy":"unknown"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		prefs.load(context, profile.name)
		assertEquals(GalleryScanStrategy.AUTOMATIC, prefs.galleryScanStrategy)
	}
}
