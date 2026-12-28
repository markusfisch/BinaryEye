package de.markusfisch.android.binaryeye.activity

import android.view.View
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WelcomeActivityTest {
	@Test
	fun loadsSimpleProfileByDefault() {
		val simple = profileAfter { prefs.loadSimpleProfile(it) }
		profileAfter { prefs.loadExpertProfile(it) }
		assertEquals(simple, profileAfter { it.click(R.id.action_continue) })
	}

	@Test
	fun loadsSelectedProfileAfterRecreation() {
		val expert = profileAfter { prefs.loadExpertProfile(it) }
		profileAfter { prefs.loadSimpleProfile(it) }
		Robolectric.buildActivity(WelcomeActivity::class.java).setup().use {
			it.get().click(R.id.expert)
			assertFalse(it.get().isFinishing)
			it.recreate()
			it.get().click(R.id.action_continue)
			assertTrue(it.get().isFinishing)
			assertEquals(expert, prefs.profile)
		}
	}

	private fun profileAfter(block: (WelcomeActivity) -> Unit): String? {
		Robolectric.buildActivity(WelcomeActivity::class.java).setup().use {
			block(it.get())
		}
		return prefs.profile
	}

	private fun WelcomeActivity.click(id: Int) {
		findViewById<View>(id).performClick()
	}
}
