package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import kotlin.math.min
import kotlin.math.roundToInt

class CropImageView(context: Context, attr: AttributeSet) :
	ConfinedScalingImageView(context, attr) {
	var onScan: (() -> Unit)? = null

	// Invoked right away when the image moves, before onScan.
	var onMove: (() -> Unit)? = null

	private val lastMappedRect = RectF()
	private var lastRotation = Float.NaN
	private val onScanRunnable = Runnable { onScan?.invoke() }

	fun getBoundsRect() = Rect(
		bounds.left.roundToInt(),
		bounds.top.roundToInt(),
		bounds.right.roundToInt(),
		bounds.bottom.roundToInt()
	)

	// The crop is smaller than the screen, so it would cut off the ends of a
	// wide barcode that fills the width. Images the crop limits in the other
	// dimension would become a lot smaller, so these are left as they are,
	// just like images that have been enlarged.
	fun fitIntoCrop(crop: Rect) {
		val image = RectF(mappedRect ?: return)
		if (crop.isEmpty || image.isEmpty ||
			image.width() > bounds.width() + 1f ||
			image.height() > bounds.height() + 1f
		) {
			return
		}
		val scaleX = crop.width() / image.width()
		val scaleY = crop.height() / image.height()
		val fillsWidth = bounds.width() / image.width() <=
				bounds.height() / image.height()
		val scale = if (fillsWidth) scaleX else scaleY
		if (scale > min(scaleX, scaleY) || scale !in MIN_CROP_SCALE..1f) {
			return
		}
		// Setting the matrix resets the minimum width.
		val lastMinWidth = minWidth
		imageMatrix = Matrix(imageMatrix).apply {
			postScale(scale, scale, image.centerX(), image.centerY())
			postTranslate(
				crop.exactCenterX() - image.centerX(),
				crop.exactCenterY() - image.centerY()
			)
		}
		minWidth = min(lastMinWidth, image.width() * scale)
	}

	override fun onDraw(canvas: Canvas) {
		super.onDraw(canvas)
		val mr = mappedRect ?: return
		val rotation = imageRotation
		if (mr != lastMappedRect || rotation != lastRotation) {
			onMove?.invoke()
			removeCallbacks(onScanRunnable)
			postDelayed(onScanRunnable, 300)
			lastMappedRect.set(mr)
			lastRotation = rotation
		}
	}

	private companion object {
		// Don't shrink images into a tiny crop.
		private const val MIN_CROP_SCALE = .3f
	}
}
