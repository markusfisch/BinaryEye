package de.markusfisch.android.binaryeye.net

import android.net.Uri
import androidx.core.net.toUri

private const val SCHEME = "binaryeye"
private const val HOSTNAME = "markusfisch.de"
private const val ENCODE_PATH = "encode"

fun isScanDeeplink(text: String) = listOf(
	"$SCHEME://scan",
	"http://$HOSTNAME/BinaryEye",
	"https://$HOSTNAME/BinaryEye"
).any { text.startsWith(it) }

fun isContinuousScanDeeplink(text: String) =
	isScanDeeplink(text) &&
			text.toUri().getQueryParameter("continuous") == "true"

// Custom schemes don't need to have a host.
fun returnTargetLabel(template: String): String? = template.toUri().run {
	host?.ifEmpty { null } ?: scheme
}

fun isHttpCallback(url: String): Boolean = try {
	val uri = java.net.URI(url)
	(uri.scheme == "https" || uri.scheme == "http") &&
			!uri.host.isNullOrEmpty() && uri.rawUserInfo == null &&
			uri.rawFragment == null && (uri.port == -1 || uri.port in 1..65535)
} catch (_: java.net.URISyntaxException) {
	false
}

fun isEncodeDeeplink(text: String) = listOf(
	"$SCHEME://$ENCODE_PATH",
	"http://$HOSTNAME/$ENCODE_PATH",
	"https://$HOSTNAME/$ENCODE_PATH"
).any { text.startsWith(it) }

fun createEncodeDeeplink(format: String, content: String): String =
	createEncodeDeeplink(format, "content", content)

fun createEncodeDeeplink(format: String, content: ByteArray): String =
	createEncodeDeeplink(format, "raw", content.toHexString())

private fun createEncodeDeeplink(format: String, parameter: String, content: String): String {
	return Uri.Builder()
		.scheme("https")
		.authority(HOSTNAME)
		.appendPath(ENCODE_PATH)
		.appendQueryParameter("format", format)
		.appendQueryParameter(parameter, content)
		.build()
		.toString()
}
