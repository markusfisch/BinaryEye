package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.Spinner
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.CardListAdapter
import de.markusfisch.android.binaryeye.adapter.CardRow
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.setupFormatSpinner
import de.markusfisch.android.binaryeye.app.FormAction
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.showFormSheet
import de.markusfisch.android.binaryeye.automation.AutomatedAction
import de.markusfisch.android.binaryeye.text.toRegexOrNull

class AutomatedActionsActivity : AbstractListActivity() {
	private val actions = ArrayList<AutomatedAction>()

	private lateinit var adapter: CardListAdapter<AutomatedAction>

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setListContentView(R.string.automated_actions)

		actions.addAll(prefs.automatedActions)

		adapter = CardListAdapter(
			this,
			actions,
			rowFor = ::rowFor,
			bind = ::bindSwitch
		)
		setList(
			adapter,
			getString(R.string.hint_edit_remove),
			R.string.automated_actions_empty
		)
		listView.setOnItemClickListener { _, _, position, _ ->
			editAction(position)
		}
		listView.setOnItemLongClickListener { _, _, position, _ ->
			confirmRemoveAction(position)
			true
		}
		setListAction(
			R.string.automated_action_add,
			R.drawable.ic_action_create
		) {
			editAction(null)
		}
	}

	private fun rowFor(action: AutomatedAction) = CardRow(
		when (action.type) {
			AutomatedAction.Type.Intent -> R.drawable.ic_action_open
			AutomatedAction.Type.CustomIntent -> R.drawable.ic_action_forward
		},
		action.pattern,
		action.describe().let { description ->
			action.format?.let { format ->
				getString(
					R.string.automated_action_list_format,
					description,
					format.prettifyFormatName()
				)
			} ?: description
		}
	)

	private fun AutomatedAction.describe() = when (type) {
		AutomatedAction.Type.Intent -> if (!urlTemplate.isNullOrEmpty()) {
			getString(R.string.automated_action_list_intent, urlTemplate)
		} else {
			getString(R.string.automated_action_list_intent_empty)
		}

		AutomatedAction.Type.CustomIntent -> if (!intentUriTemplate.isNullOrEmpty()) {
			getString(R.string.automated_action_list_custom_intent, intentUriTemplate)
		} else {
			getString(R.string.automated_action_list_custom_intent_empty)
		}
	}

	private fun bindSwitch(view: View, action: AutomatedAction) {
		view.findViewById<MaterialSwitch>(R.id.enabled).apply {
			// Rows are recycled.
			setOnCheckedChangeListener(null)
			isVisible = true
			isChecked = action.enabled
			contentDescription = getString(R.string.automated_action_enabled)
			setOnCheckedChangeListener { _, isChecked ->
				actions[actions.indexOfFirst { it === action }] =
					action.copy(enabled = isChecked)
				updateActions()
			}
		}
	}

	private fun updateActions() {
		prefs.setAutomatedActions(actions)
		adapter.notifyDataSetChanged()
	}

	private fun editAction(position: Int?) {
		val action = position?.let { actions[it] }
		showFormSheet(
			if (action == null) {
				R.string.automated_action_add
			} else {
				R.string.automated_action_edit
			},
			R.layout.dialog_automated_action,
			FormAction.SAVE
		) { view ->
			val enabledView = view.findViewById<CompoundButton>(R.id.action_enabled)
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
			val values = setupFormatSpinner(formatView)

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

			return@showFormSheet {
				addOrUpdateAction(
					position,
					regexView,
					formatView,
					values,
					urlView,
					typeGroup,
					intentUriView,
					enabledView.isChecked
				)
			}
		}
	}

	private fun addOrUpdateAction(
		position: Int?,
		regexView: EditText,
		formatView: Spinner,
		values: List<String>,
		urlView: EditText,
		typeGroup: RadioGroup,
		intentUriView: EditText,
		enabled: Boolean
	): Boolean {
		val pattern = regexView.text.toString().trim()
		if (pattern.isEmpty()) {
			regexView.error = getString(R.string.automated_action_regex_required)
			return false
		}
		if (pattern.toRegexOrNull() == null) {
			regexView.error = getString(R.string.automated_action_regex_invalid)
			return false
		}
		val isIntent = typeGroup.checkedRadioButtonId == R.id.action_type_intent
		val format = formatView.selectedItemPosition.let {
			values[it].ifEmpty { null }
		}
		val newAction = if (isIntent) {
			val urlTemplate = urlView.text.toString().trim()
			if (urlTemplate.isEmpty()) {
				urlView.error = getString(R.string.automated_action_url_required)
				return false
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
				return false
			}
			if (!intentUriTemplate.startsWith(
					"intent:",
					ignoreCase = true
				)
			) {
				intentUriView.error = getString(
					R.string.automated_action_intent_uri_invalid
				)
				return false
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
		updateActions()
		return true
	}

	private fun confirmRemoveAction(position: Int) {
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.automated_action_remove_confirm)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				actions.removeAt(position)
				updateActions()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}
}
