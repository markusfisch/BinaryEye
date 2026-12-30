package de.markusfisch.android.binaryeye.widget

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.descendants
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.EncodeActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
// Text is only measured for real from API level 26 on.
@Config(sdk = [33])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ContentPickerTest {
	@Test
	@Config(qualifiers = "de-w360dp-h640dp")
	fun usesRowsIfWordsAreTooWideForTiles() {
		val (columns, titles) = pickerWith(fontScale = 1f)
		assertEquals(2, columns)
		assertEquals(1 to titles, pickerWith(fontScale = 2f))
	}

	@Test
	@Config(qualifiers = "de-w640dp-h360dp")
	fun usesFewerTilesPerLineOnWideScreens() {
		assertEquals(4, pickerWith(fontScale = 1f).first)
		assertEquals(2, pickerWith(fontScale = 1.5f).first)
	}

	// Returns the number of items beside each other and all titles.
	private fun pickerWith(fontScale: Float): Pair<Int, List<String>> {
		RuntimeEnvironment.setFontScale(fontScale)
		Robolectric.buildActivity(EncodeActivity::class.java).setup().use {
			val titles = it.get().findViewById<ViewGroup>(R.id.picker)
				.descendants.filter { view -> view.id == R.id.title }.toList()
			val first = titles.first().parentItem()
			// Rows are as wide as the card, tiles share a line.
			val columns = if (
				first.layoutParams.width == ViewGroup.LayoutParams.MATCH_PARENT
			) {
				1
			} else {
				(first.parent as ViewGroup).childCount
			}
			return columns to titles.map { view ->
				(view as TextView).text.toString()
			}
		}
	}

	private fun View.parentItem(): View {
		var view = this
		while (!view.hasOnClickListeners()) {
			view = view.parent as View
		}
		return view
	}
}
