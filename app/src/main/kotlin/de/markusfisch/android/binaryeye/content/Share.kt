package de.markusfisch.android.binaryeye.content

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import de.markusfisch.android.binaryeye.BuildConfig
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.widget.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

fun Context.startIntentOrToast(intent: Intent): Boolean = if (
	!startIntent(intent)
) {
	toast(R.string.cannot_resolve_action)
	false
} else {
	true
}

fun Context.startIntent(intent: Intent): Boolean = try {
	// Avoid using `intent.resolveActivity()` at API level 30+ due
	// to the new package visibility restrictions. In order for
	// `resolveActivity()` to "see" another package, we would need
	// to list that package/intent in a `<queries>` block in the
	// Manifest. But since we used `resolveActivity()` only to avoid
	// an exception if the Intent cannot be resolved, it's much easier
	// and more robust to just try and catch that exception if
	// necessary.
	startActivity(intent)
	true
} catch (_: ActivityNotFoundException) {
	false
} catch (_: SecurityException) {
	false
}

fun Context.openUrl(url: String, silent: Boolean = false): Boolean {
	return openUri(url.parseAndNormalizeUri(), silent)
}

fun Context.openUri(uri: Uri, silent: Boolean = false): Boolean {
	val cleaned = if (prefs.stripTrackingParams) {
		uri.stripTrackingParams()
	} else {
		uri
	}
	// Never grant access to the URI. It comes from a scanned code and
	// could point to the files the FileProvider of this app can read.
	val intent = Intent(Intent.ACTION_VIEW, cleaned)
	return if (silent) {
		startIntent(intent)
	} else {
		startIntentOrToast(intent)
	}
}

fun String.parseAndNormalizeUri(): Uri = toUri().normalizeScheme()

fun Context.shareText(
	text: String,
	mimeType: String = "text/plain"
): Boolean = startIntentOrToast(Intent(Intent.ACTION_SEND).apply {
	putExtra(Intent.EXTRA_TEXT, text)
	type = mimeType
})

suspend fun <T> Context.shareAsFile(content: T, fileName: String) {
	when (content) {
		is ByteArray -> shareAsFile(fileName, "application/octet-stream") {
			it.write(content)
		}

		is String -> shareAsFile(fileName, "text/plain") {
			it.write(content.toByteArray())
		}

		else -> throw IllegalArgumentException(
			"Unsupported content text for shareAsFile()"
		)
	}
}

internal suspend fun Context.shareAsFile(
	fileName: String,
	mimeType: String,
	write: (OutputStream) -> Unit
) {
	val attachment = withContext(Dispatchers.IO) {
		createSharedFile(fileName, write)
	}
	withContext(Dispatchers.Main.immediate) {
		if (attachment == null) {
			toast(R.string.error_saving_file)
		} else {
			shareUri(attachment, mimeType)
		}
	}
}

internal fun Context.createSharedFile(
	fileName: String,
	write: (OutputStream) -> Unit
): Uri? {
	val shares = File(cacheDir, "shared-files")
	val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
	shares.listFiles()?.forEach { directory ->
		if (directory.lastModified() < cutoff) {
			directory.deleteRecursively()
		}
	}
	// A previous recipient may still have read access to an earlier URI.
	val directory = File(shares, UUID.randomUUID().toString())
	if (!directory.mkdirs()) {
		return null
	}
	val file = File(directory, fileName)
	try {
		file.outputStream().use(write)
	} catch (_: IOException) {
		directory.deleteRecursively()
		return null
	}
	return FileProvider.getUriForFile(
		this, BuildConfig.APPLICATION_ID + ".provider", file
	)
}

private fun Context.shareUri(uri: Uri, mimeType: String) {
	startIntentOrToast(Intent(Intent.ACTION_SEND).apply {
		putExtra(Intent.EXTRA_STREAM, uri)
		addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		type = mimeType
	})
}
