package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.joinToGroup
import de.markusfisch.android.binaryeye.keys.MASTER_LIST_HOST
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.widget.addHint
import de.markusfisch.android.binaryeye.widget.addInfo
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MasterListActivity : RowsActivity() {
	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setTitle(R.string.master_list_german)
		lifecycleScope.launch { showList() }
	}

	private suspend fun showList() {
		val list = withContext(Dispatchers.Default) {
			MasterLists(this@MasterListActivity).german()
		}
		rows.removeAllViews()
		rows.addHint(getString(R.string.master_list_hint))
		listOf(
			rows.addInfo(
				R.string.master_list_state,
				list?.let { summaryOf(it) }
					?: getString(R.string.master_list_none)
			),
			rows.addInfo(R.string.master_list_source, MASTER_LIST_HOST)
		).joinToGroup()
		rows.addHint(getString(R.string.master_list_usage))
		setMainButton(
			if (list == null) {
				R.string.master_list_load
			} else {
				R.string.master_list_update
			},
			R.drawable.ic_action_rotate_clockwise,
			::update
		)
	}

	private fun update() {
		mainButton.isEnabled = false
		lifecycleScope.launch {
			val result = withContext(Dispatchers.IO) {
				MasterLists(this@MasterListActivity).update()
			}
			toast(result.messageResId)
			showList()
			mainButton.isEnabled = true
		}
	}
}
