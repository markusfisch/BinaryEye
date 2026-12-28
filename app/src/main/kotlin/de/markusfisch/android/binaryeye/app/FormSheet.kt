package de.markusfisch.android.binaryeye.app

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import de.markusfisch.android.binaryeye.R

// The button at the bottom of a form.
enum class FormAction(
	@StringRes val titleResId: Int,
	@DrawableRes val iconResId: Int
) {
	FIND(R.string.action_find, R.drawable.ic_action_search),
	SAVE(R.string.action_save, R.drawable.ic_action_done)
}

// Shows the fields of the layout in a sheet. init() returns what the
// button does, which returns true if the sheet can be closed.
// Dialogs do not have a parent view.
@SuppressLint("InflateParams")
fun Context.showFormSheet(
	@StringRes titleResId: Int,
	@LayoutRes layoutResId: Int,
	action: FormAction,
	init: (View) -> () -> Boolean
): BottomSheetDialog {
	val dialog = BottomSheetDialog(this)
	val inflater = LayoutInflater.from(dialog.context)
	val view = inflater.inflate(R.layout.sheet_form, null)
	inflater.inflate(layoutResId, view.findViewById<ViewGroup>(R.id.fields))
	view.findViewById<TextView>(R.id.title).setText(titleResId)
	val submit = init(view)
	view.findViewById<MaterialButton>(R.id.submit).apply {
		setText(action.titleResId)
		setIconResource(action.iconResId)
		setOnClickListener {
			if (submit()) {
				dialog.dismiss()
			}
		}
	}
	dialog.setContentView(view)
	// The window of a sheet shrinks above the keyboard on all versions.
	dialog.window?.setSoftInputMode(
		WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
	)
	dialog.expandAtOnce()
	dialog.show()
	return dialog
}
