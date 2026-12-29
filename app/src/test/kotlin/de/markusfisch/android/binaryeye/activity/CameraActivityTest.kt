package de.markusfisch.android.binaryeye.activity

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Looper
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.graphics.FrameMetrics
import de.markusfisch.android.binaryeye.graphics.mapViewYToFrame
import de.markusfisch.android.binaryeye.graphics.setFrameRoi
import de.markusfisch.android.binaryeye.preference.Preferences
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val PROFILE_NAME = "work"
private const val PROFILE_CODE =
	"""{"type":"${Preferences.PROFILE_EXPORT_TYPE}","name":"$PROFILE_NAME"}"""

@RunWith(RobolectricTestRunner::class)
class CameraActivityTest {
	@Test
	@Config(qualifiers = "w320dp-h480dp-port")
	fun showsReturnTargetOnSmallScreens() = checkReturnTarget()

	@Test
	@Config(qualifiers = "w568dp-h320dp-land")
	fun showsReturnTargetInLandscape() = checkReturnTarget()

	private fun checkReturnTarget() {
		RuntimeEnvironment.getApplication()
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		val host = "a.long.subdomain.for.testing.example.com"
		val link = scanLink("https://$host/result?code={RESULT}")
		Robolectric.buildActivity(CameraActivity::class.java, link).setup().use {
			val activity = it.get()
			val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
			fun assertTitle(titleResId: Int) = assertEquals(
				activity.getString(titleResId),
				toolbar.title
			)
			assertEquals(host, toolbar.subtitle)
			assertTitle(R.string.scan_code)
			val view = toolbar.children.filterIsInstance<TextView>()
				.single { child -> child.text.toString() == host }
			assertEquals(TextUtils.TruncateAt.START, view.ellipsize)
			assertTrue(view.compoundDrawablesRelative[0] != null)
			assertTrue(view.width > view.compoundPaddingLeft)
			assertTrue(view.bottom <= toolbar.height)

			it.pause().newIntent(scanLink("myapp:scan?code={CODE}")).resume()
			assertEquals("myapp", toolbar.subtitle)
			assertEquals(false, activity.isFinishing)

			it.pause().newIntent(
				scanLink("https://$host/", "&continuous=true")
			).resume()
			assertEquals(null, toolbar.subtitle)

			it.pause().newIntent(Intent(Intent.ACTION_MAIN)).resume()
			assertEquals(null, toolbar.subtitle)
			assertTitle(R.string.scan_code)
			assertEquals(
				2,
				toolbar.children.filterIsInstance<TextView>()
					.single { child -> child.text == toolbar.title }
					.maxLines
			)
		}
	}

	private fun scanLink(ret: String, parameters: String = "") = Intent(
		Intent.ACTION_VIEW,
		Uri.parse("binaryeye://scan?ret=${Uri.encode(ret)}$parameters")
	)

	@Test
	fun offersEveryActionInSheet() {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			val activity = it.get()
			assertEquals(
				listOf(
					R.string.switch_camera,
					R.string.bulk_mode,
					R.string.restrict_format,
					R.string.find_code,
					R.string.profile,
					R.string.preferences,
					R.string.info
				).map(activity::getString),
				activity.openActionSheet().titles()
			)
		}
	}

	@Test
	fun lockingWhilePickingAProfilePreventsSwitching() {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			val activity = it.get()
			assertTrue(prefs.addProfile(activity, PROFILE_NAME))
			activity.openActionSheet().rows().first { row ->
				row.title() == activity.getString(R.string.profile)
			}.performClick()
			val dialog = ShadowDialog.getLatestDialog() as AlertDialog
			activity.lockDevice()
			dialog.listView.performItemClick(null, 1, 1)
			assertEquals(null, prefs.profile)
		}
	}

	@Test
	fun lockedCameraConsumesProfileCodesWithoutImportingThem() {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			val activity = it.get()
			activity.lockDevice()
			assertFalse(activity.importProfile("ordinary scan"))
			assertTrue(activity.importProfile(PROFILE_CODE))
			val dialog = ShadowDialog.getLatestDialog() as AlertDialog
			dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertFalse(PROFILE_NAME in prefs.profiles)
		}
	}

	@Test
	fun lockingDuringImportPreventsSavingTheProfile() {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			val activity = it.get()
			assertTrue(activity.importProfile(PROFILE_CODE))
			val dialog = ShadowDialog.getLatestDialog() as AlertDialog
			activity.lockDevice()
			dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertFalse(PROFILE_NAME in prefs.profiles)
			assertEquals(null, prefs.profile)
		}
	}

	private fun CameraActivity.lockDevice() {
		val keyguard = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
		shadowOf(keyguard).setKeyguardLocked(true)
		shadowOf(keyguard).setIsDeviceLocked(true)
	}

	@Test
	fun togglesBulkModeInSheet() {
		prefs.defaultPreferences.edit().putBoolean(WELCOME_SHOWN, true).apply()
		Robolectric.buildActivity(CameraActivity::class.java).setup().use {
			val activity = it.get()
			fun bulkRow() = activity.openActionSheet().rows().first { row ->
				row.title() == activity.getString(R.string.bulk_mode)
			}

			fun View.isOn() = findViewById<MaterialSwitch>(R.id.checked).isChecked
			val row = bulkRow()
			assertEquals(false, row.isOn())
			row.performClick()
			assertEquals(true, bulkRow().isOn())
		}
	}

	@Test
	fun convertsZoomOfZoomBar() {
		val preferences = prefs.preferences
		preferences.edit().putInt(ZOOM_PERCENT, 50).remove(ZOOM_RATIO).commit()
		assertTrue(preferences.convertZoom(9f))
		assertEquals(5f, preferences.getFloat(ZOOM_RATIO, 0f))
		assertFalse(preferences.convertZoom(9f))
		preferences.edit().remove(ZOOM_RATIO).commit()
	}

	private fun CameraActivity.openActionSheet(): ViewGroup {
		findViewById<View>(R.id.action_more).performClick()
		shadowOf(Looper.getMainLooper()).idle()
		return ShadowDialog.getLatestDialog().findViewById(R.id.actions)
	}

	private fun ViewGroup.rows() = children.filter { it is ViewGroup }

	private fun ViewGroup.titles() = rows().map { it.title() }.toList()

	private fun View.title() = findViewById<TextView>(R.id.title).text.toString()

	@Test
	fun mapViewYToFrameInvertsScaleAndTranslate() {
		val m = Matrix()
		m.setScale(2f, 3f)
		m.postTranslate(0f, 100f)
		assertEquals(50f, m.mapViewYToFrame(250f))
	}

	@Test
	fun setFrameRoiClampsPartiallyVisibleRoiToFrameBounds() {
		val roi = Rect()
		roi.setFrameRoi(
			FrameMetrics(10, 12),
			Rect(0, 0, 10, 12),
			Rect(-3, 4, 20, 15)
		)
		assertEquals(Rect(0, 4, 10, 12), roi)
	}

	@Test
	fun setFrameRoiClearsFullyOutOfBoundsRoi() {
		val roi = Rect()
		roi.setFrameRoi(
			FrameMetrics(10, 12),
			Rect(0, 0, 10, 12),
			Rect(11, 4, 20, 15)
		)
		assertTrue(roi.isEmpty)
	}
}
