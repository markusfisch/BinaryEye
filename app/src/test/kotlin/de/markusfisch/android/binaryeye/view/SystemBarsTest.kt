package de.markusfisch.android.binaryeye.view

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import com.google.android.material.color.MaterialColors
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.CameraActivity
import de.markusfisch.android.binaryeye.activity.HistoryActivity
import de.markusfisch.android.binaryeye.activity.PickActivity
import de.markusfisch.android.binaryeye.app.prefs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import com.google.android.material.R as MaterialR

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class SystemBarsTest {
	private var dynamicColors = false

	@Before
	fun useOwnColors() {
		dynamicColors = prefs.dynamicColors
		prefs.dynamicColors = false
	}

	@After
	fun reset() {
		prefs.dynamicColors = dynamicColors
	}

	@Test
	@Config(qualifiers = LIGHT)
	fun usesDarkIconsInLightMode() =
		assertBars(HistoryActivity::class.java, darkIcons = true)

	@Test
	@Config(qualifiers = DARK)
	fun usesLightIconsInDarkMode() =
		assertBars(HistoryActivity::class.java, darkIcons = false)

	@Test
	@Config(qualifiers = LIGHT)
	fun usesLightIconsOnPictures() {
		assertBars(CameraActivity::class.java, darkIcons = false)
		assertBars(PickActivity::class.java, darkIcons = false)
	}

	// Android 6 has dark icons for the status bar only.
	@Test
	@Config(sdk = [23], qualifiers = LIGHT)
	fun shadesBarsWithoutDarkIcons() {
		Robolectric.buildActivity(HistoryActivity::class.java).create().use {
			val window = it.get().window
			@Suppress("DEPRECATION")
			assertEquals(0, Color.alpha(window.statusBarColor))
			@Suppress("DEPRECATION")
			assertTrue(Color.alpha(window.navigationBarColor) > 0)
		}
	}

	@Test
	@Config(qualifiers = LIGHT)
	fun hasReadableColorsInLightMode() = assertReadableColors()

	@Test
	@Config(qualifiers = DARK)
	fun hasReadableColorsInDarkMode() = assertReadableColors()

	private fun <A : Activity> assertBars(cls: Class<A>, darkIcons: Boolean) {
		Robolectric.buildActivity(cls).create().use {
			val window = it.get().window
			WindowCompat.getInsetsController(window, window.decorView).apply {
				assertEquals(darkIcons, isAppearanceLightStatusBars)
				assertEquals(darkIcons, isAppearanceLightNavigationBars)
			}
			val toolbar = it.get().findViewById<Toolbar>(R.id.toolbar)
			val title = toolbar.textView(toolbar.title)!!.currentTextColor
			assertEquals(darkIcons, !MaterialColors.isColorLight(title))
		}
	}

	private fun assertReadableColors() {
		val context = ContextThemeWrapper(
			RuntimeEnvironment.getApplication(),
			R.style.AppTheme
		)
		val surfaces = listOf(
			MaterialR.attr.colorSurface,
			MaterialR.attr.colorSurfaceContainerHigh,
			MaterialR.attr.colorSurfaceContainerHighest,
			selectionColorAttr
		)
		val texts = listOf(
			MaterialR.attr.colorOnSurface,
			MaterialR.attr.colorOnSurfaceVariant,
			androidx.appcompat.R.attr.colorPrimary
		)
		for (surface in surfaces) {
			for (text in texts) {
				context.assertReadable(text, surface)
			}
		}
		context.assertReadable(
			MaterialR.attr.colorOnPrimary,
			androidx.appcompat.R.attr.colorPrimary
		)
		context.assertReadable(
			MaterialR.attr.colorOnPrimaryContainer,
			MaterialR.attr.colorPrimaryContainer
		)
		context.assertReadable(
			MaterialR.attr.colorOnSecondaryContainer,
			MaterialR.attr.colorSecondaryContainer
		)
	}

	private fun Context.assertReadable(
		@AttrRes text: Int,
		@AttrRes surface: Int
	) {
		val contrast = ColorUtils.calculateContrast(color(text), color(surface))
		assertTrue(
			"${resources.getResourceName(text)} on " +
					"${resources.getResourceName(surface)}: $contrast",
			contrast >= MIN_CONTRAST
		)
	}

	private fun Context.color(@AttrRes attr: Int) =
		MaterialColors.getColor(this, attr, Color.TRANSPARENT)

	private companion object {
		private const val LIGHT = "notnight"
		private const val DARK = "night"

		// Required by WCAG 2 for normal text.
		private const val MIN_CONTRAST = 4.5
	}
}
