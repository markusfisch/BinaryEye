package de.markusfisch.android.binaryeye.activity

import android.content.Context
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.applyLocale
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.fragment.PreferencesFragment
import de.markusfisch.android.binaryeye.view.initBars

class PreferencesActivity : AppCompatActivity(),
	PreferenceFragmentCompat.OnPreferenceStartScreenCallback {
	override fun attachBaseContext(base: Context?) {
		base?.applyLocale(prefs.customLocale)
		super.attachBaseContext(base)
	}

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setContentView(R.layout.activity_main)
		initBars()
		supportActionBar?.setDisplayHomeAsUpEnabled(true)
		if (state == null) {
			supportFragmentManager.beginTransaction()
				.replace(R.id.content_frame, PreferencesFragment())
				.commit()
		}
	}

	// Open each topic of the settings on a screen of its own.
	override fun onPreferenceStartScreen(
		caller: PreferenceFragmentCompat,
		pref: PreferenceScreen
	): Boolean {
		supportFragmentManager.beginTransaction()
			.replace(R.id.content_frame, PreferencesFragment.newInstance(pref.key))
			.addToBackStack(null)
			.commit()
		return true
	}

	override fun onSupportNavigateUp(): Boolean {
		if (supportFragmentManager.backStackEntryCount > 0) {
			supportFragmentManager.popBackStack()
		} else {
			finish()
		}
		return true
	}
}
