package de.markusfisch.android.binaryeye.widget

import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import de.markusfisch.android.binaryeye.R
import java.util.Locale

// Edits bytes as hex digits, with read-only columns for the offset
// of each line and the bytes as ASCII. Put it into a
// HorizontalScrollView, because lines must not wrap to keep the
// columns aligned.
class HexEditorView(context: Context, attrs: AttributeSet? = null) :
	LinearLayout(context, attrs) {
	// Invoked with the new bytes when the user changed them, but only
	// if there's a whole number of bytes.
	var onBytesChanged: ((ByteArray) -> Unit)? = null

	val hexView: EditText = EditText(context)

	// False while the last byte has only one digit. The bytes are then
	// still the ones before that edit.
	val isComplete: Boolean
		get() = lastDigits.length % 2 == 0
	private val offsetView = TextView(context)
	private val asciiView = TextView(context)
	private var updating = false
	private var lastDigits = ""

	init {
		orientation = HORIZONTAL
		val gap = (12 * resources.displayMetrics.density).toInt()
		listOf(offsetView, hexView, asciiView).forEach {
			it.typeface = Typeface.MONOSPACE
			it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
			it.includeFontPadding = false
			it.setPadding(0, 0, 0, 0)
			it.gravity = Gravity.TOP or Gravity.START
			// Lines without letters would go from right to left in RTL.
			it.textDirection = TEXT_DIRECTION_LTR
		}
		offsetView.alpha = .6f
		asciiView.alpha = .6f
		offsetView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
		asciiView.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
		hexView.apply {
			// No underline to keep the lines aligned with the columns.
			background = null
			// A visible password keeps keyboards from suggesting and
			// composing words, which would fight with the formatting.
			inputType = InputType.TYPE_CLASS_TEXT or
					InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD or
					InputType.TYPE_TEXT_FLAG_MULTI_LINE or
					InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
					InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
			setHorizontallyScrolling(true)
			filters = arrayOf(hexInputFilter)
			// Without an underline, an empty field would be invisible.
			hint = context.getString(R.string.hex_hint)
			contentDescription = context.getString(R.string.section_hex_dump)
			addTextChangedListener(object : TextWatcher {
				override fun afterTextChanged(s: Editable?) {
					if (!updating) {
						onUserEdit()
					}
				}

				override fun beforeTextChanged(
					s: CharSequence?,
					start: Int,
					count: Int,
					after: Int
				) = Unit

				override fun onTextChanged(
					s: CharSequence?,
					start: Int,
					before: Int,
					count: Int
				) = Unit
			})
		}
		addView(
			offsetView,
			LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
				marginEnd = gap
			})
		addView(hexView, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
		addView(
			asciiView,
			LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
				marginStart = gap
			})
		updateColumns("")
	}

	// Show the given bytes without notifying onBytesChanged.
	fun setBytes(bytes: ByteArray) {
		val digits = bytes.toHexDigits()
		if (digits == hexDigitsOf(hexView.text)) {
			return
		}
		updating = true
		hexView.setText(formatHexDigits(digits))
		updating = false
		lastDigits = digits
		hexView.error = null
		updateColumns(digits)
	}

	private fun onUserEdit() {
		val text = hexView.text
		val cursor = hexView.selectionEnd.coerceAtLeast(0)
		var digitsBeforeCursor = hexDigitsOf(text.subSequence(0, cursor)).length
		var digits = hexDigitsOf(text)
		// Deleting just a separator removes the digit before it instead,
		// or the separator would come right back.
		if (digits == lastDigits &&
			text.length < formatHexDigits(digits).length &&
			digitsBeforeCursor > 0
		) {
			digits = digits.removeRange(digitsBeforeCursor - 1, digitsBeforeCursor)
			--digitsBeforeCursor
		}
		lastDigits = digits
		val formatted = formatHexDigits(digits)
		// Don't replace the text while a keyboard is still composing.
		val composing = BaseInputConnection.getComposingSpanStart(text) > -1
		if (!composing && formatted != text.toString()) {
			updating = true
			hexView.setText(formatted)
			hexView.setSelection(
				cursorPositionAfterDigits(digitsBeforeCursor).coerceAtMost(formatted.length)
			)
			updating = false
		}
		updateColumns(digits)
		if (digits.length % 2 != 0) {
			hexView.error = context.getString(R.string.error_incomplete_byte)
			return
		}
		hexView.error = null
		onBytesChanged?.invoke(digits.hexDigitsToBytes())
	}

	private fun updateColumns(digits: String) {
		offsetView.text = hexOffsets(digits.length)
		asciiView.text = hexAscii(digits)
	}
}

private const val BYTES_PER_LINE = 8
private const val DIGITS_PER_LINE = BYTES_PER_LINE * 2

// "XX " for each byte but the last, plus the line feed.
private const val CHARS_PER_LINE = BYTES_PER_LINE * 3

// Keep hex digits and white space only, in upper case.
private val hexInputFilter = InputFilter { source, start, end, _, _, _ ->
	val filtered = StringBuilder()
	for (i in start until end) {
		val c = source[i]
		when {
			c.isHexDigit() -> filtered.append(c.uppercaseChar())
			c == ' ' || c == '\n' -> filtered.append(c)
		}
	}
	if (filtered.length == end - start &&
		source.subSequence(start, end).toString() == filtered.toString()
	) {
		null
	} else {
		filtered
	}
}

private fun Char.isHexDigit() = this in '0'..'9' ||
		this in 'a'..'f' ||
		this in 'A'..'F'

internal fun hexDigitsOf(text: CharSequence): String = buildString {
	for (c in text) {
		if (c.isHexDigit()) {
			append(c.uppercaseChar())
		}
	}
}

fun ByteArray.toHexDigits(): String = joinToString("") {
	String.format(Locale.US, "%02X", it.toInt() and 0xff)
}

internal fun String.hexDigitsToBytes(): ByteArray = ByteArray(length / 2) {
	substring(it * 2, it * 2 + 2).toInt(16).toByte()
}

// Pairs of digits separated by spaces, eight pairs per line.
fun formatHexDigits(digits: String): String = buildString {
	digits.forEachIndexed { i, c ->
		if (i > 0) {
			when {
				i % DIGITS_PER_LINE == 0 -> append('\n')
				i % 2 == 0 -> append(' ')
			}
		}
		append(c)
	}
}

// Position in the formatted text right after the given number of digits.
internal fun cursorPositionAfterDigits(count: Int): Int {
	if (count < 1) {
		return 0
	}
	val last = count - 1
	val line = last / DIGITS_PER_LINE
	val inLine = last % DIGITS_PER_LINE
	return line * CHARS_PER_LINE + (inLine / 2) * 3 + inLine % 2 + 1
}

internal fun hexOffsets(digitCount: Int): String {
	val lines = maxOf(1, (digitCount + DIGITS_PER_LINE - 1) / DIGITS_PER_LINE)
	return (0 until lines).joinToString("\n") {
		String.format(Locale.US, "%04X", it * BYTES_PER_LINE)
	}
}

// Printable ASCII, and a dot for everything else.
internal fun hexAscii(digits: String): String = buildString {
	var i = 0
	while (i + 1 < digits.length) {
		val byteIndex = i / 2
		if (byteIndex > 0 && byteIndex % BYTES_PER_LINE == 0) {
			append('\n')
		}
		val b = digits.substring(i, i + 2).toInt(16)
		append(if (b in 32..126) b.toChar() else '.')
		i += 2
	}
}
