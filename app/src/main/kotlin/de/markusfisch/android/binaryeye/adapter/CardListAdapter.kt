package de.markusfisch.android.binaryeye.adapter

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.LayoutRes
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setGroupBackground

class CardRow(
	val iconResId: Int,
	val title: CharSequence,
	val subtitle: CharSequence? = null
)

// Shows all items as rows of one card.
class CardListAdapter<T : Any>(
	context: Context,
	items: List<T>,
	@LayoutRes layoutResId: Int = R.layout.row_list,
	private val rowFor: (T) -> CardRow,
	private val bind: (View, T) -> Unit = { _, _ -> }
) : ArrayAdapter<T>(context, layoutResId, R.id.title, items) {
	override fun getView(
		position: Int,
		convertView: View?,
		parent: ViewGroup
	): View {
		val view = super.getView(position, convertView, parent)
		val item = getItem(position) ?: return view
		val row = rowFor(item)
		view.findViewById<ImageView>(R.id.icon).setImageResource(row.iconResId)
		view.findViewById<TextView>(R.id.title).text = row.title
		view.findViewById<TextView>(R.id.subtitle).apply {
			text = row.subtitle
			isVisible = row.subtitle != null
		}
		view.findViewById<View>(R.id.card).setGroupBackground(
			position == 0,
			position == count - 1
		)
		bind(view, item)
		return view
	}
}
