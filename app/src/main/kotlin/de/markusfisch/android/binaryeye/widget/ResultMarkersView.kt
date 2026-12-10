package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import kotlin.math.max

// Outlines the barcodes found in a picked image and highlights the
// selected one. Each marker holds the four corners of a barcode in
// view coordinates.
class ResultMarkersView(context: Context, attrs: AttributeSet) :
	View(context, attrs) {
	var selected = -1
		set(value) {
			field = value
			invalidate()
		}

	private val color = MaterialColors.getColor(
		context,
		androidx.appcompat.R.attr.colorPrimary,
		Color.WHITE
	)
	private val dp = context.resources.displayMetrics.density
	private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		this.color = this@ResultMarkersView.color
		style = Paint.Style.STROKE
		strokeJoin = Paint.Join.ROUND
		strokeWidth = 3f * dp
	}

	// A dark outline keeps markers visible on light backgrounds.
	private val contourPaint = Paint(strokePaint).apply {
		this.color = 0xcc000000.toInt()
	}
	private val selectedFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		this.color = ColorUtils.setAlphaComponent(
			this@ResultMarkersView.color,
			0xaa
		)
		style = Paint.Style.FILL
	}
	private val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		this.color = 0x88000000.toInt()
		style = Paint.Style.FILL
	}
	private val minTouchSize = 48f * dp
	private val paths = mutableListOf<Path>()
	private var markers: List<FloatArray> = emptyList()

	fun setMarkers(markers: List<FloatArray>, selected: Int) {
		this.markers = markers
		paths.clear()
		markers.mapTo(paths) { it.toPath() }
		this.selected = selected
	}

	fun clear() {
		if (markers.isNotEmpty()) {
			setMarkers(emptyList(), -1)
		}
	}

	// Returns the index of the marker at the given point in view
	// coordinates, or -1. Small markers get a bigger touch target.
	fun indexAt(x: Float, y: Float): Int {
		var best = -1
		var bestArea = Float.MAX_VALUE
		val bounds = RectF()
		markers.forEachIndexed { index, marker ->
			bounds.setBoundsOf(marker)
			val growX = max(0f, minTouchSize - bounds.width()) / 2f
			val growY = max(0f, minTouchSize - bounds.height()) / 2f
			bounds.inset(-growX, -growY)
			val area = bounds.width() * bounds.height()
			// Prefer the smallest marker if they overlap.
			if (bounds.contains(x, y) && area < bestArea) {
				best = index
				bestArea = area
			}
		}
		return best
	}

	override fun onDraw(canvas: Canvas) {
		val thin = 3f * dp
		val thick = 6f * dp
		paths.forEachIndexed { index, path ->
			val isSelected = index == selected
			when {
				isSelected -> canvas.drawPath(path, selectedFillPaint)
				// Dim the others once there is a selection.
				selected > -1 -> canvas.drawPath(path, dimPaint)
			}
			val width = if (isSelected) thick else thin
			contourPaint.strokeWidth = width + 2f * dp
			strokePaint.strokeWidth = width
			canvas.drawPath(path, contourPaint)
			canvas.drawPath(path, strokePaint)
		}
	}
}

private fun FloatArray.toPath() = Path().apply {
	moveTo(this@toPath[0], this@toPath[1])
	var i = 2
	while (i < size - 1) {
		lineTo(this@toPath[i], this@toPath[i + 1])
		i += 2
	}
	close()
}

private fun RectF.setBoundsOf(points: FloatArray) {
	set(points[0], points[1], points[0], points[1])
	var i = 2
	while (i < points.size - 1) {
		union(points[i], points[i + 1])
		i += 2
	}
}
