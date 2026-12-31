package de.markusfisch.android.binaryeye.actions.keys

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.activity.KeysActivity

private val pemRegex =
	"-----BEGIN (CERTIFICATE|([A-Z]+ )*(PUBLIC|PRIVATE) KEY)-----".toRegex()

/** Without this, private keys would go to a search engine. */
object ImportKeyAction : Action() {
	override val iconResId = R.drawable.ic_action_key
	override val titleResId = R.string.key_add_scanned

	override fun canExecuteOn(data: ByteArray) =
		pemRegex.matchesAt(String(data).trimStart(), 0)

	override suspend fun execute(context: Context, data: ByteArray): Boolean {
		context.startActivity(KeysActivity.newIntent(context, data))
		return true
	}
}
