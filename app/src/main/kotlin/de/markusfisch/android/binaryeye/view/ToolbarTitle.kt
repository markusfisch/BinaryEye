package de.markusfisch.android.binaryeye.view

import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.children

// Wraps titles that are too long instead of cutting them off. There's
// space for two lines, one of which may be used by the subtitle.
fun Toolbar.wrapTitle() {
	textView(title)?.apply {
		isSingleLine = false
		maxLines = if (subtitle.isNullOrEmpty()) 2 else 1
	}
}

// Toolbar doesn't give access to the views of its title and subtitle.
fun Toolbar.textView(text: CharSequence?) = children
	.filterIsInstance<TextView>()
	.lastOrNull { it.text.toString() == text?.toString() }
