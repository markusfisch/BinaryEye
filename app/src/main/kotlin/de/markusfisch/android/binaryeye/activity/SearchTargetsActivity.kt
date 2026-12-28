package de.markusfisch.android.binaryeye.activity

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.search.SearchKind
import de.markusfisch.android.binaryeye.search.SearchTarget
import de.markusfisch.android.binaryeye.search.findDefault
import de.markusfisch.android.binaryeye.search.saveSearchTargets
import de.markusfisch.android.binaryeye.search.searchTargets
import de.markusfisch.android.binaryeye.view.GroupDecoration
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.systemBarRecyclerViewScrollListener

// Where contents can be looked up, and what the main button uses.
class SearchTargetsActivity : AbstractBaseActivity() {
	private sealed class Item {
		class Headline(@StringRes val titleResId: Int) : Item()
		class Default(val forProducts: Boolean) : Item()
		class Target(val target: SearchTarget) : Item()
	}

	private val adapter = Adapter()
	private val touchHelper = ItemTouchHelper(DragCallback())

	private var items = listOf<Item>()

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_search_targets)
		setTitle(R.string.search_targets)

		findViewById<RecyclerView>(R.id.list).apply {
			layoutManager = LinearLayoutManager(context)
			adapter = this@SearchTargetsActivity.adapter
			addItemDecoration(GroupDecoration(context, ::groupsOfItems))
			addOnScrollListener(systemBarRecyclerViewScrollListener)
			touchHelper.attachToRecyclerView(this)
			setPaddingFromWindowInsets()
		}
		findViewById<View>(R.id.inset_layout)
			.setPaddingFromWindowInsets(bottom = false)
		findViewById<View>(R.id.list_action).setOnClickListener {
			startActivity(SearchLinkActivity.newIntent(this))
		}
	}

	override fun onResume() {
		super.onResume()
		// Links are edited on their own screen.
		updateItems()
	}

	@SuppressLint("NotifyDataSetChanged")
	private fun updateItems() {
		val (forProducts, forAll) = searchTargets().partition { it.productsOnly }
		items = listOf(
			Item.Headline(R.string.search_default),
			Item.Default(forProducts = true),
			Item.Default(forProducts = false),
			Item.Headline(R.string.search_products_only)
		) + forProducts.map { Item.Target(it) } +
				Item.Headline(R.string.search_all_content) +
				forAll.map { Item.Target(it) }
		adapter.notifyDataSetChanged()
	}

	// Every headline starts a new group.
	private fun groupsOfItems(): List<Int?> {
		var group = 0
		return items.map {
			if (it is Item.Headline) {
				++group
				null
			} else {
				group
			}
		}
	}

	private fun saveOrder() = saveSearchTargets(
		items.filterIsInstance<Item.Target>().map { it.target }
	)

	private fun setEnabled(target: SearchTarget, enabled: Boolean) {
		saveSearchTargets(
			searchTargets().map {
				if (it.id == target.id) it.copy(enabled = enabled) else it
			}
		)
		// The default may have changed too. Rows can't be updated while
		// the list is busy with them.
		findViewById<View>(R.id.list).post { updateItems() }
	}

	private fun findDefault(
		targets: List<SearchTarget>,
		forProducts: Boolean
	) = targets.findDefault(
		prefs.searchSettings.run {
			if (forProducts) productDefaultId else defaultId
		},
		forProducts
	)

	private fun pickDefault(forProducts: Boolean) {
		val targets = searchTargets().filter {
			it.enabled && (forProducts || !it.productsOnly)
		}
		val names = listOf(getString(R.string.always_ask)) +
				targets.map { it.name }
		MaterialAlertDialogBuilder(this)
			.setTitle(titleOfDefault(forProducts))
			.setSingleChoiceItems(
				names.toTypedArray(),
				targets.indexOf(findDefault(targets, forProducts)) + 1
			) { dialog, which ->
				val id = targets.getOrNull(which - 1)?.id.orEmpty()
				prefs.searchSettings = prefs.searchSettings.run {
					if (forProducts) {
						copy(productDefaultId = id)
					} else {
						copy(defaultId = id)
					}
				}
				updateItems()
				dialog.dismiss()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}

	private fun titleOfDefault(forProducts: Boolean) = if (forProducts) {
		R.string.search_default_products
	} else {
		R.string.search_default_others
	}

	private class ViewHolder(view: View) : RecyclerView.ViewHolder(view)

	private inner class Adapter : RecyclerView.Adapter<ViewHolder>() {
		override fun getItemCount() = items.size

		override fun getItemViewType(position: Int) =
			if (items[position] is Item.Headline) {
				R.layout.row_headline
			} else {
				R.layout.row_search_target
			}

		override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
			ViewHolder(layoutInflater.inflate(viewType, parent, false))

		override fun onBindViewHolder(holder: ViewHolder, position: Int) {
			when (val item = items[position]) {
				is Item.Headline -> (holder.itemView as TextView)
					.setText(item.titleResId)

				is Item.Default -> holder.bindDefault(item.forProducts)
				is Item.Target -> holder.bindTarget(item.target)
			}
		}
	}

	private fun ViewHolder.bindDefault(forProducts: Boolean) {
		bindRow(
			if (forProducts) SearchKind.PRODUCT else SearchKind.ENGINE,
			getString(titleOfDefault(forProducts)),
			findDefault(searchTargets(), forProducts)?.name
				?: getString(R.string.always_ask)
		)
		itemView.setOnClickListener { pickDefault(forProducts) }
	}

	@SuppressLint("ClickableViewAccessibility")
	private fun ViewHolder.bindTarget(target: SearchTarget) {
		bindRow(target.kind, target.name)
		val switch = itemView.findViewById<MaterialSwitch>(R.id.enabled).apply {
			isChecked = target.enabled
			contentDescription = target.name
			setOnCheckedChangeListener { _, isChecked ->
				setEnabled(target, isChecked)
			}
		}
		itemView.findViewById<View>(R.id.drag).setOnTouchListener { _, event ->
			if (event.actionMasked == MotionEvent.ACTION_DOWN) {
				touchHelper.startDrag(this)
			}
			false
		}
		itemView.setOnClickListener {
			if (target.kind == SearchKind.LINK) {
				startActivity(
					SearchLinkActivity.newIntent(
						this@SearchTargetsActivity,
						target.id
					)
				)
			} else {
				switch.toggle()
			}
		}
	}

	private fun ViewHolder.bindRow(
		kind: SearchKind,
		title: String,
		subtitle: String? = null
	) {
		val isTarget = subtitle == null
		itemView.findViewById<ImageView>(R.id.icon)
			.setImageResource(kind.iconResId)
		itemView.findViewById<TextView>(R.id.title).text = title
		itemView.findViewById<TextView>(R.id.subtitle).apply {
			text = subtitle
			isVisible = !isTarget
		}
		itemView.findViewById<View>(R.id.drag).isVisible = isTarget
		itemView.findViewById<MaterialSwitch>(R.id.enabled).apply {
			// Rows are recycled.
			setOnCheckedChangeListener(null)
			isVisible = isTarget
		}
	}

	private inner class DragCallback : ItemTouchHelper.SimpleCallback(
		ItemTouchHelper.UP or ItemTouchHelper.DOWN,
		0
	) {
		// There are handles, so holding a row does nothing.
		override fun isLongPressDragEnabled() = false

		// Targets have to stay in their group.
		override fun canDropOver(
			recyclerView: RecyclerView,
			current: RecyclerView.ViewHolder,
			target: RecyclerView.ViewHolder
		): Boolean {
			val groups = groupsOfItems()
			val group = groups.getOrNull(target.bindingAdapterPosition)
			return group != null &&
					group == groups.getOrNull(current.bindingAdapterPosition)
		}

		override fun onMove(
			recyclerView: RecyclerView,
			viewHolder: RecyclerView.ViewHolder,
			target: RecyclerView.ViewHolder
		): Boolean {
			val from = viewHolder.bindingAdapterPosition
			val to = target.bindingAdapterPosition
			items = items.toMutableList().apply { add(to, removeAt(from)) }
			adapter.notifyItemMoved(from, to)
			// The corners depend on the position.
			recyclerView.invalidateItemDecorations()
			return true
		}

		override fun onSwiped(
			viewHolder: RecyclerView.ViewHolder,
			direction: Int
		) = Unit

		override fun clearView(
			recyclerView: RecyclerView,
			viewHolder: RecyclerView.ViewHolder
		) {
			super.clearView(recyclerView, viewHolder)
			saveOrder()
		}
	}
}
