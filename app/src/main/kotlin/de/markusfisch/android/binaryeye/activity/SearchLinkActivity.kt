package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.search.SearchTarget
import de.markusfisch.android.binaryeye.search.saveSearchTargets
import de.markusfisch.android.binaryeye.search.searchTargets
import de.markusfisch.android.binaryeye.view.hideWhileKeyboardIsOpen
import de.markusfisch.android.binaryeye.view.setGroupBackground
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets

class SearchLinkActivity : AbstractBaseActivity() {
	private lateinit var nameView: EditText
	private lateinit var urlView: EditText
	private lateinit var productsOnlyView: CompoundButton
	private lateinit var exampleCard: View
	private lateinit var exampleView: TextView

	private var target: SearchTarget? = null

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_search_link)
		setTitle(R.string.search_link)

		nameView = findViewById(R.id.name)
		urlView = findViewById(R.id.url)
		productsOnlyView = findViewById(R.id.products_only)
		exampleCard = findViewById(R.id.example_card)
		exampleView = findViewById(R.id.example)

		listOf(findViewById(R.id.products_only_card), exampleCard).forEach {
			it.setGroupBackground(first = true, last = true)
		}

		val id = intent.getStringExtra(TARGET_ID)
		target = searchTargets().find { it.id == id }
		if (state == null) {
			target?.let {
				nameView.setText(it.name)
				urlView.setText(it.url)
				productsOnlyView.isChecked = it.productsOnly
			}
		}

		urlView.doAfterTextChanged { updateExample() }
		productsOnlyView.setOnCheckedChangeListener { _, _ -> updateExample() }
		updateExample()

		findViewById<View>(R.id.remove_link).apply {
			isVisible = target != null
			setOnClickListener { askToRemove() }
		}
		findViewById<View>(R.id.save_link).setOnClickListener { save() }

		val actions = findViewById<View>(R.id.link_actions)
		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(
			bottom = false,
			onInsets = actions::hideWhileKeyboardIsOpen
		)
		findViewById<View>(R.id.scroll_view).setPaddingFromWindowInsets()
	}

	private fun createLink() = SearchTarget.link(
		nameView.text.toString().trim(),
		urlView.text.toString().trim().completeUrl(),
		productsOnlyView.isChecked
	)

	private fun updateExample() {
		val link = createLink()
		exampleCard.isVisible = link.url.isNotEmpty()
		exampleView.text = link.urlFor(
			if (link.productsOnly) {
				EXAMPLE_GTIN
			} else {
				getString(R.string.search_link_example_content)
			}
		)
	}

	private fun save() {
		val link = createLink()
		if (link.url.isEmpty()) {
			urlView.error = getString(R.string.search_link_required)
			return
		}
		val targets = searchTargets()
		val old = target
		saveSearchTargets(
			when {
				old != null -> targets.map {
					if (it.id == old.id) {
						link.copy(id = old.id, enabled = it.enabled)
					} else {
						it
					}
				}
				// Below the databases, but above the search engines.
				link.productsOnly -> targets + link
				else -> listOf(link) + targets
			}
		)
		finish()
	}

	private fun askToRemove() {
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.search_link_remove)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				saveSearchTargets(
					searchTargets().filterNot { it.id == target?.id }
				)
				finish()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}

	companion object {
		private const val TARGET_ID = "target_id"
		private const val EXAMPLE_GTIN = "4006381333931"

		fun newIntent(context: Context, targetId: String? = null) =
			Intent(context, SearchLinkActivity::class.java).apply {
				putExtra(TARGET_ID, targetId)
			}
	}
}

// A number after the colon is a port.
private val schemeRegex = """^[a-zA-Z][a-zA-Z0-9+.-]*:(?!\d).*""".toRegex()

private fun String.completeUrl() = if (isEmpty() || matches(schemeRegex)) {
	this
} else {
	"https://$this"
}
