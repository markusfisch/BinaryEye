package de.markusfisch.android.binaryeye.activity

import android.annotation.SuppressLint
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import android.os.TransactionTooLargeException
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.ListView
import android.widget.Space
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.view.ActionMode
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.SwitchCompat
import androidx.core.view.children
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.ScansAdapter
import de.markusfisch.android.binaryeye.app.alertDialog
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.hasWritePermission
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.app.showActionSheet
import de.markusfisch.android.binaryeye.content.copyToClipboard
import de.markusfisch.android.binaryeye.content.shareAsFile
import de.markusfisch.android.binaryeye.content.shareText
import de.markusfisch.android.binaryeye.database.Database
import de.markusfisch.android.binaryeye.database.HistoryImport
import de.markusfisch.android.binaryeye.database.copyHistoryImport
import de.markusfisch.android.binaryeye.database.exportCsv
import de.markusfisch.android.binaryeye.database.exportJson
import de.markusfisch.android.binaryeye.io.askForFileName
import de.markusfisch.android.binaryeye.io.toSaveResult
import de.markusfisch.android.binaryeye.view.lockStatusBarColor
import de.markusfisch.android.binaryeye.view.selectionColorAttr
import de.markusfisch.android.binaryeye.view.setPaddingFromWindowInsets
import de.markusfisch.android.binaryeye.view.systemBarColor
import de.markusfisch.android.binaryeye.view.systemBarListViewScrollListener
import de.markusfisch.android.binaryeye.view.unlockStatusBarColor
import de.markusfisch.android.binaryeye.view.useVisibility
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// Like disabled content in Material Design.
private const val DISABLED_ALPHA = .38f

class HistoryActivity : AbstractBaseActivity() {
	private lateinit var useHistorySwitch: SwitchCompat
	private lateinit var listView: ListView
	private lateinit var shareButton: View
	private lateinit var moreButton: View
	private lateinit var scanButton: View
	private lateinit var progressView: View

	private val parentJob = Job()
	private val scope = CoroutineScope(Dispatchers.IO + parentJob)
	private val pickImportFile = registerForActivityResult(
		ActivityResultContracts.OpenDocument()
	) { uri ->
		if (uri != null) {
			importFromFile(uri)
		}
	}
	private val actionModeCallback = object : ActionMode.Callback {
		override fun onCreateActionMode(
			mode: ActionMode,
			menu: Menu
		): Boolean {
			mode.menuInflater.inflate(
				R.menu.fragment_history_edit,
				menu
			)
			// SDK35+ doesn't draw a status bar background anymore.
			if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
				lockStatusBarColor()
				val ac = this@HistoryActivity
				@Suppress("DEPRECATION")
				ac.window.statusBarColor = ac.systemBarColor(
					R.color.status_bar,
					MaterialColors.getColor(
						ac,
						selectionColorAttr,
						Color.TRANSPARENT
					)
				)
			}
			return true
		}

		override fun onPrepareActionMode(
			mode: ActionMode,
			menu: Menu
		): Boolean {
			return false
		}

		override fun onActionItemClicked(
			mode: ActionMode,
			item: MenuItem
		): Boolean {
			val ac = this@HistoryActivity
			return when (item.itemId) {
				R.id.copy_scan -> {
					scansAdapter?.getSelectedContent("\n")?.let {
						ac.copyToClipboard(it)
						ac.toast(R.string.copied_to_clipboard)
					}
					closeActionMode()
					true
				}

				R.id.edit_label -> {
					scansAdapter?.forSelection { id, position ->
						ac.askForName(
							id,
							scansAdapter?.getName(position),
							scansAdapter?.getContent(position)
						)
					}
					closeActionMode()
					true
				}

				R.id.remove_scan -> {
					scansAdapter?.getSelectedIds()?.let {
						if (it.isNotEmpty()) {
							ac.askToRemoveScans(it)
						}
					}
					closeActionMode()
					true
				}

				else -> false
			}
		}

		override fun onDestroyActionMode(mode: ActionMode) {
			closeActionMode()
		}
	}

	private var scansAdapter: ScansAdapter? = null
	private var updateJob: Job? = null
	private var listViewState: Parcelable? = null
	private var actionMode: ActionMode? = null
	private var filter: String? = null
	private var searchMenuItem: MenuItem? = null

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setScreenContentView(R.layout.activity_history)
		setTitle(R.string.history)

		useHistorySwitch = findViewById(
			R.id.use_history
		)
		initHistorySwitch(useHistorySwitch)

		listView = findViewById(R.id.scans)
		listView.setOnItemClickListener { _, v, position, id ->
			if (actionMode != null) {
				scansAdapter?.select(v, id, position)
			} else {
				showScan(id)
			}
		}
		listView.setOnItemLongClickListener { _, v, position, id ->
			scansAdapter?.select(v, id, position)
			if (actionMode == null) {
				actionMode = delegate.startSupportActionMode(
					actionModeCallback
				)
				updateActions()
			}
			true
		}
		listView.setOnScrollListener(systemBarListViewScrollListener)

		// Keeps the last scan clear of the toolbar.
		listView.addFooterView(
			Space(this).apply {
				minimumHeight = resources.getDimensionPixelSize(
					R.dimen.fab_clearance
				)
			},
			null,
			false
		)
		initActions()

		progressView = findViewById(R.id.progress_view)

		findViewById<View>(R.id.inset_layout).setPaddingFromWindowInsets(bottom = false)
		listView.setPaddingFromWindowInsets()
	}

	override fun onDestroy() {
		super.onDestroy()
		scansAdapter?.changeCursor(null)
		parentJob.cancel()
	}

	override fun onResume() {
		super.onResume()
		update()
	}

	override fun onPause() {
		super.onPause()
		listViewState = listView.onSaveInstanceState()
	}

	override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
		inflater.inflate(R.menu.fragment_history, menu)
		val visible = scansAdapter?.count != 0
		searchMenuItem = menu.findItem(R.id.search)?.apply {
			initSearchView(this)
			isVisible = visible
		}
	}

	private fun initActions() {
		shareButton = findViewById(R.id.action_share)
		shareButton.setOnClickListener {
			pickListSeparatorAndShare(false)
		}
		moreButton = findViewById(R.id.action_more)
		moreButton.setOnClickListener {
			val menu = PopupMenu(this, it).menu
			menuInflater.inflate(R.menu.history_actions, menu)
			for (id in listOf(R.id.share_as_file, R.id.export_history, R.id.clear)) {
				menu.findItem(id).isEnabled = hasScans()
			}
			showActionSheet(menu.children.toList()) { item ->
				onOptionsItemSelected(item)
			}
		}
		scanButton = findViewById(R.id.action_scan)
		scanButton.setOnClickListener {
			// Usually opened from the camera screen, but not always.
			if (isTaskRoot) {
				startActivity(Intent(this, CameraActivity::class.java))
			}
			finish()
		}
	}

	private fun hasScans() = (scansAdapter?.count ?: 0) > 0

	private fun updateActions() {
		shareButton.setAvailable(hasScans())
		// Only sharing applies to the selection.
		moreButton.setAvailable(actionMode == null)
		scanButton.setAvailable(actionMode == null)
	}

	private fun View.setAvailable(available: Boolean) {
		isEnabled = available
		alpha = if (available) 1f else DISABLED_ALPHA
	}

	private fun initSearchView(item: MenuItem) {
		val ac = this
		val searchView = item.actionView as SearchView
		val searchManager = ac.getSystemService(
			Context.SEARCH_SERVICE
		) as SearchManager
		searchView.setSearchableInfo(
			searchManager.getSearchableInfo(ac.componentName)
		)
		searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
			override fun onQueryTextSubmit(query: String): Boolean {
				update(query)
				return false
			}

			override fun onQueryTextChange(query: String): Boolean {
				update(query)
				return false
			}
		})
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean {
		return when (item.itemId) {
			R.id.clear -> {
				this.askToRemoveScans()
				true
			}

			R.id.export_history -> {
				askToExportToFile()
				true
			}

			R.id.import_history -> {
				// The file type is detected from its content.
				pickImportFile.launch(arrayOf("*/*"))
				true
			}

			R.id.share_as_file -> {
				this.pickListSeparatorAndShare(true)
				true
			}

			else -> super.onOptionsItemSelected(item)
		}
	}

	private fun initHistorySwitch(switchView: SwitchCompat) {
		switchView.setOnCheckedChangeListener { _, isChecked ->
			prefs.useHistory = isChecked
		}
		if (prefs.useHistory) {
			switchView.toggle()
		}
	}

	private fun updateAndClearFilter() {
		// Rebuilding the menu doesn't close an open search anymore.
		searchMenuItem?.collapseActionView()
		filter = null
		update()
	}

	private fun update(query: String? = null) {
		// An empty search shows all scans, so it's no filter.
		query?.let { filter = it.ifEmpty { null } }
		val currentFilter = filter
		updateJob?.cancel()
		updateJob = scope.launch {
			val cursor = db.getScans(currentFilter)
			var installed = false
			try {
				val count = cursor.count
				withContext(Dispatchers.Main) {
					showScans(cursor, count, currentFilter == null)
					installed = true
				}
			} finally {
				if (!installed) {
					cursor.close()
				}
			}
		}
	}

	private fun showScans(cursor: Cursor, count: Int, unfiltered: Boolean) {
		title = resources.getQuantityString(R.plurals.scan_count, count, count)
		val hasScans = count > 0
		if (unfiltered) {
			if (!hasScans) {
				listView.emptyView = useHistorySwitch
			}
			// Opening the search, or clearing its text, shows all scans
			// too. Rebuilding the menu would close the search then.
			if (searchMenuItem?.isActionViewExpanded != true) {
				invalidateOptionsMenu()
			}
		}

		// Keep the selection when the list is reloaded, for example when
		// the user comes back from another app.
		val selectedIds = scansAdapter?.getSelectedIds()?.toSet().orEmpty()
		scansAdapter?.changeCursor(null)
		scansAdapter = ScansAdapter(this, cursor) { id, pinned ->
			if (actionMode == null) {
				scope.launch {
					db.setPinned(id, pinned)
					withContext(Dispatchers.Main) {
						update()
					}
				}
			}
		}.apply {
			if (actionMode != null) {
				select(selectedIds)
			}
		}
		listView.adapter = scansAdapter
		updateActions()
		listViewState?.also {
			listView.onRestoreInstanceState(it)
		}
	}

	private fun closeActionMode() {
		unlockStatusBarColor()
		scansAdapter?.clearSelection()
		actionMode?.finish()
		actionMode = null
		updateActions()
		scansAdapter?.notifyDataSetChanged()
	}

	private fun showScan(id: Long) = db.getScan(id)?.also { scan ->
		closeActionMode()
		try {
			startActivity(DecodeActivity.newIntent(this, scan))
		} catch (_: IllegalArgumentException) {
			// Ignore, can never happen.
		}
	}

	// Dialogs don't have a parent layout.
	@SuppressLint("InflateParams")
	private fun Context.askForName(id: Long, text: String?, content: String?) {
		val view = LayoutInflater.from(this).inflate(
			R.layout.dialog_enter_name, null
		)
		val nameView = view.findViewById<EditText>(R.id.name)
		nameView.setText(text)
		MaterialAlertDialogBuilder(this)
			.setTitle(
				if (content.isNullOrEmpty()) {
					getString(R.string.binary_data)
				} else {
					content
				}
			)
			.setView(view)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				val name = nameView.text.toString()
				db.renameScan(id, name)
				update()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}

	private fun Context.askToRemoveScans(ids: List<Long>) {
		MaterialAlertDialogBuilder(this)
			.setMessage(
				if (ids.size > 1) {
					R.string.really_remove_selected_scans
				} else {
					R.string.really_remove_scan
				}
			)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				ids.forEach { db.removeScan(it) }
				if (scansAdapter?.count == 1) {
					updateAndClearFilter()
				} else {
					update()
				}
			}
			.setNegativeButton(android.R.string.cancel) { _, _ ->
			}
			.show()
	}

	private fun Context.askToRemoveScans() {
		MaterialAlertDialogBuilder(this)
			.setMessage(
				if (filter == null) {
					R.string.really_remove_all_scans
				} else {
					R.string.really_remove_selected_scans
				}
			)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				db.removeScans(filter)
				updateAndClearFilter()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ ->
			}
			.show()
	}

	private fun askToExportToFile() {
		val query = filter
		scope.launch {
			val ac = this@HistoryActivity
			progressView.useVisibility {
				// Write permission is only required before Android Q.
				if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
					!ac.hasWritePermission { askToExportToFile() }
				) {
					return@useVisibility
				}
				val options = ac.resources.getStringArray(
					R.array.export_options_values
				)
				val delimiter = alertDialog<String>(ac) { resume ->
					setTitle(R.string.export_as)
					setItems(R.array.export_options_names) { _, which ->
						resume(options[which])
					}
				} ?: return@useVisibility
				val name = withContext(Dispatchers.Main) {
					ac.askForFileName(
						when (delimiter) {
							"db" -> ".db"
							"json" -> ".json"
							else -> ".csv"
						}
					)
				} ?: return@useVisibility
				val message = when (delimiter) {
					"db" -> db.exportDatabase(name, query)
					else -> db.getScansDetailed(query).use {
						when (delimiter) {
							"json" -> ac.exportJson(name, it)
							else -> ac.exportCsv(name, it, delimiter)
						}
					}
				}.toSaveResult()
				withContext(Dispatchers.Main) {
					ac.toast(message)
				}
			}
		}
	}

	private fun importFromFile(uri: Uri) {
		scope.launch {
			val ac = this@HistoryActivity
			progressView.useVisibility {
				val source = try {
					ac.contentResolver.openInputStream(uri)?.let {
						copyHistoryImport(it, ac.cacheDir)
					}
				} catch (_: IOException) {
					null
				} catch (_: SecurityException) {
					null
				}
				if (source == null) {
					withContext(Dispatchers.Main) {
						ac.toast(R.string.error_importing_file)
					}
					return@useVisibility
				}
				source.use { importHistory(it) }
			}
		}
	}

	private suspend fun importHistory(source: HistoryImport) {
		val preview = source.preview(db)
		if (preview == null) {
			withContext(Dispatchers.Main) {
				toast(R.string.error_importing_file)
			}
			return
		}
		// Nothing to confirm if every row would be skipped.
		if (preview.count > 0 &&
			alertDialog<Boolean>(this) { resume ->
				setTitle(R.string.import_from_file)
				setMessage(
					getString(
						R.string.import_confirm,
						preview.count,
						preview.skipped
					)
				)
				setPositiveButton(android.R.string.ok) { _, _ ->
					resume(true)
				}
				setNegativeButton(android.R.string.cancel) { _, _ ->
					resume(false)
				}
			} != true
		) {
			return
		}
		val imported = try {
			if (preview.count == 0) 0 else source.import(db, preview)
		} catch (_: SQLiteException) {
			null
		}
		withContext(Dispatchers.Main) {
			if (imported == null) {
				// The file was fine, writing the history failed.
				toast(R.string.error_saving_file)
			} else {
				// Scans added since the preview are skipped too.
				val skipped = preview.skipped +
						preview.count - imported
				toast(
					getString(
						R.string.import_result,
						imported,
						skipped
					)
				)
				updateAndClearFilter()
			}
		}
	}

	private fun Context.pickListSeparatorAndShare(asFile: Boolean) {
		// Take the selection now, as it may change while the dialog is
		// open. Without a selection, share what the list shows, but
		// never everything because the selection got lost.
		val selectedIds = scansAdapter?.getSelectedIds().orEmpty()
		if (actionMode != null && selectedIds.isEmpty()) {
			return
		}
		val query = filter
		val separators = resources.getStringArray(
			R.array.list_separators_values
		)
		MaterialAlertDialogBuilder(this)
			.setTitle(R.string.pick_list_separator)
			.setItems(R.array.list_separators_names) { _, which ->
				shareScans(separators[which], asFile, selectedIds, query)
			}
			.show()
	}

	private fun shareScans(
		format: String,
		asFile: Boolean,
		selectedIds: List<Long>,
		query: String?
	) = scope.launch {
		progressView.useVisibility {
			if (selectedIds.isNotEmpty()) {
				db.getScansDetailed(selectedIds.toLongArray())
			} else {
				db.getScansDetailed(query)
			}.use { cursor ->
				val details = format.split(":")
				when (details[0]) {
					"text" -> Pair(cursor.exportText(details[1]), "txt")
					"csv" -> Pair(cursor.exportCsv(details[1]), "csv")
					else -> Pair(cursor.exportJson(), "json")
				}
			}.let { (text, ext) ->
				if (text == null) {
					return@let
				}
				if (asFile || (!tryShareHistoryText(text) && confirmShareAsFile())) {
					shareAsFile(text, "scans.$ext")
				}
			}
		}
	}

	private suspend fun tryShareHistoryText(text: String): Boolean {
		if (text.length > MAX_SHARED_HISTORY_TEXT_LENGTH) {
			return false
		}
		return withContext(Dispatchers.Main) {
			try {
				shareText(text)
				true
			} catch (_: TransactionTooLargeException) {
				false
			} catch (e: RuntimeException) {
				if (e.cause !is TransactionTooLargeException) {
					throw e
				}
				false
			}
		}
	}

	private suspend fun confirmShareAsFile(): Boolean = alertDialog<Boolean>(this) { resume ->
		setMessage(R.string.history_text_too_large_to_share)
		setPositiveButton(R.string.share_file) { _, _ -> resume(true) }
		setNegativeButton(android.R.string.cancel) { _, _ -> resume(false) }
	} == true
}

// Intent strings use UTF-16, so this is about 200 KB. Leave room for
// intent overhead and other Binder calls, and for the chooser passing
// the intent on, which fails in another process we can't catch.
private const val MAX_SHARED_HISTORY_TEXT_LENGTH = 100 * 1024

private fun Cursor.exportText(separator: String): String {
	val sb = StringBuilder()
	val contentIndex = getColumnIndex(Database.SCANS_TEXT)
	if (contentIndex > -1 && moveToFirst()) {
		do {
			val content = getString(contentIndex)
			if (content?.isNotEmpty() == true) {
				sb.append(content)
				sb.append(separator)
			}
		} while (moveToNext())
	}
	return sb.toString()
}
