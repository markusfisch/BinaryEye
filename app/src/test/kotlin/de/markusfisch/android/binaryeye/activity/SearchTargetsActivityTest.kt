package de.markusfisch.android.binaryeye.activity

import android.os.Looper
import android.view.View
import android.widget.CompoundButton
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.search.SearchTarget
import de.markusfisch.android.binaryeye.search.saveSearchTargets
import de.markusfisch.android.binaryeye.search.searchTargets
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
// High enough to show all rows.
@Config(qualifiers = "w400dp-h3000dp")
class SearchTargetsActivityTest {
	private val context = RuntimeEnvironment.getApplication()
	private val original = prefs.searchSettings
	private val url = "https://example.com/"

	@After
	fun restoreSettings() {
		prefs.searchSettings = original
	}

	private fun launchList(block: (RecyclerView) -> Unit) {
		Robolectric.buildActivity(SearchTargetsActivity::class.java).setup().use {
			shadowOf(Looper.getMainLooper()).idle()
			block(it.get().findViewById(R.id.list))
		}
	}

	private fun launchLink(
		id: String? = null,
		block: (SearchLinkActivity) -> Unit
	) {
		val controller: ActivityController<SearchLinkActivity> =
			Robolectric.buildActivity(
				SearchLinkActivity::class.java,
				SearchLinkActivity.newIntent(context, id)
			)
		controller.setup().use { block(it.get()) }
	}

	private fun RecyclerView.row(title: String): View =
		(0 until childCount).map { getChildAt(it) }.first {
			it.findViewById<TextView>(R.id.title)?.text == title
		}

	@Test
	fun switchesTargetOff() {
		val target = context.searchTargets().first()
		prefs.searchSettings = original.copy(productDefaultId = target.id)
		launchList { list ->
			val products = context.getString(R.string.search_default_products)
			fun default() = list.row(products)
				.findViewById<TextView>(R.id.subtitle).text
			// Only the others have a switch.
			assertFalse(
				list.row(products).findViewById<View>(R.id.enabled).isVisible
			)
			assertEquals(target.name, default())
			list.row(target.name)
				.findViewById<CompoundButton>(R.id.enabled).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				target.copy(enabled = false),
				context.searchTargets().first()
			)
			assertEquals(context.getString(R.string.always_ask), default())
		}
	}

	@Test
	fun picksDefault() {
		launchList { list ->
			list.row(context.getString(R.string.search_default_others))
				.performClick()
			val dialog = ShadowDialog.getLatestDialog() as AlertDialog
			// The first one is to ask.
			dialog.listView.performItemClick(null, 1, 1)
			shadowOf(Looper.getMainLooper()).idle()
			assertEquals(
				context.searchTargets().first { !it.productsOnly }.id,
				prefs.searchSettings.defaultId
			)
		}
	}

	@Test
	fun addsLink() {
		val name = "Wiki"
		launchLink { activity ->
			assertFalse(activity.findViewById<View>(R.id.remove_link).isVisible)
			val save = activity.findViewById<View>(R.id.save_link)
			val urlView = activity.findViewById<TextView>(R.id.url)
			save.performClick()
			assertNotNull(urlView.error)
			assertFalse(activity.isFinishing)
			activity.findViewById<TextView>(R.id.name).text = name
			urlView.text = url.substringAfter("//")
			val example = activity.findViewById<TextView>(R.id.example)
			assertTrue(example.text.startsWith(url))
			save.performClick()
			assertTrue(activity.isFinishing)
		}
		val link = context.searchTargets().first()
		assertEquals(name, link.name)
		assertEquals(url, link.url)
	}

	@Test
	fun editsAndRemovesLink() {
		val link = SearchTarget.link("Wiki", url).copy(enabled = false)
		saveSearchTargets(context.searchTargets() + link)
		launchLink(link.id) { activity ->
			activity.findViewById<CompoundButton>(R.id.products_only).performClick()
			activity.findViewById<View>(R.id.save_link).performClick()
		}
		assertEquals(link.copy(productsOnly = true), context.searchTargets().last())
		launchLink(link.id) { activity ->
			activity.findViewById<View>(R.id.remove_link).performClick()
			(ShadowDialog.getLatestDialog() as AlertDialog)
				.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
			shadowOf(Looper.getMainLooper()).idle()
			assertTrue(activity.isFinishing)
		}
		assertTrue(context.searchTargets().none { it.id == link.id })
	}
}
