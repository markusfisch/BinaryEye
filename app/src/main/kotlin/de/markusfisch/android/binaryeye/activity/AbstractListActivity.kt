package de.markusfisch.android.binaryeye.activity

import android.view.View
import android.widget.ListAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.systemBarListViewScrollListener

// A list in a card with a hint below, and a button for what can be done.
abstract class AbstractListActivity : AbstractBaseActivity() {
	protected lateinit var listView: ListView

	protected fun setListContentView(@StringRes titleResId: Int) {
		setScreenContentView(R.layout.activity_list)
		setTitle(titleResId)
		listView = findViewById(R.id.list)
		listView.setOnScrollListener(systemBarListViewScrollListener)
		listView.setPaddingFromWindowInsets()
		findViewById<View>(R.id.inset_layout)
			.setPaddingFromWindowInsets(bottom = false)
	}

	protected fun setList(
		adapter: ListAdapter,
		hint: String? = null,
		@StringRes emptyResId: Int = 0
	) {
		if (hint != null) {
			val view = layoutInflater.inflate(
				R.layout.row_hint, listView, false
			) as TextView
			view.text = hint
			listView.addFooterView(view, null, false)
		}
		if (emptyResId != 0) {
			listView.emptyView = findViewById<TextView>(R.id.empty).apply {
				setText(emptyResId)
			}
		}
		listView.adapter = adapter
	}

	protected fun setListAction(
		@StringRes titleResId: Int,
		@DrawableRes iconResId: Int,
		onClick: () -> Unit
	) {
		findViewById<ExtendedFloatingActionButton>(R.id.list_action).apply {
			setText(titleResId)
			setIconResource(iconResId)
			setOnClickListener { onClick() }
			show()
		}
	}
}
