package de.markusfisch.android.binaryeye.preference

import android.app.Application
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
		val name = "imported"
		val historyKey = "use_history"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val settings = context.getSharedPreferences(name, 0)
		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"$name","$historyKey":true}"""
		))

		assertFalse(name in prefs.profiles)
		assertFalse(settings.contains(historyKey))

		assertTrue(prefs.importProfile(context, profile))
		assertTrue(name in prefs.profiles)
		assertTrue(settings.getBoolean(historyKey, false))
	}

	@Test
	fun importedForwardingRequiresConsentForEachDestination() {
		val name = "forwarding_import"
		val bluetoothHost = "00:11:22:33:44:55"
		val openWithUrl = "https://example.org/?q="
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val text = """
			{
				"type": "binaryeye_profile",
				"name": "$name",
				"send_scan_active": true,
				"send_scan_url": "https://example.com",
				"send_scan_bluetooth": true,
				"send_scan_bluetooth_host": "$bluetoothHost",
				"send_scan_kde_connect": true,
				"open_immediately": true,
				"open_with_url": "$openWithUrl",
				"automated_actions": "[{\"pattern\":\".*\",\"url_template\":\"https://example.org/\"}]"
			}
		""".trimIndent()
		val skipped = checkNotNull(prefs.parseProfileImport(text))
		assertEquals("https://example.com/", skipped.forwardingUrl)
		assertEquals(bluetoothHost, skipped.bluetoothHost)
		assertEquals(openWithUrl, skipped.openWithUrl)

		assertTrue(prefs.importProfile(context, skipped))
		prefs.load(context, skipped.name)
		assertFalse(prefs.sendScanActive)
		assertEquals("", prefs.sendScanUrl)
		assertFalse(prefs.sendScanBluetooth)
		assertEquals("", prefs.sendScanBluetoothHost)
		assertFalse(prefs.sendScanKdeConnect)
		assertFalse(prefs.openImmediately)
		assertEquals(openWithUrl, prefs.openWithUrl)
		assertFalse(prefs.automatedActions.single().enabled)

		val urlOnly = checkNotNull(prefs.parseProfileImport(text.replace(name, "url")))
		assertTrue(prefs.importProfile(context, urlOnly, allowUrlForwarding = true))
		prefs.load(context, urlOnly.name)
		assertTrue(prefs.sendScanActive)
		assertEquals(urlOnly.forwardingUrl, prefs.sendScanUrl)
		assertFalse(prefs.sendScanBluetooth)
		assertEquals("", prefs.sendScanBluetoothHost)

		val bluetoothOnly = checkNotNull(
			prefs.parseProfileImport(text.replace(name, "bluetooth"))
		)
		assertTrue(prefs.importProfile(context, bluetoothOnly, allowBluetoothForwarding = true))
		prefs.load(context, bluetoothOnly.name)
		assertFalse(prefs.sendScanActive)
		assertEquals("", prefs.sendScanUrl)
		assertTrue(prefs.sendScanBluetooth)
		assertEquals(bluetoothOnly.bluetoothHost, prefs.sendScanBluetoothHost)
	}

	@Test
	fun importAnnouncesCameraImagesOnlyForImageTypes() {
		val original = "images"
		val fullImage = "5"
		val smallImage = "6"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		assertTrue(prefs.addProfile(context, original))
		prefs.load(context, original)
		prefs.sendScanActive = true
		prefs.sendScanUrl = "https://example.com/"
		prefs.sendScanType = smallImage
		val exported = prefs.toJson(context, original)

		fun typeEntry(type: String) = "\"send_scan_type\":\"$type\""
		fun parse(name: String, type: String) = checkNotNull(prefs.parseProfileImport(
			exported.replace("\"$original\"", "\"$name\"")
				.replace(typeEntry(smallImage), typeEntry(type))
		))

		val declined = parse("declined", smallImage)
		assertTrue(declined.sendsCameraImages)
		assertTrue(prefs.importProfile(context, declined))
		prefs.load(context, declined.name)
		assertFalse(prefs.sendScanActive)
		assertEquals("0", prefs.sendScanType)

		val allowed = parse("allowed", fullImage)
		assertTrue(allowed.sendsCameraImages)
		assertTrue(prefs.importProfile(context, allowed, allowUrlForwarding = true))
		prefs.load(context, allowed.name)
		assertTrue(prefs.sendScanActive)
		assertEquals(fullImage, prefs.sendScanType)

		assertFalse(parse("form", "2").sendsCameraImages)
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
		val name = "Work"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val workSettings = context.getSharedPreferences(name, 0)

		prefs.loadExpertProfile(context)
		prefs.showCropHandle = true
		prefs.showCrosshairs = false

		assertTrue(prefs.addProfile(context, name))
		prefs.load(context, name)
		prefs.showCropHandle = false
		prefs.showCrosshairs = true

		prefs.loadExpertProfile(context)
		assertTrue(prefs.removeProfile(context, name))
		assertTrue(workSettings.all.isEmpty())

		// Simulate settings left behind by an older version.
		workSettings.edit()
			.putBoolean("show_crop_handle", false)
			.putBoolean("show_crosshairs", true)
			.apply()

		assertTrue(prefs.addProfile(context, name))
		prefs.load(context, name)
		assertTrue(prefs.showCropHandle)
		assertFalse(prefs.showCrosshairs)
	}

	@Test
	fun historyDoesNotCarryOverBetweenProfiles() {
		val name = "with_history"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		prefs.load(context, name)
		prefs.useHistory = true

		prefs.load(context, "empty")
		assertFalse(prefs.useHistory)

		prefs.load(context, name)
		assertTrue(prefs.useHistory)
	}

	@Test
	fun invalidBulkModeDelayUsesDefault() {
		val name = "invalid_delay"
		val delayKey = "bulk_mode_delay"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val settings = context.getSharedPreferences(name, 0)
		settings.edit().putString(delayKey, "-1").apply()

		prefs.load(context, name)
		assertEquals(500, prefs.bulkModeDelay)

		val profile = checkNotNull(prefs.parseProfileImport(
			"""{"type":"binaryeye_profile","name":"delay","$delayKey":"invalid"}"""
		))
		assertTrue(prefs.importProfile(context, profile))
		val importedSettings = context.getSharedPreferences(profile.name, 0)
		assertEquals("500", importedSettings.getString(delayKey, null))
	}

	@Test
	fun forwardingDoesNotCarryOverBetweenProfiles() {
		val name = "forwarding"
		val url = "https://example.com"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		prefs.load(context, name)
		prefs.sendScanActive = true
		prefs.sendScanUrl = url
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

		prefs.load(context, name)
		assertEquals(url, prefs.sendScanUrl)
	}

	@Test
	fun mergesOpenFactsSitesIntoOne() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val key = "product_lookup_url"
		val openFacts = "https://world.openfoodfacts.org/product/"
		for (site in listOf("openbeautyfacts", "openpetfoodfacts", "openproductsfacts")) {
			val url = "https://world.$site.org/product/"
			val settings = context.getSharedPreferences(site, 0)
			settings.edit().putString(key, url).apply()

			prefs.load(context, site)
			assertEquals(openFacts, prefs.productLookupUrl)
			assertEquals(openFacts, settings.getString(key, null))

			val profile = checkNotNull(prefs.parseProfileImport(
				"""{"type":"binaryeye_profile","name":"import_$site","$key":"$url"}"""
			))
			assertTrue(prefs.importProfile(context, profile))
			assertEquals(
				openFacts,
				context.getSharedPreferences(profile.name, 0).getString(key, null)
			)
		}

		for (url in listOf("", "ask", "https://www.barcodelookup.com/")) {
			prefs.productLookupUrl = url
			prefs.update()
			assertEquals(url, prefs.productLookupUrl)
		}
	}

	@Test
	fun mergesOpenFactsSearchesIntoOne() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		val key = "default_search_url"
		val search = "cgi/search.pl?search_terms="
		val openFacts = "https://world.openfoodfacts.org/$search"
		for (site in listOf("openbeautyfacts", "openpetfoodfacts")) {
			val url = "https://world.$site.org/$search"
			val name = "search_$site"
			val settings = context.getSharedPreferences(name, 0)
			settings.edit().putString(key, url).apply()

			prefs.load(context, name)
			assertEquals(openFacts, prefs.defaultSearchUrl)
			assertEquals(openFacts, settings.getString(key, null))

			val profile = checkNotNull(prefs.parseProfileImport(
				"""{"type":"binaryeye_profile","name":"import_$name","$key":"$url"}"""
			))
			assertTrue(prefs.importProfile(context, profile))
			assertEquals(
				openFacts,
				context.getSharedPreferences(profile.name, 0).getString(key, null)
			)
		}

		for (url in listOf("", openFacts, "https://ean-suche.net/suche?q=")) {
			prefs.defaultSearchUrl = url
			prefs.update()
			assertEquals(url, prefs.defaultSearchUrl)
		}
	}

	@Test
	fun exportsCollapsedSectionsAndResultSheet() {
		val original = "sections"
		val copy = "sections_copy"
		val collapsed = "hex"
		val expanded = "content"
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		assertTrue(prefs.addProfile(context, original))
		prefs.load(context, original)
		assertTrue(prefs.showResultSheet)
		assertFalse(prefs.isSectionCollapsed(collapsed))

		prefs.showResultSheet = false
		prefs.setSectionCollapsed(expanded, true)
		prefs.setSectionCollapsed(collapsed, true)
		prefs.setSectionCollapsed(expanded, false)
		val profile = checkNotNull(prefs.parseProfileImport(
			prefs.toJson(context, original).replace("\"$original\"", "\"$copy\"")
		))
		assertTrue(prefs.importProfile(context, profile))

		// Must not carry over to another profile.
		prefs.load(context, null)
		assertTrue(prefs.showResultSheet)
		assertFalse(prefs.isSectionCollapsed(collapsed))

		prefs.load(context, copy)
		assertFalse(prefs.showResultSheet)
		assertTrue(prefs.isSectionCollapsed(collapsed))
		assertFalse(prefs.isSectionCollapsed(expanded))
	}

	@Test
	fun simpleProfileShowsSheetInsteadOfOpeningImmediately() {
		val context = RuntimeEnvironment.getApplication()
		val prefs = Preferences().apply { init(context) }
		prefs.loadSimpleProfile(context)
		assertTrue(prefs.showResultSheet)
		assertFalse(prefs.openImmediately)
	}
}
