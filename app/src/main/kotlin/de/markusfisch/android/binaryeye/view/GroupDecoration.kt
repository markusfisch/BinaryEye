package de.markusfisch.android.binaryeye.view

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import de.markusfisch.android.binaryeye.R

// Shows neighboring rows of the same group as one card. Rows without a
// group, like headlines, are only aligned with the cards.
class GroupDecoration(
	context: Context,
	private val groups: () -> List<Int?>
) : RecyclerView.ItemDecoration() {
	private val margin = context.resources.getDimensionPixelSize(R.dimen.group_margin)
	private val gap = context.resources.getDimensionPixelSize(R.dimen.group_gap)
	private val space = context.resources.getDimensionPixelSize(R.dimen.group_space)

	override fun getItemOffsets(
		outRect: Rect,
		view: View,
		parent: RecyclerView,
		state: RecyclerView.State
	) {
		val groups = groups()
		val position = parent.getChildAdapterPosition(view)
		val group = groups.getOrNull(position)
		if (group == null) {
			if (position in groups.indices) {
				outRect.set(margin, 0, margin, 0)
			}
			return
		}
		val first = group != groups.getOrNull(position - 1)
		val last = group != groups.getOrNull(position + 1)
		view.setGroupBackground(first, last)
		outRect.set(margin, 0, margin, if (last) space else gap)
	}
}
