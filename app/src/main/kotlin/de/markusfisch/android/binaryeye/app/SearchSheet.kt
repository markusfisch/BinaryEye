package de.markusfisch.android.binaryeye.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.google.android.material.bottomsheet.BottomSheetDialog
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.activity.SearchTargetsActivity
import de.markusfisch.android.binaryeye.search.SearchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

// Returns null if the sheet was closed without a choice.
// Dialogs do not have a parent view.
@SuppressLint("InflateParams")
suspend fun Context.pickSearchTarget(
	content: String,
	targets: List<SearchTarget>
): SearchTarget? = withContext(Dispatchers.Main) {
	suspendCancellableCoroutine { continuation ->
		val dialog = BottomSheetDialog(this@pickSearchTarget)
		val view = LayoutInflater.from(dialog.context)
			.inflate(R.layout.sheet_search, null)
		var choice: SearchTarget? = null
		view.findViewById<TextView>(R.id.content).text = content
		view.findViewById<View>(R.id.edit_targets).setOnClickListener {
			dialog.dismiss()
			startActivity(
				Intent(this@pickSearchTarget, SearchTargetsActivity::class.java)
			)
		}
		val list = view.findViewById<ViewGroup>(R.id.actions)
		targets.groupBy { it.kind }.toSortedMap().forEach { (kind, group) ->
			list.addHeadline(kind.titleResId)
			group.map { target ->
				list.addAction(
					target.name,
					AppCompatResources.getDrawable(list.context, kind.iconResId)
				) {
					choice = target
					dialog.dismiss()
				}
			}.joinToGroup()
		}
		dialog.setOnDismissListener { continuation.resume(choice) }
		continuation.invokeOnCancellation {
			view.post { dialog.dismiss() }
		}
		dialog.setContentView(view)
		dialog.expandAtOnce()
		dialog.show()
	}
}
