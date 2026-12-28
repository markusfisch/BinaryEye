package de.markusfisch.android.binaryeye.widget

import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.LayoutRes
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setGroupBackground

class ContentPickerItem(
	val iconResId: Int,
	val title: String,
	val summary: String? = null,
	val onClick: () -> Unit
)

// Adds tiles for what most people want, and a card with rows below for
// everything else.
fun LinearLayout.addContentPicker(
	tiles: List<ContentPickerItem>,
	rows: List<ContentPickerItem>
) {
	val columns = resources.getInteger(R.integer.content_picker_columns)
	tiles.chunked(columns).forEach { items ->
		val line = LinearLayout(context)
		for (item in items) {
			line.addItem(R.layout.tile_content, item)
				.setGroupBackground(first = true, last = true)
		}
		addView(line)
	}
	val card = LinearLayout(context).apply {
		orientation = LinearLayout.VERTICAL
		val margin = resources.getDimensionPixelSize(R.dimen.tile_gap)
		setPadding(margin, margin, margin, margin)
	}
	rows.forEachIndexed { index, item ->
		card.addItem(R.layout.row_action, item)
			.setGroupBackground(index == 0, index == rows.lastIndex)
	}
	addView(card)
}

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
