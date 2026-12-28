package de.markusfisch.android.binaryeye.activity

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs

class WelcomeActivity : AppCompatActivity() {
	private lateinit var simpleView: View
	private lateinit var expertView: View

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		setContentView(R.layout.activity_welcome)
		simpleView = findViewById(R.id.simple)
		expertView = findViewById(R.id.expert)
		simpleView.setOnClickListener { select(expert = false) }
		expertView.setOnClickListener { select(expert = true) }
		select(state?.getBoolean(EXPERT) == true)
		findViewById<View>(R.id.action_continue).setOnClickListener {
			if (expertView.isSelected) {
				prefs.loadExpertProfile(this)
			} else {
				prefs.loadSimpleProfile(this)
			}
			finish()
		}
	}

	override fun onSaveInstanceState(outState: Bundle) {
		super.onSaveInstanceState(outState)
		outState.putBoolean(EXPERT, expertView.isSelected)
	}

	private fun select(expert: Boolean) {
		simpleView.isSelected = !expert
		expertView.isSelected = expert
	}

	companion object {
		private const val EXPERT = "expert"
	}
}
