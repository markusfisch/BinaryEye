package de.markusfisch.android.binaryeye.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.isEmpty
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setGroupBackground

// What the sheet shows in addition to the menu items.
class ActionSheetOptions(
	val headlines: Map<Int, Int> = emptyMap(),
	val summaries: Map<Int, CharSequence> = emptyMap()
)

// Shows a card for every group of the menu.
// Dialogs do not have a parent view.
@SuppressLint("InflateParams")
fun Context.showActionSheet(
	items: List<MenuItem>,
	options: ActionSheetOptions = ActionSheetOptions(),
	onSelect: (MenuItem) -> Unit
): BottomSheetDialog {
	val dialog = BottomSheetDialog(this)
	val view = LayoutInflater.from(dialog.context)
		.inflate(R.layout.sheet_actions, null)
	val list = view.findViewById<ViewGroup>(R.id.actions)

	fun addItem(item: MenuItem) = list.addAction(
		item.title,
		item.icon,
		options.summaries[item.itemId],
		item.isEnabled
	) {
		dialog.dismiss()
		onSelect(item)
	}.apply {
		findViewById<MaterialSwitch>(R.id.checked).apply {
			visibility = if (item.isCheckable) View.VISIBLE else View.GONE
			isChecked = item.isChecked
		}
	}

	items.groupBy { it.groupId }.forEach { (groupId, group) ->
		list.addHeadline(options.headlines[groupId])
		group.map(::addItem).joinToGroup()
	}
	dialog.setContentView(view)
	dialog.expandAtOnce()
	dialog.show()
	return dialog
}

// Half open sheets hide actions, in landscape most of them.
fun BottomSheetDialog.expandAtOnce() {
	behavior.skipCollapsed = true
	behavior.state = BottomSheetBehavior.STATE_EXPANDED
}

private fun List<View>.joinToGroup() = forEachIndexed { index, view ->
	view.setGroupBackground(index == 0, index == lastIndex)
}

// Just a gap between two groups without a title.
private fun ViewGroup.addHeadline(titleResId: Int?) {
	if (titleResId == null && isEmpty()) {
		return
	}
	val headline = LayoutInflater.from(context)
		.inflate(R.layout.row_headline, this, false) as TextView
	if (titleResId != null) {
		headline.setText(titleResId)
	} else {
		headline.layoutParams.height =
			resources.getDimensionPixelSize(R.dimen.group_space)
	}
	addView(headline)
}

private fun ViewGroup.addAction(
	title: CharSequence?,
	icon: Drawable?,
	summary: CharSequence? = null,
	enabled: Boolean = true,
	onClick: () -> Unit
): View {
	val row = LayoutInflater.from(context).inflate(R.layout.row_action, this, false)
	row.findViewById<TextView>(R.id.title).text = title
	row.findViewById<TextView>(R.id.summary).apply {
		text = summary
		visibility = if (summary == null) View.GONE else View.VISIBLE
	}
	row.findViewById<ImageView>(R.id.icon).setImageDrawable(icon)
	row.isEnabled = enabled
	row.alpha = if (enabled) 1f else .5f
	row.setOnClickListener { onClick() }
	addView(row)
	return row
}
