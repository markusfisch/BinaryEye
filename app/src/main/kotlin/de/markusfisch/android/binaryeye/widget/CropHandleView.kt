package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View

// Draws the crop handle of a DetectorView above the controls, because
// the handle takes precedence when it's moved over them.
class CropHandleView(context: Context, attrs: AttributeSet) :
	View(context, attrs) {
	var detectorView: DetectorView? = null
		set(value) {
			field = value
			value?.handleView = this
		}

	override fun onDraw(canvas: Canvas) {
		detectorView?.drawHandle(canvas)
	}
}
