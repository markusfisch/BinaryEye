package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets

// A screen for a few rows or fields, and maybe a button for all of them.
abstract class RowsActivity : AbstractBaseActivity() {
	protected lateinit var rows: ViewGroup
	protected lateinit var mainButton: ExtendedFloatingActionButton

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_rows)
		rows = findViewById(R.id.rows)
		mainButton = findViewById(R.id.list_action)
		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(
			bottom = false
		)
		findViewById<View>(R.id.scroll_view).setPaddingFromWindowInsets()
	}

	protected fun setMainButton(
		@StringRes titleResId: Int,
		@DrawableRes iconResId: Int,
		onClick: () -> Unit
	) = mainButton.apply {
		setText(titleResId)
		setIconResource(iconResId)
		setOnClickListener { onClick() }
		visibility = View.VISIBLE
	}
}
