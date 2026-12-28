package de.markusfisch.android.binaryeye.content

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
	val attachment = withContext(Dispatchers.IO) {
		val (bytes, mimeType) = when (content) {
			is ByteArray -> Pair(
				content,
				"application/octet-stream"
			)

			is String -> Pair(
				content.toByteArray(),
				"text/plain"
			)

			else -> throw IllegalArgumentException(
				"Unsupported content text for shareAsFile()"
			)
		}
		val shares = File(cacheDir, "shared-files")
		val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
		shares.listFiles()?.forEach { directory ->
			if (directory.lastModified() < cutoff) {
				directory.deleteRecursively()
			}
		}
		val directory = File(shares, UUID.randomUUID().toString())
		val file = File(directory, fileName)
		try {
			if (!directory.mkdirs()) {
				throw IOException()
			}
			file.writeBytes(bytes)
		} catch (_: IOException) {
			directory.deleteRecursively()
			return@withContext null
		}
		FileProvider.getUriForFile(
			this@shareAsFile, BuildConfig.APPLICATION_ID + ".provider", file
		) to mimeType
	}
	withContext(Dispatchers.Main.immediate) {
		if (attachment == null) {
			toast(R.string.error_saving_file)
		} else {
			shareUri(attachment.first, attachment.second)
		}
	}
}

fun Context.shareFile(file: File, mimeType: String) {
	getUriForFile(file)?.let {
		shareUri(it, mimeType)
	}
}

private fun Context.getUriForFile(file: File): Uri? = if (
	Build.VERSION.SDK_INT < Build.VERSION_CODES.N
) {
	Uri.fromFile(file)
} else {
	FileProvider.getUriForFile(
		this,
		BuildConfig.APPLICATION_ID + ".provider",
		file
	)
}

private fun Context.shareUri(uri: Uri, mimeType: String) {
	startIntentOrToast(Intent(Intent.ACTION_SEND).apply {
		putExtra(Intent.EXTRA_STREAM, uri)
		addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
		type = mimeType
	})
}
