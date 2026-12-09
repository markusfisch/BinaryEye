package de.markusfisch.android.binaryeye.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import de.markusfisch.android.binaryeye.R

// A non-exported alias of CameraActivity, so other apps can't switch
// profiles. Pinned shortcuts are started on behalf of this app and
// can reach it nonetheless.
const val PROFILE_SCAN_ACTIVITY =
	"de.markusfisch.android.binaryeye.activity.ProfileScanActivity"
const val EXTRA_PROFILE = "profile"

fun Context.canPinProfileShortcuts() =
	ShortcutManagerCompat.isRequestPinShortcutSupported(this)

fun Context.pinProfileShortcut(name: String?): Boolean {
	val label = prefs.profileLabel(this, name)
	val shortcut = ShortcutInfoCompat.Builder(this, profileShortcutId(name))
		.setShortLabel(label)
		.setLongLabel(getString(R.string.profile_scan_with, label))
		.setIcon(IconCompat.createWithResource(this, R.drawable.ic_shortcut_decode))
		.setIntent(
			Intent(Intent.ACTION_VIEW)
				.setComponent(ComponentName(this, PROFILE_SCAN_ACTIVITY))
				.putExtra(EXTRA_PROFILE, name ?: "")
		)
		.build()
	// Re-enable the shortcut of a profile that was removed and added again.
	ShortcutManagerCompat.enableShortcuts(this, listOf(shortcut))
	return ShortcutManagerCompat.requestPinShortcut(this, shortcut, null)
}

fun Context.disableProfileShortcut(name: String) {
	ShortcutManagerCompat.disableShortcuts(
		this,
		listOf(profileShortcutId(name)),
		getString(R.string.profile_shortcut_disabled)
	)
}

// Returns the profile a shortcut asks for, or null if the intent
// didn't come from a profile shortcut. The default profile is "".
fun Intent.shortcutProfile(): String? = if (
	component?.className == PROFILE_SCAN_ACTIVITY
) {
	getStringExtra(EXTRA_PROFILE)
} else {
	null
}

private fun profileShortcutId(name: String?) = "profile:${name ?: ""}"
