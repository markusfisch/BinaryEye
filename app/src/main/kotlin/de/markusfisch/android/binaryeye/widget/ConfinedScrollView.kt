package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.widget.ScrollView
import de.markusfisch.android.binaryeye.view.colorSystemAndToolBars

class ConfinedScrollView : ScrollView {
	private var scrollable = false
	private var lastPaddingBottom = 0

	constructor(context: Context, attrs: AttributeSet, defStyle: Int) :
			super(context, attrs, defStyle)

	constructor(context: Context, attrs: AttributeSet) :
			this(context, attrs, 0)

	override fun onLayout(
		changed: Boolean,
		left: Int,
		top: Int,
		right: Int,
		bottom: Int
	) {
		super.onLayout(changed, left, top, right, bottom)
		// The soft keyboard arrives as bottom padding, which doesn't
		// change the size of this view, so ScrollView doesn't keep the
		// focused view visible by itself.
		if (paddingBottom > lastPaddingBottom) {
			post { scrollFocusedIntoView() }
		}
		lastPaddingBottom = paddingBottom
		if (changed) {
			// Give Android some time to settle down before running this,
			// not putting it on the queue makes it only work sometimes.
			post {
				getChildAt(0)?.also { child ->
					scrollable = height <
							child.height + paddingTop + paddingBottom
					colorSystemAndToolBars(
						context,
						scrollY > 0,
						scrollable
					)
				}
			}
		}
	}

	private fun scrollFocusedIntoView() {
		val focused = findFocus() ?: return
		val rect = Rect()
		// For a text field, this is the line with the cursor.
		focused.getFocusedRect(rect)
		offsetDescendantRectToMyCoords(focused, rect)
		val margin = (16 * resources.displayMetrics.density).toInt()
		val visibleTop = scrollY + paddingTop
		val visibleBottom = scrollY + height - paddingBottom
		val dy = when {
			rect.bottom + margin > visibleBottom -> rect.bottom + margin - visibleBottom
			rect.top - margin < visibleTop -> rect.top - margin - visibleTop
			else -> 0
		}
		if (dy != 0) {
			smoothScrollBy(0, dy)
		}
	}

	override fun onScrollChanged(x: Int, y: Int, oldx: Int, oldy: Int) {
		super.onScrollChanged(x, y, oldx, oldy)
		colorSystemAndToolBars(context, y > 0, scrollable)
	}
}
