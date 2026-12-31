package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.addHeadline
import de.markusfisch.android.binaryeye.app.joinToGroup
import de.markusfisch.android.binaryeye.keys.MASTER_LIST_HOST
import de.markusfisch.android.binaryeye.keys.MasterListSchedule
import de.markusfisch.android.binaryeye.keys.MasterLists
import de.markusfisch.android.binaryeye.widget.addHint
import de.markusfisch.android.binaryeye.widget.addInfo
import de.markusfisch.android.binaryeye.widget.addSwitch
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MasterListActivity : RowsActivity() {
	private val schedule by lazy { MasterListSchedule(this) }

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setTitle(R.string.master_list_german)
		setMainButton(
			R.string.master_list_update,
			R.drawable.ic_action_rotate_clockwise,
			::update
		)
		lifecycleScope.launch { showList() }
	}

	private suspend fun showList() {
		val list = withContext(Dispatchers.Default) {
			MasterLists(this@MasterListActivity).german()
		}
		rows.removeAllViews()
		rows.addHint(getString(R.string.master_list_hint))
		listOf(
			rows.addInfo(R.string.master_list_state, summaryOf(list)),
			rows.addInfo(R.string.master_list_source, MASTER_LIST_HOST)
		).joinToGroup()
		rows.addHeadline(null)
		listOf(
			rows.addSwitch(
				getString(R.string.master_list_auto),
				getString(R.string.master_list_auto_summary, MASTER_LIST_HOST),
				schedule.enabled
			) {
				schedule.enabled = it
			}
		).joinToGroup()
	}

	private fun update() {
		mainButton.isEnabled = false
		lifecycleScope.launch {
			val result = withContext(Dispatchers.IO) { schedule.update() }
			toast(result.messageResId)
			showList()
			mainButton.isEnabled = true
		}
	}
}
