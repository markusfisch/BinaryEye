package de.markusfisch.android.binaryeye.widget

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.content.ContentTemplate
import de.markusfisch.android.binaryeye.content.FieldKind
import de.markusfisch.android.binaryeye.content.TemplateField
import de.markusfisch.android.binaryeye.content.TemplateResult
import de.markusfisch.android.binaryeye.content.readLocationForForm
import java.util.Calendar

class TemplateForm(
	private val container: ViewGroup,
	val template: ContentTemplate,
	savedValues: Bundle? = null
) {
	private val context: Context = container.context
	private val values = mutableMapOf<String, String>()
	private val rows = mutableMapOf<String, View>()
	private val inputs = mutableMapOf<String, View>()
	private val dateViews = mutableMapOf<String, TextView>()
	private val timeViews = mutableMapOf<String, TextView>()

	init {
		container.removeAllViews()
		val now = System.currentTimeMillis()
		for (field in template.fields) {
			val saved = savedValues?.getString(field.key)
			values[field.key] = saved ?: field.initialValue?.invoke(now) ?: ""
		}
		for (field in template.fields) {
			addField(field)
		}
		updateVisibility()
	}

	fun values(): Map<String, String> = values.filterKeys { key ->
		template.fields.find { it.key == key }?.visibleIf?.invoke(values) != false
	}

	fun build(): TemplateResult = template.validateAndBuild(values())

	fun saveTo(bundle: Bundle) {
		for ((key, value) in values) {
			bundle.putString(key, value)
		}
	}

	fun showError(invalid: TemplateResult.Invalid) {
		val message = context.getString(invalid.messageResId)
		val input = inputs[invalid.key]
		if (input is EditText) {
			input.requestFocus()
			input.error = message
		} else {
			val label = template.fields.find {
				it.key == invalid.key
			}?.let { context.getString(it.labelResId) }
			context.toast(if (label != null) "$label: $message" else message)
		}
	}

	private fun addField(field: TemplateField) {
		val row = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
		}
		val input = when (field.kind) {
			FieldKind.CHECK -> createCheckBox(field)
			else -> {
				row.addView(createLabel(field))
				when (field.kind) {
					FieldKind.CHOICE -> createSpinner(field)
					FieldKind.DATE_TIME -> createDateTime(field)
					else -> createEditText(field)
				}
			}
		}
		row.addView(input)
		container.addView(
			row,
			LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT
			).apply {
				bottomMargin = context.dp(16)
			}
		)
		rows[field.key] = row
	}

	private fun createLabel(field: TemplateField) = TextView(context).apply {
		setText(field.labelResId)
		layoutParams = LinearLayout.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.WRAP_CONTENT
		).apply {
			bottomMargin = context.dp(8)
		}
	}

	private fun createEditText(field: TemplateField) = EditText(context).apply {
		isSaveEnabled = false
		if (field.kind == FieldKind.MULTILINE) {
			inputType = InputType.TYPE_CLASS_TEXT or
					InputType.TYPE_TEXT_FLAG_MULTI_LINE or
					InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
			gravity = Gravity.START or Gravity.TOP
			minLines = 2
		} else {
			inputType = field.inputType
			isSingleLine = true
		}
		if (template == ContentTemplate.LOCATION) {
			filters += createLocationFilter()
		}
		if (!field.required) {
			setHint(R.string.optional_field)
		}
		setText(values[field.key])
		doAfterTextChanged {
			values[field.key] = it?.toString() ?: ""
			error = null
		}
		inputs[field.key] = this
	}

	// Spread pasted coordinates over both fields. This needs to be a filter
	// because the filter of the number input would garble them before any
	// text watcher is called.
	private fun createLocationFilter() = InputFilter { source, start, end, _, _, _ ->
		val location = readLocationForForm(
			source.subSequence(start, end).toString()
		) ?: return@InputFilter null
		container.post {
			for ((key, value) in location) {
				(inputs[key] as? EditText)?.apply {
					setText(value)
					setSelection(text.length)
				}
			}
		}
		""
	}

	private fun createCheckBox(field: TemplateField) = CheckBox(context).apply {
		isSaveEnabled = false
		setText(field.labelResId)
		isChecked = values[field.key] == "true"
		setOnCheckedChangeListener { _, isChecked ->
			values[field.key] = isChecked.toString()
			updateVisibility()
		}
		inputs[field.key] = this
	}

	private fun createSpinner(field: TemplateField) = Spinner(context).apply {
		isSaveEnabled = false
		adapter = ArrayAdapter(
			context,
			android.R.layout.simple_spinner_item,
			field.choices.map { context.getString(it) }
		).apply {
			setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
		}
		val selection = values[field.key]?.toIntOrNull() ?: 0
		values[field.key] = selection.toString()
		setSelection(selection)
		onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(
				parent: AdapterView<*>?,
				view: View?,
				position: Int,
				id: Long
			) {
				values[field.key] = position.toString()
				updateVisibility()
			}

			override fun onNothingSelected(parent: AdapterView<*>?) {}
		}
		inputs[field.key] = this
	}

	private fun createDateTime(field: TemplateField) = LinearLayout(context).apply {
		orientation = LinearLayout.HORIZONTAL
		val dateView = createPickerView()
		val timeView = createPickerView()
		addView(dateView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
		addView(timeView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
		dateView.setOnClickListener {
			val calendar = field.calendar()
			DatePickerDialog(
				context,
				{ _, year, month, day ->
					calendar.set(year, month, day)
					setDateTime(field, calendar.timeInMillis)
				},
				calendar.get(Calendar.YEAR),
				calendar.get(Calendar.MONTH),
				calendar.get(Calendar.DAY_OF_MONTH)
			).show()
		}
		timeView.setOnClickListener {
			val calendar = field.calendar()
			TimePickerDialog(
				context,
				{ _, hour, minute ->
					calendar.set(Calendar.HOUR_OF_DAY, hour)
					calendar.set(Calendar.MINUTE, minute)
					setDateTime(field, calendar.timeInMillis)
				},
				calendar.get(Calendar.HOUR_OF_DAY),
				calendar.get(Calendar.MINUTE),
				DateFormat.is24HourFormat(context)
			).show()
		}
		dateViews[field.key] = dateView
		timeViews[field.key] = timeView
		inputs[field.key] = this
		showDateTime(field.key)
	}

	private fun showDateTime(key: String) {
		val time = values[key]?.toLongOrNull() ?: return
		dateViews[key]?.text = DateFormat.getDateFormat(context).format(time)
		timeViews[key]?.text = DateFormat.getTimeFormat(context).format(time)
	}

	// Keep the duration if the start is moved, like calendar apps do.
	private fun setDateTime(field: TemplateField, time: Long) {
		val previous = values[field.key]?.toLongOrNull()
		values[field.key] = time.toString()
		showDateTime(field.key)
		val index = template.fields.indexOf(field)
		val next = template.fields.getOrNull(index + 1) ?: return
		if (previous == null || next.kind != FieldKind.DATE_TIME) {
			return
		}
		val nextTime = values[next.key]?.toLongOrNull() ?: return
		values[next.key] = (nextTime + time - previous).toString()
		showDateTime(next.key)
	}

	private fun createPickerView() = TextView(
		context,
		null,
		android.R.attr.spinnerStyle
	).apply {
		isSaveEnabled = false
	}

	private fun TemplateField.calendar(): Calendar = Calendar.getInstance().apply {
		values[key]?.toLongOrNull()?.let { timeInMillis = it }
		set(Calendar.SECOND, 0)
		set(Calendar.MILLISECOND, 0)
	}

	private fun updateVisibility() {
		for (field in template.fields) {
			val visible = field.visibleIf?.invoke(values) != false
			rows[field.key]?.visibility = if (visible) View.VISIBLE else View.GONE
			val dateOnly = field.dateOnlyIf?.invoke(values) == true
			timeViews[field.key]?.visibility = if (dateOnly) View.INVISIBLE else View.VISIBLE
		}
	}
}

private fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
