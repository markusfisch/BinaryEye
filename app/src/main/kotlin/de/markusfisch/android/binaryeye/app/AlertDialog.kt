package de.markusfisch.android.binaryeye.app

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

suspend inline fun <T : Any> alertDialog(
	context: Context,
	crossinline build: MaterialAlertDialogBuilder.(resume: (T?) -> Unit) -> Unit
): T? = withContext(Dispatchers.Main) {
	suspendCancellableCoroutine { continuation ->
		val dialog = MaterialAlertDialogBuilder(context).apply {
			setOnCancelListener {
				continuation.resume(null)
			}
			build(continuation::resume)
		}.show()
		continuation.invokeOnCancellation {
			Handler(Looper.getMainLooper()).post { dialog.dismiss() }
		}
	}
}
