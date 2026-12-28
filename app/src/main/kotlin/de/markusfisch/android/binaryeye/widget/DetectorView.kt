package de.markusfisch.android.binaryeye.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.graphics.Region
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import com.google.android.material.color.MaterialColors
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.graphics.getBitmapFromDrawable
import de.markusfisch.android.binaryeye.view.actionBarSize
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class DetectorView : View {
	val coordinates = FloatArray(32)
	val roi = Rect()

	var cropHandleName: String? = null
	var onRoiChange: (() -> Unit)? = null
	var onRoiChanged: (() -> Unit)? = null

	// The corner of the crop window the handle rests in. There, it's out of
	// the way of the controls.
	var cropHandleAtEnd = false
		set(value) {
			field = value
			requestLayout()
		}

	// Draws the handle instead of this view if set.
	var handleView: View? = null

	private val invalidateRunnable: Runnable = Runnable {
		coordinatesLast = 0
		invalidate()
	}
	private val overlayColor = ColorUtils.setAlphaComponent(
		MaterialColors.getColor(
			context,
			com.google.android.material.R.attr.colorOnSurface,
			Color.WHITE
		),
		0x99
	)
	private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		color = overlayColor
		style = Paint.Style.FILL
	}
	private val crosshairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		color = overlayColor
		style = Paint.Style.STROKE
		strokeWidth = context.resources.displayMetrics.density
	}
	private val dotRadius: Float
	private val handleBitmap = resources.getBitmapFromDrawable(
		R.drawable.button_crop,
		context.theme
	)
	private val handleXRadius = handleBitmap.width / 2
	private val handleYRadius = handleBitmap.height / 2
	private val inactiveHandlePos = Point(-1, -1)
	private val handlePos = Point(inactiveHandlePos)
	private val handleHome = Point()
	private val center = Point()
	private val touchDown = Point()
	private val distToFull: Int
	private val minMoveThresholdSq: Int
	private val cornerRadius: Int
	private val padding: Int
	private val homeMargin: Int
	private val barHeight: Int

	@get:VisibleForTesting
	internal val handlePosition get() = Point(handlePos)

	private var viewWidth = 0
	private var viewHeight = 0
	private var coordinatesLast = 0
	private var handleGrabbed = false
	private var handleActive = false
	private var minY = 0
	private var maxY = 0
	private var minDist = 0
	private var shadeColor = 0

	init {
		val dp = context.resources.displayMetrics.density
		dotRadius = 8f * dp
		distToFull = (24f * dp).roundToInt()
		val minMoveThreshold = (8f * dp).roundToInt()
		minMoveThresholdSq = minMoveThreshold * minMoveThreshold
		cornerRadius = (8f * dp).roundToInt()
		padding = (20f * dp).roundToInt()
		// From the edge to the center of the light.
		homeMargin = (44f * dp).roundToInt()
		barHeight = context.actionBarSize()
		isSaveEnabled = true
	}

	constructor(context: Context, attrs: AttributeSet) :
			super(context, attrs)

	constructor(context: Context, attrs: AttributeSet, defStyleAttr: Int) :
			super(context, attrs, defStyleAttr)

	fun storeCropHandlePos() {
		val name = cropHandleName ?: return
		val pos = if (handleActive) {
			handlePos
		} else {
			inactiveHandlePos
		}
		prefs.storeCropHandle(
			name,
			viewWidth,
			viewHeight,
			pos
		)
	}

	fun updateCropHandlePos() {
		val name = cropHandleName ?: return
		if (viewWidth < 1 || viewHeight < 1) {
			return
		}
		val cropHandle = prefs.restoreCropHandle(name, viewWidth, viewHeight)
		if (cropHandle.x == -2) {
			setHandleToDefaultRoi()
		} else {
			handlePos.set(cropHandle.x, cropHandle.y)
			handleActive = handlePos.x > -1
			// It was in the opposite corner in previous versions, and is
			// on the other side if the layout direction has changed.
			moveHandleToCorner()
		}
		if (handleActive) {
			updateClipRect()
		} else {
			reset()
		}
	}

	fun update(numberOfCoordinates: Int) {
		coordinatesLast = numberOfCoordinates
		invalidate()
		removeCallbacks(invalidateRunnable)
		postDelayed(invalidateRunnable, 500)
	}

	@SuppressLint("ClickableViewAccessibility")
	override fun onTouchEvent(event: MotionEvent?): Boolean {
		event ?: return super.onTouchEvent(event)
		val x = event.x.roundToInt()
		val y = event.y.roundToInt()
		return when (event.actionMasked) {
			MotionEvent.ACTION_DOWN -> {
				if (prefs.showCropHandle) {
					touchDown.set(x, y)
					handleGrabbed = abs(x - handlePos.x) < handleXRadius &&
							abs(y - handlePos.y) < handleYRadius
					if (handleGrabbed) {
						onRoiChange?.invoke()
					}
					handleGrabbed
				} else {
					false
				}
			}

			MotionEvent.ACTION_MOVE -> {
				if (handleGrabbed) {
					handlePos.set(x, y)
					handleActive = handleActive ||
							distSq(handlePos, touchDown) > minMoveThresholdSq
					if (handleActive) {
						updateClipRect()
						invalidate()
					}
					true
				} else {
					false
				}
			}

			MotionEvent.ACTION_CANCEL -> {
				if (handleGrabbed) {
					snap(x, y)
					if (handleActive) {
						moveHandleToCorner()
						updateClipRect()
						invalidate()
					}
					handleGrabbed = false
					onRoiChanged?.invoke()
				}
				false
			}

			MotionEvent.ACTION_UP -> {
				if (handleGrabbed) {
					if (!handleActive) {
						setHandleToDefaultRoi()
					} else {
						snap(x, y)
					}
					if (handleActive) {
						moveHandleToCorner()
						updateClipRect()
						invalidate()
					}
					onRoiChanged?.invoke()
					handleGrabbed = false
				}
				false
			}

			else -> super.onTouchEvent(event)
		}
	}

	private fun setHandleToDefaultRoi() {
		val mn = min(center.x, center.y) * .8f
		handlePos.set(
			(center.x + mn).roundToInt(),
			max((center.y - mn).roundToInt(), toolbarCenterY())
		)
		moveHandleToCorner()
		handleActive = true
	}

	// The crop window is always centered, so the handle can be in any corner
	// without changing the window.
	private fun moveHandleToCorner() {
		val dx = abs(handlePos.x - center.x)
		handlePos.set(
			center.x + if (isHandleLeft()) -dx else dx,
			center.y - abs(handlePos.y - center.y)
		)
	}

	private fun toolbarCenterY() = paddingTop + barHeight / 2

	private fun isHandleLeft() =
		cropHandleAtEnd == (layoutDirection == LAYOUT_DIRECTION_RTL)

	private fun snap(x: Int, y: Int) {
		val cx = clampX(x)
		val cy = clampY(y)
		val dx = abs(cx - center.x)
		val dy = abs(cy - center.y)
		// Check if handle is close to the vertical or horizontal center line.
		if (dx < distToFull ||
			dy < distToFull ||
			// Check if handle is close to a screen corner.
			((abs(cy - minY) < distToFull || abs(maxY - cy) < distToFull) &&
					abs(dx - center.x) < distToFull)
		) {
			reset()
			invalidate()
		}
	}

	private fun reset() {
		handlePos.set(handleHome)
		handleActive = false
		roi.set(0, 0, 0, 0)
	}

	override fun onLayout(
		changed: Boolean,
		left: Int,
		top: Int,
		right: Int,
		bottom: Int
	) {
		super.onLayout(changed, left, top, right, bottom)
		viewWidth = right - left
		viewHeight = bottom - top
		center.set(
			viewWidth / 2,
			viewHeight / 2
		)
		minY = padding * 2
		maxY = viewHeight - minY
		// Below the light, because the title needs the row of the toolbar.
		handleHome.set(
			if (layoutDirection == LAYOUT_DIRECTION_RTL) {
				paddingLeft + homeMargin
			} else {
				viewWidth - paddingRight - homeMargin
			},
			toolbarCenterY() + handleBitmap.height
		)
		updateCropHandlePos()
	}

	override fun invalidate() {
		super.invalidate()
		handleView?.invalidate()
	}

	override fun onDraw(canvas: Canvas) {
		if (handleActive) {
			canvas.drawClip()
		}
		if (prefs.showCrosshairs) {
			canvas.drawCrosshairs()
		}
		canvas.drawDots()
		if (handleView == null) {
			drawHandle(canvas)
		}
	}

	fun getHorizontalCrosshairY() = if (handleActive) {
		(roi.top + roi.bottom) * .5f
	} else {
		viewHeight * .5f
	}

	private fun Canvas.drawDots() {
		var i = 0
		while (i < coordinatesLast) {
			drawCircle(
				coordinates[i++],
				coordinates[i++],
				dotRadius,
				dotPaint
			)
		}
	}

	private fun Canvas.drawClip() {
		if (minDist < 1) {
			return
		}
		val radius = min(minDist / 2, cornerRadius).toFloat()
		withSave {
			clipOutPathCompat(
				calculateRoundedRectPath(
					roi.left.toFloat(),
					roi.top.toFloat(),
					roi.right.toFloat(),
					roi.bottom.toFloat(),
					radius,
					radius
				)
			)
			drawColor(shadeColor)
		}
	}

	fun drawHandle(canvas: Canvas) {
		if (!prefs.showCropHandle) {
			return
		}
		canvas.drawBitmap(
			handleBitmap,
			(handlePos.x - handleXRadius).toFloat(),
			(handlePos.y - handleYRadius).toFloat(),
			null
		)
	}

	private fun Canvas.drawCrosshairs() {
		val left: Float
		val top: Float
		val right: Float
		val bottom: Float
		if (handleActive) {
			left = roi.left.toFloat()
			top = roi.top.toFloat()
			right = roi.right.toFloat()
			bottom = roi.bottom.toFloat()
		} else {
			left = 0f
			top = 0f
			right = viewWidth.toFloat()
			bottom = viewHeight.toFloat()
		}
		val cx = (left + right) * .5f
		val cy = (top + bottom) * .5f
		drawLine(cx, top, cx, bottom, crosshairPaint)
		drawLine(left, cy, right, cy, crosshairPaint)
	}

	private fun updateClipRect() {
		clampHandlePos()
		val dx = abs(handlePos.x - center.x)
		val dy = abs(handlePos.y - center.y)
		minDist = min(dx, dy)
		shadeColor = (min(
			1f,
			minDist.toFloat() / distToFull.toFloat()
		) * 128f).toInt() shl 24
		roi.set(
			center.x - dx,
			center.y - dy,
			center.x + dx,
			center.y + dy
		)
	}

	private fun clampHandlePos() {
		handlePos.x = clampX(handlePos.x)
		handlePos.y = clampY(handlePos.y)
	}

	private fun clampX(x: Int) = min(center.x * 2, max(0, x))

	private fun clampY(y: Int) = min(maxY, max(minY, y))
}

private fun distSq(a: Point, b: Point): Int {
	val dx = a.x - b.x
	val dy = a.y - b.y
	return dx * dx + dy * dy
}

private fun Point.set(point: Point) {
	x = point.x
	y = point.y
}

private fun Canvas.clipOutPathCompat(path: Path) {
	if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
		clipOutPath(path)
	} else {
		@Suppress("DEPRECATION")
		clipPath(path, Region.Op.DIFFERENCE)
	}
}

private fun calculateRoundedRectPath(
	left: Float,
	top: Float,
	right: Float,
	bottom: Float,
	rx: Float,
	ry: Float
): Path {
	val width = right - left
	val height = bottom - top
	val widthMinusCorners = width - 2 * rx
	val heightMinusCorners = height - 2 * ry
	return Path().apply {
		moveTo(right, top + ry)
		rQuadTo(0f, -ry, -rx, -ry)
		rLineTo(-widthMinusCorners, 0f)
		rQuadTo(-rx, 0f, -rx, ry)
		rLineTo(0f, heightMinusCorners)
		rQuadTo(0f, ry, rx, ry)
		rLineTo(widthMinusCorners, 0f)
		rQuadTo(rx, 0f, rx, -ry)
		rLineTo(0f, -heightMinusCorners)
		close()
	}
}
