package de.markusfisch.android.binaryeye.view

import android.app.Activity
import android.view.ViewGroup
import android.widget.Button
import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.descendants
import com.google.android.material.floatingtoolbar.FloatingToolbarLayout

// The labels in the toolbar don't grow with the font size of the system
// because there's no space. So show them in a tooltip that does.
fun Activity.initToolbarTooltips() {
	findViewById<ViewGroup>(android.R.id.content).descendants
		.filterIsInstance<FloatingToolbarLayout>()
		.flatMap { it.descendants }
		.filterIsInstance<Button>()
		.forEach { it.updateTooltip() }
}

fun Button.updateTooltip() {
	TooltipCompat.setTooltipText(this, contentDescription ?: text)
}
