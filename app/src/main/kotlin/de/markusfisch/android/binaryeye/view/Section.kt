package de.markusfisch.android.binaryeye.view

import android.view.View
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_COLLAPSE
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_EXPAND
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs

// Makes this the headline of a section that can be opened and closed. The
// state is remembered, so whoever wants to see a section (or not) needs to
// open or close it just once. Returns a function that opens the section
// without changing what is remembered.
fun TextView.initSection(body: View, section: String): () -> Unit {
	var collapsed = prefs.isSectionCollapsed(section)
	fun update() {
		body.visibility = if (collapsed) View.GONE else View.VISIBLE
		setCompoundDrawablesRelativeWithIntrinsicBounds(
			compoundDrawablesRelative.first(),
			null,
			AppCompatResources.getDrawable(
				context,
				if (collapsed) R.drawable.ic_action_expand else R.drawable.ic_action_collapse
			),
			null
		)
		// Makes screen readers announce the state.
		val (offered, other) = if (collapsed) {
			Pair(ACTION_EXPAND, ACTION_COLLAPSE)
		} else {
			Pair(ACTION_COLLAPSE, ACTION_EXPAND)
		}
		ViewCompat.removeAccessibilityAction(this, other.id)
		ViewCompat.replaceAccessibilityAction(this, offered, null) { _, _ ->
			performClick()
		}
	}

	setOnClickListener {
		context.hideSoftKeyboard(this)
		collapsed = !collapsed
		prefs.setSectionCollapsed(section, collapsed)
		update()
	}
	update()
	return {
		collapsed = false
		update()
	}
}
