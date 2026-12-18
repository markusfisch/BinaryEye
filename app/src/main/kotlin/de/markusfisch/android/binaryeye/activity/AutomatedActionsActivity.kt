package de.markusfisch.android.binaryeye.activity

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ListView
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.automation.AutomatedAction
import de.markusfisch.android.binaryeye.text.toRegexOrNull
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.systemBarListViewScrollListener

class AutomatedActionsActivity : AbstractBaseActivity() {
	private val actions = ArrayList<AutomatedAction>()

	private lateinit var adapter: ActionsAdapter

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_automated_actions)
		setTitle(R.string.automated_actions)

		actions.clear()
		actions.addAll(prefs.automatedActions)

		val listView = findViewById<ListView>(R.id.actions)
		listView.emptyView = findViewById(R.id.no_actions)
		adapter = ActionsAdapter(this, actions)
		listView.adapter = adapter
		listView.setOnScrollListener(systemBarListViewScrollListener)
		listView.setOnItemClickListener { _, _, position, _ ->
			editAction(position)
		}
		listView.setOnItemLongClickListener { _, _, position, _ ->
			confirmRemoveAction(position)
			true
		}

		findViewById<View>(R.id.add).setOnClickListener {
			editAction(null)
		}

		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		listView.setPaddingFromWindowInsets()
	}

	private fun editAction(position: Int?) {
		val action = position?.let { actions[it] }
		val view = layoutInflater.inflate(
			R.layout.dialog_automated_action,
			null
		)
		val enabledView = view.findViewById<CheckBox>(R.id.action_enabled)
		enabledView.isChecked = action?.enabled ?: true
		val regexView = view.findViewById<EditText>(R.id.regex)
		val formatView = view.findViewById<Spinner>(R.id.format)
		val urlView = view.findViewById<EditText>(R.id.url_template)
		val typeGroup = view.findViewById<RadioGroup>(R.id.action_type)
		val urlSection = view.findViewById<View>(R.id.url_section)
		val intentSection = view.findViewById<View>(R.id.intent_section)
		val intentUriView = view.findViewById<EditText>(
			R.id.intent_uri_template
		)
		val names = resources.getStringArray(
			R.array.barcode_formats_names
		).toMutableList().apply {
			add(0, getString(R.string.all_formats))
		}
		val values = resources.getStringArray(
			R.array.barcode_formats_values
		).toMutableList().apply {
			add(0, "")
		}
		formatView.adapter = ArrayAdapter(
			this,
			android.R.layout.simple_spinner_item,
			names
		).apply {
			setDropDownViewResource(
				android.R.layout.simple_spinner_dropdown_item
			)
		}

		if (action != null) {
			regexView.setText(action.pattern)
			formatView.setSelection(
				values.indexOf(action.format ?: "").coerceAtLeast(0)
			)
			when (action.type) {
				AutomatedAction.Type.Intent -> {
					urlView.setText(action.urlTemplate ?: "")
				}

				AutomatedAction.Type.CustomIntent -> {
					intentUriView.setText(action.intentUriTemplate ?: "")
				}
			}
		} else {
			formatView.setSelection(0)
		}

		fun updateTypeSections(checkedId: Int) {
			val isIntent = checkedId == R.id.action_type_intent
			urlSection.visibility = if (isIntent) View.VISIBLE else View.GONE
			intentSection.visibility = if (isIntent) View.GONE else View.VISIBLE
		}

		typeGroup.setOnCheckedChangeListener { _, checkedId ->
			updateTypeSections(checkedId)
		}
		val initialTypeId = if (
			action?.type == AutomatedAction.Type.CustomIntent
		) {
			R.id.action_type_custom_intent
		} else {
			R.id.action_type_intent
		}
		typeGroup.check(initialTypeId)
		updateTypeSections(initialTypeId)

		val dialog = MaterialAlertDialogBuilder(this)
			.setTitle(
				if (action == null) {
					R.string.automated_action_add
				} else {
					R.string.automated_action_edit
				}
			)
			.setView(view)
			.setPositiveButton(android.R.string.ok, null)
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.create()

		dialog.setOnShowListener {
			dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
				addOrUpdateAction(
					position,
					regexView,
					formatView,
					values,
					urlView,
					typeGroup,
					intentUriView,
					enabledView.isChecked,
					dialog
				)
			}
		}

		dialog.show()
	}

	private fun addOrUpdateAction(
		position: Int?,
		regexView: EditText,
		formatView: Spinner,
		values: List<String>,
		urlView: EditText,
		typeGroup: RadioGroup,
		intentUriView: EditText,
		enabled: Boolean,
		dialog: Dialog,
	) {
		val pattern = regexView.text.toString().trim()
		if (pattern.isEmpty()) {
			regexView.error = getString(R.string.automated_action_regex_required)
			return
		}
		if (pattern.toRegexOrNull() == null) {
			regexView.error = getString(R.string.automated_action_regex_invalid)
			return
		}
		val isIntent = typeGroup.checkedRadioButtonId == R.id.action_type_intent
		val format = formatView.selectedItemPosition.let {
			values[it].ifEmpty { null }
		}
		val newAction = if (isIntent) {
			val urlTemplate = urlView.text.toString().trim()
			if (urlTemplate.isEmpty()) {
				urlView.error = getString(R.string.automated_action_url_required)
				return
			}
			AutomatedAction(
				pattern = pattern,
				type = AutomatedAction.Type.Intent,
				format = format,
				urlTemplate = urlTemplate,
				enabled = enabled
			)
		} else {
			val intentUriTemplate = intentUriView.text.toString().trim()
			if (intentUriTemplate.isEmpty()) {
				intentUriView.error = getString(
					R.string.automated_action_intent_uri_required
				)
				return
			}
			if (!intentUriTemplate.startsWith(
					"intent:",
					ignoreCase = true
				)
			) {
				intentUriView.error = getString(
					R.string.automated_action_intent_uri_invalid
				)
				return
			}
			AutomatedAction(
				pattern = pattern,
				type = AutomatedAction.Type.CustomIntent,
				format = format,
				intentUriTemplate = intentUriTemplate,
				enabled = enabled
			)
		}
		if (position == null) {
			actions.add(newAction)
		} else {
			actions[position] = newAction
		}
		prefs.setAutomatedActions(actions)
		adapter.notifyDataSetChanged()
		dialog.dismiss()
	}

	private fun confirmRemoveAction(position: Int) {
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.automated_action_remove_confirm)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				actions.removeAt(position)
				prefs.setAutomatedActions(actions)
				adapter.notifyDataSetChanged()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}

	private class ActionsAdapter(
		context: Context,
		private val items: List<AutomatedAction>
	) : ArrayAdapter<AutomatedAction>(
		context,
		android.R.layout.simple_list_item_2,
		android.R.id.text1,
		items
	) {
		override fun getView(
			position: Int,
			convertView: View?,
			parent: ViewGroup
		): View {
			val view = super.getView(position, convertView, parent)
			val action = items[position]
			getViewHolder(view).apply {
				title.text = if (action.enabled) {
					action.pattern
				} else {
					context.getString(R.string.automated_action_disabled, action.pattern)
				}
				subtitle.text = when (action.type) {
					AutomatedAction.Type.Intent -> if (!action.urlTemplate.isNullOrEmpty()) {
						context.getString(
							R.string.automated_action_list_intent,
							action.urlTemplate
						)
					} else {
						context.getString(R.string.automated_action_list_intent_empty)
					}

					AutomatedAction.Type.CustomIntent ->
						if (!action.intentUriTemplate.isNullOrEmpty()) {
							context.getString(
								R.string.automated_action_list_custom_intent,
								action.intentUriTemplate
							)
						} else {
							context.getString(
								R.string.automated_action_list_custom_intent_empty
							)
						}
				}
				action.format?.let { format ->
					subtitle.text = context.getString(
						R.string.automated_action_list_format,
						subtitle.text,
						format.prettifyFormatName()
					)
				}
			}
			return view
		}

		private fun getViewHolder(
			view: View
		): ViewHolder = view.tag as ViewHolder? ?: ViewHolder(
			view.findViewById(android.R.id.text1),
			view.findViewById(android.R.id.text2),
		).also {
			view.tag = it
		}

		private data class ViewHolder(
			val title: TextView,
			val subtitle: TextView,
		)
	}
}
