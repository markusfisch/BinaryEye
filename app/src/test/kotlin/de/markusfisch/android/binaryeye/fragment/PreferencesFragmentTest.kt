package de.markusfisch.android.binaryeye.fragment

import android.os.Looper
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceScreen
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.PreferencesActivity
import de.markusfisch.android.binaryeye.app.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PreferencesFragmentTest {
	@After
	fun reset() {
		prefs.openImmediately = false
	}

	private fun launch(block: (PreferencesActivity) -> Unit) {
		Robolectric.buildActivity(PreferencesActivity::class.java).setup().use {
			shadowOf(Looper.getMainLooper()).idle()
			block(it.get())
		}
	}

	private fun PreferencesActivity.fragment() = supportFragmentManager
		.findFragmentById(R.id.content_frame) as PreferencesFragment

	private fun PreferenceGroup.keys(): List<String> = (0 until preferenceCount)
		.map { getPreference(it) }
		.flatMap { p ->
			listOfNotNull(p.key) + if (p is PreferenceGroup) p.keys() else emptyList()
		}

	@Test
	fun keepsEverySettingOnce() {
		launch { activity ->
			val keys = activity.fragment().preferenceScreen.keys()
				.filterNot { it.startsWith("screen_") }
			assertEquals(keys.size, keys.toSet().size)
			assertEquals(
				setOf(
					"profile", "formats", "show_crop_handle", "show_crosshairs",
					"zoom_by_swiping", "auto_rotate", "try_harder", "bulk_mode",
					"camera_intent", "default_camera", "bulk_mode_delay",
					"show_toast_in_bulk_mode", "vibrate", "beep", "beep_tone_name",
					"beep_stream_name", "use_history", "ignore_duplicates_name",
					"ignore_codes", "copy_immediately", "send_scan_active",
					"send_scan_url", "send_scan_type", "send_scan_device_id",
					"send_scan_bluetooth", "send_scan_bluetooth_host",
					"send_scan_kde_connect", "open_immediately",
					"strip_tracking_params", "show_result_sheet", "show_meta_data", "show_hex_dump",
					"show_checksum", "show_recreation", "close_automatically",
					"search_targets",
					"automated_actions", "clear_network_suggestions",
					"brighten_screen", "custom_locale", "dynamic_colors",
					"keys", "open_source_licenses"
				),
				keys.toSet()
			)
		}
	}

	@Test
	fun listsProfileTopicsKeysAndLicensesOnMainScreen() {
		launch { activity ->
			val screen = activity.fragment().preferenceScreen
			assertEquals("profile", screen.getPreference(0).key)
			val last = screen.preferenceCount - 1
			assertEquals("open_source_licenses", screen.getPreference(last).key)
			val keys = last - 1
			assertEquals("keys", screen.getPreference(keys).key)
			val topics = (1 until keys).map { screen.getPreference(it) }
			assertEquals(8, topics.size)
			assertTrue(topics.all { it is PreferenceScreen && !it.summary.isNullOrEmpty() })
		}
	}

	@Test
	fun opensTopicOnOwnScreen() {
		val cameraKey = "screen_camera"
		launch { activity ->
			val root = activity.fragment()
			val camera = root.findPreference<PreferenceScreen>(cameraKey)!!
			activity.onPreferenceStartScreen(root, camera)
			shadowOf(Looper.getMainLooper()).idle()

			val sub = activity.fragment()
			assertEquals(cameraKey, sub.preferenceScreen.key)
			assertEquals(activity.getString(R.string.settings_camera), activity.title)
			assertEquals("formats", sub.preferenceScreen.getPreference(0).key)

			activity.onSupportNavigateUp()
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals("preferences", activity.fragment().preferenceScreen.key)
		}
	}

	@Test
	fun startsGroupsWithExistingSettings() {
		launch { activity ->
			val screen = activity.fragment().preferenceScreen
			for (key in PreferencesFragment.firstOfGroup) {
				assertNotNull(key, screen.findPreference<Preference>(key))
			}
		}
	}

	@Test
	fun warnsAboutOpeningImmediately() {
		prefs.openImmediately = true
		launch { activity ->
			val summary = activity.fragment()
				.findPreference<PreferenceScreen>("screen_open")!!.summary.toString()
			assertTrue(summary, summary.startsWith("⚠ "))
		}
	}
}
