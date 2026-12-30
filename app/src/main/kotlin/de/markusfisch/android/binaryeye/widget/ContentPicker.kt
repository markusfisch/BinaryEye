package de.markusfisch.android.binaryeye.widget

import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.LayoutRes
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setGroupBackground
import java.text.BreakIterator

class ContentPickerItem(
	val iconResId: Int,
	val title: String,
	val summary: String? = null,
	val onClick: () -> Unit
)

// Adds tiles for what most people want, and a card with rows below for
// everything else. If the text is too large for tiles, everything goes into
// the card, because rows are as wide as the screen.
fun LinearLayout.addContentPicker(
	tiles: List<ContentPickerItem>,
	rows: List<ContentPickerItem>
) {
	val columns = generateSequence(
		resources.getInteger(R.integer.content_picker_columns)
	) { it / 2 }.takeWhile { it > 1 }.firstOrNull { fitsTiles(tiles, it) }
	val cardRows = if (columns == null) tiles + rows else rows
	if (columns != null) {
		addTiles(tiles, columns)
	}
	val card = LinearLayout(context).apply {
		orientation = LinearLayout.VERTICAL
		val margin = resources.getDimensionPixelSize(R.dimen.tile_gap)
		setPadding(margin, margin, margin, margin)
	}
	cardRows.forEachIndexed { index, item ->
		card.addItem(R.layout.row_action, item)
			.setGroupBackground(index == 0, index == cardRows.lastIndex)
	}
	addView(card)
}

private fun LinearLayout.addTiles(
	tiles: List<ContentPickerItem>,
	columns: Int
) {
	tiles.chunked(columns).forEach { items ->
		val line = LinearLayout(context)
		for (item in items) {
			line.addItem(R.layout.tile_content, item)
				.setGroupBackground(first = true, last = true)
		}
		addView(line)
	}
}

// Returns false if a word is wider than a tile and would be broken.
private fun LinearLayout.fitsTiles(
	tiles: List<ContentPickerItem>,
	columns: Int
): Boolean {
	val tile = LayoutInflater.from(context).inflate(
		R.layout.tile_content, this, false
	)
	val margin = resources.getDimensionPixelSize(R.dimen.tile_gap)
	// There's no layout yet, but the picker is as wide as the screen.
	val width = resources.configuration.screenWidthDp *
			resources.displayMetrics.density - paddingLeft - paddingRight
	val space = width / columns - 2 * margin -
			tile.paddingLeft - tile.paddingRight
	val paint = tile.findViewById<TextView>(R.id.title).paint
	return tiles.all { item ->
		item.title.unbreakableParts().all { paint.measureText(it) <= space }
	}
}

// Not every language has spaces between words.
private fun String.unbreakableParts(): List<String> {
	// TextView doesn't break lines after a hyphen within a word.
	val text = replace('-', NON_BREAKING_HYPHEN)
	val breaks = BreakIterator.getLineInstance().apply { setText(text) }
	return generateSequence(breaks.first()) {
		breaks.next().takeIf { it != BreakIterator.DONE }
	}.zipWithNext { start, end -> text.substring(start, end).trim() }.toList()
}

private const val NON_BREAKING_HYPHEN = '\u2011'

private fun LinearLayout.addItem(
	@LayoutRes layoutResId: Int,
	item: ContentPickerItem
): View {
	val view = LayoutInflater.from(context).inflate(layoutResId, this, false)
	view.findViewById<ImageView>(R.id.icon).setImageResource(item.iconResId)
	view.findViewById<TextView>(R.id.title).text = item.title
	item.summary?.let {
		view.findViewById<TextView>(R.id.summary).apply {
			text = it
			visibility = View.VISIBLE
		}
	}
	view.setOnClickListener { item.onClick() }
	addView(view)
	return view
}
