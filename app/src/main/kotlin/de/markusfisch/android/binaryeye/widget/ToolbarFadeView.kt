package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.annotation.VisibleForTesting
import androidx.core.graphics.ColorUtils
import androidx.core.view.descendants
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.google.android.material.floatingtoolbar.FloatingToolbarLayout
import de.markusfisch.android.binaryeye.R
import kotlin.math.max

// Fades out what's behind the floating toolbar, so it stands out and no
// text shows above and below it. Follows the toolbar of the screen, for
// example when the keyboard opens, and goes away with it.
class ToolbarFadeView(context: Context, attrs: AttributeSet) :
	View(context, attrs) {
	// How far the fade begins above the toolbar.
	var fadeHeight = resources.getDimensionPixelSize(R.dimen.toolbar_fade)

	// What must stay visible, like the window that is scanned. This is
	// the Rect of another view of the same size, that may change it.
	var keepClear: Rect? = null

	@get:VisibleForTesting
	internal var fadeTop = NO_FADE
		private set

	private val color = MaterialColors.getColor(
		context,
		MaterialR.attr.colorSurface,
		Color.BLACK
	)
	private val colors = intArrayOf(
		ColorUtils.setAlphaComponent(color, 0),
		ColorUtils.setAlphaComponent(color, 0xe0),
		color
	)
	private val paint = Paint()
	private val location = IntArray(2)
	private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
		followToolbar()
		true
	}
	private var toolbar: View? = null
	private var toolbarBottom = 0
	private val clear = Rect()

	override fun onAttachedToWindow() {
		super.onAttachedToWindow()
		viewTreeObserver.addOnPreDrawListener(preDrawListener)
	}

	override fun onDetachedFromWindow() {
		viewTreeObserver.removeOnPreDrawListener(preDrawListener)
		toolbar = null
		super.onDetachedFromWindow()
	}

	override fun onDraw(canvas: Canvas) {
		if (fadeTop == NO_FADE) {
			return
		}
		if (clear.isEmpty || clear.bottom <= fadeTop) {
			canvas.fade(0, fadeTop, width, height)
			return
		}
		val top = max(fadeTop, clear.top)
		canvas.fade(0, fadeTop, width, top)
		canvas.fade(0, top, clear.left, clear.bottom)
		canvas.fade(clear.right, top, width, clear.bottom)
		canvas.fade(0, clear.bottom, width, height)
	}

	private fun Canvas.fade(left: Int, top: Int, right: Int, bottom: Int) {
		if (left < right && top < bottom) {
			drawRect(
				left.toFloat(), top.toFloat(),
				right.toFloat(), bottom.toFloat(),
				paint
			)
		}
	}

	private fun followToolbar() {
		val view = toolbar ?: (parent as? ViewGroup)?.descendants?.firstOrNull {
			it is FloatingToolbarLayout
		}?.also { toolbar = it } ?: return
		var top = NO_FADE
		var bottom = 0
		if (view.isShown && view.height > 0) {
			getLocationInWindow(location)
			val y = location[1]
			view.getLocationInWindow(location)
			top = location[1] - y - fadeHeight
			bottom = location[1] - y + view.height
		}
		val window = keepClear ?: NOTHING
		if (top == fadeTop && bottom == toolbarBottom && window == clear) {
			return
		}
		clear.set(window)
		fadeTop = top
		toolbarBottom = bottom
		if (top != NO_FADE) {
			paint.shader = LinearGradient(
				0f, top.toFloat(), 0f, bottom.toFloat(),
				colors, STOPS, Shader.TileMode.CLAMP
			)
		}
		invalidate()
	}

	companion object {
		@VisibleForTesting
		internal const val NO_FADE = Int.MIN_VALUE

		private val NOTHING = Rect()
		private val STOPS = floatArrayOf(0f, .55f, 1f)
	}
}
