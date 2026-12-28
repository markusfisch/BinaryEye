package de.markusfisch.android.binaryeye.activity

import android.os.Looper
import android.view.View
import android.widget.ListView
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.automation.AutomatedAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
class ListActivitiesTest {
	@Test
	fun switchesActionsOffInList() {
		val actions = listOf("a", "b").map {
			AutomatedAction(
				it,
				AutomatedAction.Type.Intent,
				urlTemplate = "https://example.com/$it"
			)
		}
		val original = prefs.automatedActions.toList()
		prefs.setAutomatedActions(actions)
		try {
			Robolectric.buildActivity(AutomatedActionsActivity::class.java).setup().use {
				val list = it.get().findViewById<ListView>(R.id.list)
				fun switchAt(position: Int) = list.adapter.getView(position, null, list)
					.findViewById<MaterialSwitch>(R.id.enabled)
				assertTrue(switchAt(1).isChecked)
				switchAt(1).performClick()
				assertEquals(
					listOf(actions[0], actions[1].copy(enabled = false)),
					prefs.automatedActions.toList()
				)
				assertEquals(false, switchAt(1).isChecked)
				// Once more, for the action that replaced the first one.
				switchAt(1).performClick()
				assertEquals(actions, prefs.automatedActions.toList())
			}
		} finally {
			prefs.setAutomatedActions(original)
		}
	}

	@Test
	fun addsActionInSheet() {
		val pattern = "^x"
		val url = "https://example.com/"
		val original = prefs.automatedActions.toList()
		prefs.setAutomatedActions(emptyList())
		try {
			Robolectric.buildActivity(AutomatedActionsActivity::class.java).setup().use {
				it.get().findViewById<View>(R.id.list_action).performClick()
				val dialog = ShadowDialog.getLatestDialog()
				val submit = dialog.findViewById<View>(R.id.submit)
				val urlView = dialog.findViewById<TextView>(R.id.url_template)
				dialog.findViewById<TextView>(R.id.regex).text = pattern
				submit.performClick()
				// Incomplete forms stay open.
				assertNotNull(urlView.error)
				assertTrue(dialog.isShowing)
				urlView.text = url
				submit.performClick()
				shadowOf(Looper.getMainLooper()).idle()
				assertFalse(dialog.isShowing)
				assertEquals(
					listOf(
						AutomatedAction(
							pattern,
							AutomatedAction.Type.Intent,
							urlTemplate = url
						)
					),
					prefs.automatedActions.toList()
				)
			}
		} finally {
			prefs.setAutomatedActions(original)
		}
	}

	@Test
	fun tellsIfThereAreNoActions() {
		Robolectric.buildActivity(AutomatedActionsActivity::class.java).setup().use {
			val activity = it.get()
			val empty = activity.findViewById<TextView>(R.id.empty)
			assertTrue(empty.isVisible)
			assertEquals(
				activity.getString(R.string.automated_actions_empty),
				empty.text
			)
			assertTrue(activity.findViewById<View>(R.id.list_action).isVisible)
		}
	}

	@Test
	fun marksCurrentProfile() {
		Robolectric.buildActivity(ProfilesActivity::class.java).setup().use {
			val activity = it.get()
			val list = activity.findViewById<ListView>(R.id.list)
			val subtitle = list.adapter.getView(0, null, list)
				.findViewById<TextView>(R.id.subtitle)
			assertEquals(activity.getString(R.string.profile_current), subtitle.text)
		}
	}
}
