package de.markusfisch.android.binaryeye.activity

import android.app.Activity
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R

fun Activity.confirmRemoval(@StringRes messageResId: Int, remove: () -> Unit) {
	MaterialAlertDialogBuilder(this)
		.setMessage(messageResId)
		.setPositiveButton(R.string.action_remove) { _, _ -> remove() }
		.setNegativeButton(android.R.string.cancel) { _, _ -> }
		.show()
}
