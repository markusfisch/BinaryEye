package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.view.View
import android.widget.EditText
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.adapter.CardListAdapter
import de.markusfisch.android.binaryeye.adapter.CardRow
import de.markusfisch.android.binaryeye.app.canPinProfileShortcuts
import de.markusfisch.android.binaryeye.app.disableProfileShortcut
import de.markusfisch.android.binaryeye.app.pinProfileShortcut
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.widget.toast
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat

class ProfilesActivity : AbstractListActivity() {
	private val profiles = ArrayList<ProfileItem>()

	private lateinit var adapter: CardListAdapter<ProfileItem>

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setListContentView(R.string.profile)

		refreshProfiles()

		adapter = CardListAdapter(
			this,
			profiles,
			R.layout.row_profile,
			::rowFor,
			::bindButtons
		)
		setList(adapter, getString(R.string.hint_switch_remove))
		listView.setOnItemClickListener { _, _, position, _ ->
			selectProfile(position)
		}
		listView.setOnItemLongClickListener { _, _, position, _ ->
			confirmRemoveProfile(position)
			true
		}
		setListAction(
			R.string.profile_add,
			R.drawable.ic_action_create,
			::addProfile
		)
	}

	private fun rowFor(item: ProfileItem): CardRow {
		val isCurrent = item.name == prefs.profile
		return CardRow(
			if (isCurrent) {
				R.drawable.ic_choice_selected
			} else {
				R.drawable.ic_choice_unselected
			},
			item.label,
			if (isCurrent) getString(R.string.profile_current) else null
		)
	}

	private fun bindButtons(view: View, item: ProfileItem) {
		view.findViewById<View>(R.id.pin_shortcut).apply {
			isVisible = canPinProfileShortcuts()
			setOnClickListener {
				if (!pinProfileShortcut(item.name)) {
					toast(R.string.profile_shortcut_failed)
				}
			}
		}
		view.findViewById<View>(R.id.share_qr).setOnClickListener {
			startActivity(
				BarcodeActivity.newIntent(
					this,
					prefs.toJson(this, item.name),
					BarcodeFormat.QRCode,
					addQuietZone = true
				)
			)
		}
	}

	private fun refreshProfiles() {
		profiles.clear()
		profiles.add(
			ProfileItem(
				null,
				prefs.profileLabel(this, null)
			)
		)
		prefs.profiles.forEach { name ->
			profiles.add(ProfileItem(name, prefs.profileLabel(this, name)))
		}
		if (this::adapter.isInitialized) {
			adapter.notifyDataSetChanged()
		}
	}

	private fun selectProfile(position: Int) {
		val profile = profiles[position].name
		if (prefs.profile == profile) {
			return
		}
		prefs.load(this, profile)
		adapter.notifyDataSetChanged()
	}

	// Dialogs do not have a parent view.
	@Suppress("InflateParams")
	private fun addProfile() {
		val view = layoutInflater.inflate(
			R.layout.dialog_profile_name, null
		)
		val editText = view.findViewById<EditText>(R.id.name)
		MaterialAlertDialogBuilder(this)
			.setView(view)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				val name = editText.text.toString().trim()
				if (prefs.addProfile(this, name)) {
					prefs.load(this, name)
					refreshProfiles()
				} else {
					toast(R.string.profile_invalid_name)
				}
			}
			.show()
	}

	private fun confirmRemoveProfile(position: Int) {
		val profile = profiles[position]
		val profileName = profile.name ?: return
		MaterialAlertDialogBuilder(this)
			.setMessage(R.string.profile_remove_confirm)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				prefs.removeProfile(this, profileName)
				disableProfileShortcut(profileName)
				refreshProfiles()
			}
			.setNegativeButton(android.R.string.cancel) { _, _ -> }
			.show()
	}
}

private data class ProfileItem(
	val name: String?,
	val label: String
)
