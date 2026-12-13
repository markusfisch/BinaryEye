package de.markusfisch.android.binaryeye.activity

import android.content.Intent
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.text.TextUtils
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.graphics.FrameMetrics
import de.markusfisch.android.binaryeye.graphics.setFrameRoi
import de.markusfisch.android.binaryeye.graphics.mapViewYToFrame
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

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
		prefs.defaultPreferences.edit().putBoolean("welcome_shown", true).apply()
		val host = "a.long.subdomain.for.testing.example.com"
		val link = scanLink("https://$host/result?code={RESULT}")
		Robolectric.buildActivity(CameraActivity::class.java, link).setup().use {
			val activity = it.get()
			val toolbar = activity.findViewById<Toolbar>(R.id.toolbar)
			assertEquals(host, toolbar.subtitle)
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
		}
	}

	private fun scanLink(ret: String, parameters: String = "") = Intent(
		Intent.ACTION_VIEW,
		Uri.parse("binaryeye://scan?ret=${Uri.encode(ret)}$parameters")
	)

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
