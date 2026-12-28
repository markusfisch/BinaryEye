package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.widget.EditText
import android.widget.Spinner
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.CardListAdapter
import de.markusfisch.android.binaryeye.adapter.CardRow
import de.markusfisch.android.binaryeye.adapter.prettifyFormatName
import de.markusfisch.android.binaryeye.adapter.setupFormatSpinner
import de.markusfisch.android.binaryeye.app.FormAction
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.showFormSheet
import de.markusfisch.android.binaryeye.preference.IgnoreCode
import de.markusfisch.android.binaryeye.widget.toast

class IgnoreCodesActivity : AbstractListActivity() {
	private val patterns = ArrayList<IgnoreCode>()

	private lateinit var adapter: CardListAdapter<IgnoreCode>

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setListContentView(R.string.ignore_codes)

		patterns.addAll(prefs.ignoreCodes)

		adapter = CardListAdapter(this, patterns, rowFor = {
			CardRow(
				R.drawable.ic_section_hex,
				it.pattern,
				it.format?.prettifyFormatName() ?: getString(R.string.all_formats)
			)
		})
		setList(
			adapter,
			listOf(
				R.string.hint_ignore_codes,
				R.string.hint_edit_remove
			).joinToString(" ", transform = ::getString),
			R.string.ignore_codes_empty
		)
		listView.setOnItemClickListener { _, _, position, _ ->
			editPattern(position)
		}
		listView.setOnItemLongClickListener { _, _, position, _ ->
			confirmRemovePattern(position)
			true
		}
		setListAction(
			R.string.ignore_code_add,
			R.drawable.ic_action_create
		) {
			editPattern(null)
		}
	}

	private fun editPattern(position: Int?) {
		val pattern = position?.let { patterns[it] }
		showFormSheet(
			if (pattern == null) {
				R.string.ignore_code_add
			} else {
				R.string.ignore_code_edit
			},
			R.layout.dialog_ignore_code,
			FormAction.SAVE
		) { view ->
			val regexView = view.findViewById<EditText>(R.id.regex)
			val formatView = view.findViewById<Spinner>(R.id.format)
			val values = setupFormatSpinner(formatView)
			if (pattern != null) {
				regexView.setText(pattern.pattern)
				regexView.setSelection(pattern.pattern.length)
				formatView.setSelection(
					values.indexOf(pattern.format ?: "").coerceAtLeast(0)
				)
			}
			return@showFormSheet {
				addOrUpdatePattern(position, regexView, formatView, values)
			}
		}
	}

	private fun addOrUpdatePattern(
		position: Int?,
		regexView: EditText,
		formatView: Spinner,
		values: List<String>
	): Boolean {
		val pattern = regexView.text.toString().trim()
		if (pattern.isEmpty()) {
			regexView.error = getString(R.string.ignore_code_regex_required)
			return false
		}
		try {
			Regex(pattern)
		} catch (e: Exception) {
			val message = e.message ?: getString(
				R.string.ignore_code_regex_invalid
			)
			regexView.error = message
			toast(message)
			return false
		}
		val item = IgnoreCode(
			pattern = pattern,
			format = values[formatView.selectedItemPosition].ifEmpty { null }
		)
		if (position == null) {
			patterns.add(item)
		} else {
			patterns[position] = item
		}
		prefs.setIgnoreCodes(patterns)
		adapter.notifyDataSetChanged()
		return true
	}

	private fun confirmRemovePattern(position: Int) {
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.ignore_code_remove_confirm)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				patterns.removeAt(position)
				prefs.setIgnoreCodes(patterns)
				adapter.notifyDataSetChanged()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}
}
