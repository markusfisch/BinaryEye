package de.markusfisch.android.binaryeye.widget

import android.annotation.SuppressLint
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.addAction

private const val INFO_MAX_LINES = 8

// The label is the ID of the view too, so Android can restore its state.
@SuppressLint("ResourceType")
fun ViewGroup.addTextField(
	@StringRes labelResId: Int,
	type: Int,
	value: String = ""
): EditText = EditText(context).apply {
	id = labelResId
	background = null
	setPadding(0, 0, 0, 0)
	inputType = type
	isSingleLine = true
	setText(value)
	this@addTextField.addField(labelResId, this)
}

@SuppressLint("ResourceType")
fun ViewGroup.addChoiceField(
	@StringRes labelResId: Int,
	entries: List<String>,
	onSelect: (Int) -> Unit = {}
): Spinner = Spinner(context).apply {
	id = labelResId
	adapter = fieldAdapter(context, entries)
	onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
		override fun onItemSelected(
			parent: AdapterView<*>?,
			view: View?,
			position: Int,
			id: Long
		) = onSelect(position)

		override fun onNothingSelected(parent: AdapterView<*>?) = Unit
	}
	this@addChoiceField.addField(labelResId, this)
}

fun fieldAdapter(context: Context, entries: List<String>) = ArrayAdapter(
	context,
	R.layout.spinner_field,
	entries
).apply {
	setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
}

private fun ViewGroup.addField(@StringRes labelResId: Int, input: View) {
	val field = LayoutInflater.from(context)
		.inflate(R.layout.field, this, false) as ViewGroup
	field.findViewById<TextView>(R.id.label).apply {
		setText(labelResId)
		labelFor = input.id
	}
	field.addView(input)
	addView(field)
}

fun ViewGroup.addHint(text: CharSequence) = addView(
	TextView(context).apply {
		TextViewCompat.setTextAppearance(this, R.style.SecondaryText)
		val padding = resources.getDimensionPixelSize(R.dimen.group_margin)
		setPadding(padding / 4, padding / 2, padding / 4, padding)
		this.text = text
	}
)

// Something to read, not to tap.
fun ViewGroup.addInfo(@StringRes titleResId: Int, value: String): View =
	addAction(context.getString(titleResId), null, value) {}.apply {
		isClickable = false
		findViewById<View>(R.id.icon).isVisible = false
		findViewById<TextView>(R.id.summary).apply {
			maxLines = INFO_MAX_LINES
			setTextIsSelectable(true)
		}
	}

fun ViewGroup.addSwitch(
	title: String,
	summary: String,
	checked: Boolean,
	onChange: (Boolean) -> Unit
): View {
	var switch: MaterialSwitch? = null
	val row = addAction(title, null, summary) { switch?.toggle() }
	row.findViewById<View>(R.id.icon).isVisible = false
	row.findViewById<TextView>(R.id.summary).maxLines = INFO_MAX_LINES
	switch = row.findViewById<MaterialSwitch>(R.id.checked).apply {
		isVisible = true
		isChecked = checked
		setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
	}
	return row
}
