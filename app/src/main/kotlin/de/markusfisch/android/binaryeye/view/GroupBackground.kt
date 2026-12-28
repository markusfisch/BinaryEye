package de.markusfisch.android.binaryeye.view

import android.content.res.ColorStateList
import android.graphics.drawable.RippleDrawable
import android.view.View
import androidx.core.view.isVisible
import com.google.android.material.color.MaterialColors
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.ShapeAppearanceModel
import de.markusfisch.android.binaryeye.R

// The color of selected rows. Has to go with the text colors for surfaces,
// because the text doesn't change when a row is selected.
val selectionColorAttr = com.google.android.material.R.attr.colorPrimaryContainer

// Makes neighboring rows look like one card, with round corners at the
// outside only. Activated rows are highlighted.
fun View.setGroupBackground(first: Boolean, last: Boolean) {
	val position = Pair(first, last)
	val current = background
	if (current != null && getTag(R.id.group_position) == Pair(position, current)) {
		return
	}
	val outer = resources.getDimension(R.dimen.group_corner)
	val inner = resources.getDimension(R.dimen.group_inner_corner)
	val top = if (first) outer else inner
	val bottom = if (last) outer else inner
	val shape = MaterialShapeDrawable(
		ShapeAppearanceModel.builder()
			.setTopLeftCornerSize(top)
			.setTopRightCornerSize(top)
			.setBottomLeftCornerSize(bottom)
			.setBottomRightCornerSize(bottom)
			.build()
	)
	shape.fillColor = ColorStateList(
		arrayOf(intArrayOf(android.R.attr.state_activated), intArrayOf()),
		intArrayOf(
			MaterialColors.getColor(this, selectionColorAttr),
			MaterialColors.getColor(
				this,
				com.google.android.material.R.attr.colorSurfaceContainerHigh
			)
		)
	)
	val drawable = RippleDrawable(
		ColorStateList.valueOf(
			MaterialColors.getColor(
				this,
				androidx.appcompat.R.attr.colorControlHighlight
			)
		),
		shape,
		null
	)
	background = drawable
	// Something else, like a preference, may replace the background.
	setTag(R.id.group_position, Pair(position, drawable))
}

// Shows the visible ones of these views as one card.
fun List<View>.setGroupBackground() {
	val visible = filter { it.isVisible }
	visible.forEachIndexed { index, view ->
		view.setGroupBackground(index == 0, index == visible.lastIndex)
	}
}
