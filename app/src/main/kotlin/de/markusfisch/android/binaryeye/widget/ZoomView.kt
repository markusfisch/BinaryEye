package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.util.AttributeSet
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.widget.AppCompatButton
import de.markusfisch.android.binaryeye.R
import java.text.NumberFormat
import kotlin.math.roundToInt

// Offers fixed zoom steps. The step the zoom is at shows the actual
// ratio because swiping sets anything in between.
class ZoomView(context: Context, attrs: AttributeSet) :
	LinearLayout(context, attrs) {
	var onZoom: ((Float) -> Unit)? = null
	var ratio = MIN_RATIO
		set(value) {
			field = value
			update()
		}

	// Limits what can be set, but doesn't change the ratio, because
	// another camera may support it.
	var maxRatio = MIN_RATIO
		set(value) {
			field = value
			update()
		}

	private val format = NumberFormat.getInstance().apply {
		maximumFractionDigits = 1
	}
	private val buttons = steps.map { step ->
		AppCompatButton(
			ContextThemeWrapper(context, R.style.ZoomButton),
			null,
			0
		).apply {
			setOnClickListener {
				ratio = step
				onZoom?.invoke(step)
			}
			this@ZoomView.addView(this)
		}
	}

	init {
		update()
	}

	private fun update() {
		val current = ratio.coerceIn(MIN_RATIO, maxOf(MIN_RATIO, maxRatio)).round()
		val active = steps.indexOfLast { it <= current }
		buttons.forEachIndexed { index, button ->
			val step = steps[index]
			button.isSelected = index == active
			button.text = context.getString(
				R.string.zoom_ratio,
				format.format(if (index == active) current else step)
			)
			button.visibility = if (step <= maxRatio) View.VISIBLE else View.GONE
		}
		// There's no choice with a single step.
		visibility = if (maxRatio < steps[1]) View.GONE else View.VISIBLE
	}

	companion object {
		const val MIN_RATIO = 1f
		private val steps = listOf(MIN_RATIO, 2f, 4f)
	}
}

// To what is shown.
private fun Float.round() = (this * 10f).roundToInt() / 10f
