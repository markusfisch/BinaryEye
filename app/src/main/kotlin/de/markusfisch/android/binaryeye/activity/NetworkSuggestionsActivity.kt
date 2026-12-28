package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.os.Bundle
import android.widget.ImageView
import android.widget.ListView
import androidx.annotation.RequiresApi
import androidx.core.util.size
import androidx.core.view.isVisible
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.CardListAdapter
import de.markusfisch.android.binaryeye.adapter.CardRow
import de.markusfisch.android.binaryeye.widget.toast

class NetworkSuggestionsActivity : AbstractListActivity() {
	@RequiresApi(Build.VERSION_CODES.R)
	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setListContentView(R.string.network_suggestions)

		val wm = applicationContext.getSystemService(
			Context.WIFI_SERVICE
		) as? WifiManager
		if (wm == null) {
			finish()
			return
		}
		val suggestionArrayAdapter = CardListAdapter(
			this,
			wm.networkSuggestions.map {
				Suggestion(
					it.ssid ?: it.toString(),
					it
				)
			}.toMutableList(),
			rowFor = { CardRow(R.drawable.ic_action_wifi, it.label) },
			bind = { view, _ ->
				view.findViewById<ImageView>(R.id.choice).isVisible = true
			}
		)

		listView.choiceMode = ListView.CHOICE_MODE_MULTIPLE
		setList(
			suggestionArrayAdapter,
			getString(R.string.clear_network_suggestions_summary),
			R.string.clear_network_suggestions_nothing_to_remove
		)
		if (suggestionArrayAdapter.isEmpty) {
			return
		}
		setListAction(
			R.string.remove_suggestion,
			R.drawable.ic_action_remove
		) {
			val removeList = ArrayList<WifiNetworkSuggestion>()
			val removeFromAdapter = ArrayList<Suggestion>()
			val checked = listView.checkedItemPositions
			val size = checked.size
			for (i in 0 until size) {
				if (checked.valueAt(i)) {
					val pos = checked.keyAt(i)
					listView.setItemChecked(pos, false)
					val suggestion = listView.getItemAtPosition(
						pos
					) as Suggestion
					removeList.add(suggestion.suggestion)
					removeFromAdapter.add(suggestion)
				}
			}
			if (removeList.isNotEmpty()) {
				removeFromAdapter.forEach {
					suggestionArrayAdapter.remove(it)
				}
				wm.removeNetworkSuggestions(removeList)
			} else {
				toast(
					R.string.clear_network_suggestions_nothing_to_remove
				)
			}
		}
	}
}

private data class Suggestion(
	val label: String,
	val suggestion: WifiNetworkSuggestion
) {
	override fun toString() = label
}
