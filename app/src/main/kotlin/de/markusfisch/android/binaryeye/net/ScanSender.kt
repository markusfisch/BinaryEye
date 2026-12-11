package de.markusfisch.android.binaryeye.net

import androidx.fragment.app.FragmentActivity
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.camera.SMALL_SCAN_IMAGE_SIZE
import de.markusfisch.android.binaryeye.content.openUrl
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.binaryeye.fragment.withLocalNetworkPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

private const val READ_TIMEOUT_MS = 10_000
private const val RESPONSE_PREVIEW_LENGTH = 240

private const val SEND_TYPE_GET_ADD_CONTENT = "0"
private const val SEND_TYPE_GET_QUERY_STRING = "1"
private const val SEND_TYPE_POST_FORM = "2"
private const val SEND_TYPE_POST_JSON = "3"
private const val SEND_TYPE_EXTERNAL_BROWSER = "4"
private const val SEND_TYPE_POST_MULTIPART_IMAGE = "5"
private const val SEND_TYPE_POST_MULTIPART_SMALL_IMAGE = "6"

internal fun isImageSendType(type: String) =
	type == SEND_TYPE_POST_MULTIPART_IMAGE ||
			type == SEND_TYPE_POST_MULTIPART_SMALL_IMAGE

internal fun shouldSendScanImage() = prefs.sendScanActive &&
		prefs.sendScanUrl.isNotEmpty() && isImageSendType(prefs.sendScanType)

/** Longest side of the camera image to send, or null for the full frame. */
internal fun scanImageMaxSize(type: String = prefs.sendScanType) =
	if (type == SEND_TYPE_POST_MULTIPART_SMALL_IMAGE) SMALL_SCAN_IMAGE_SIZE else null

internal fun FragmentActivity.sendAsync(
	scan: Scan,
	url: String = prefs.sendScanUrl,
	type: String = prefs.sendScanType,
	image: ByteArray? = null,
	callback: (Int?, String?) -> Unit
) {
	val extras = mapOf(
		"deviceId" to prefs.sendScanDeviceId.trim()
	)
	if (type == SEND_TYPE_EXTERNAL_BROWSER) {
		openUrl(buildUrl(url, scan.asUrlArguments(extras)))
		return
	}
	withLocalNetworkPermission {
		// Public destinations remain accessible if permission is denied.
		CoroutineScope(Dispatchers.IO).launch(Dispatchers.IO) {
			val response = scan.send(url, type, extras, image) ?: return@launch
			withContext(Dispatchers.Main) {
				callback(response.code, response.body)
			}
		}
	}
}

private fun Scan.send(
	url: String,
	type: String,
	extras: Map<String, String>,
	image: ByteArray?
): Response? = when (type) {
	SEND_TYPE_GET_ADD_CONTENT -> request(
		url + text.urlEncode()
	)

	SEND_TYPE_GET_QUERY_STRING -> request(
		buildUrl(url, asUrlArguments(extras))
	)

	SEND_TYPE_POST_FORM -> request(url) { con ->
		con.requestMethod = "POST"
		con.setRequestProperty(
			"Content-Type",
			"application/x-www-form-urlencoded"
		)
		con.outputStream.apply {
			write(asUrlArguments(extras).toByteArray())
			close()
		}
	}

	SEND_TYPE_POST_JSON -> request(url) { con ->
		con.requestMethod = "POST"
		con.setRequestProperty("Content-Type", "application/json")
		con.outputStream.apply {
			write(asJson(extras).toString().toByteArray())
			close()
		}
	}

	SEND_TYPE_POST_MULTIPART_IMAGE,
	SEND_TYPE_POST_MULTIPART_SMALL_IMAGE -> request(
		url,
		// A redirect would need the whole body to be sent again.
		followRedirects = image == null
	) { con ->
		val boundary = "BinaryEye-${UUID.randomUUID()}"
		val payload = multipartBody(getMap(extras), image, boundary)
		con.requestMethod = "POST"
		con.setRequestProperty(
			"Content-Type",
			"multipart/form-data; boundary=$boundary"
		)
		con.setFixedLengthStreamingMode(payload.size)
		con.outputStream.use { it.write(payload) }
	}

	else -> null
}

internal fun buildUrl(url: String, arguments: String): String {
	if (arguments.isEmpty()) {
		return url
	}
	val base = url.substringBefore('#')
	val separator = when {
		'?' !in base -> "?"
		base.endsWith("?") || base.endsWith("&") -> ""
		else -> "&"
	}
	return base + separator + arguments + url.substring(base.length)
}

private fun Scan.asUrlArguments(
	extras: Map<String, String>
): String = getMap(extras).map { (k, v) ->
	"${k}=${v.urlEncode()}"
}.joinToString("&")

internal fun Scan.asJson(
	extras: Map<String, String>
) = JSONObject().apply {
	getMap(extras).forEach { (k, v) -> put(k, v) }
}

internal fun multipartBody(
	fields: Map<String, String>,
	jpeg: ByteArray?,
	boundary: String
): ByteArray = ByteArrayOutputStream().apply {
	fun writeLine(line: String = "") = write("$line\r\n".toByteArray())
	fields.forEach { (name, value) ->
		writeLine("--$boundary")
		writeLine("Content-Disposition: form-data; name=\"$name\"")
		writeLine()
		writeLine(value)
	}
	if (jpeg != null) {
		writeLine("--$boundary")
		writeLine(
			"Content-Disposition: form-data; name=\"image\"; filename=\"scan.jpg\""
		)
		writeLine("Content-Type: image/jpeg")
		writeLine()
		write(jpeg)
		writeLine()
	}
	writeLine("--$boundary--")
}.toByteArray()

private fun Scan.getMap(extras: Map<String, String>): Map<String, String> = (mapOf(
	"content" to text,
	"raw" to raw?.toHexString(),
	"format" to format.name,
	"errorCorrectionLevel" to errorCorrectionLevel,
	"version" to version,
	"sequenceSize" to sequenceSize.toString(),
	"sequenceIndex" to sequenceIndex.toString(),
	"sequenceId" to sequenceId,
	"country" to country,
	"addOn" to addOn,
	"price" to price,
	"issueNumber" to issueNumber,
	"timestamp" to dateTime,
) + extras).filterNullValues()

private fun Map<String, String?>.filterNullValues() =
	filterValues { it != null }.mapValues { it.value as String }

private fun request(
	url: String,
	followRedirects: Boolean = true,
	readTimeout: Int = READ_TIMEOUT_MS,
	readSuccessBody: Boolean = true,
	writer: ((HttpURLConnection) -> Any)? = null
): Response {
	var con: HttpURLConnection? = null
	return try {
		val target = URL(url)
		if (target.protocol != "http" && target.protocol != "https") {
			return Response(null, null)
		}
		con = target.openConnection() as HttpURLConnection
		con.connectTimeout = 5000
		con.readTimeout = readTimeout
		con.instanceFollowRedirects = followRedirects
		writer?.invoke(con)
		val code = con.responseCode
		if (code == -1) {
			return Response(null, null)
		}
		val body = try {
			when {
				code >= 400 -> con.errorStream?.readHead(readTimeout)
				code in 200..299 && !readSuccessBody -> null
				else -> con.inputStream.readHead(readTimeout)
			}
		} catch (e: IOException) {
			e.message
		}
		Response(code, body)
	} catch (e: IOException) {
		Response(null, e.message)
	} finally {
		con?.disconnect()
	}
}

private fun InputStream.readHead(timeout: Int): String = InputStreamReader(this).use { reader ->
	val deadline = System.nanoTime() + timeout * 1_000_000L
	val preview = StringBuilder()
	repeat(RESPONSE_PREVIEW_LENGTH) {
		val character = reader.read()
		if (character == -1 || System.nanoTime() - deadline >= 0) {
			return@use preview.toString()
		}
		if (character != '\r'.code && character != '\n'.code) {
			preview.append(character.toChar())
		}
	}
	preview.toString()
}

internal data class Response(val code: Int?, val body: String?)

internal fun postScanCallback(
	url: String,
	payload: String,
	readTimeout: Int = READ_TIMEOUT_MS
): Response = try {
	request(
		url,
		followRedirects = false,
		readTimeout = readTimeout,
		readSuccessBody = false
	) { con ->
		con.requestMethod = "POST"
		con.doOutput = true
		con.useCaches = false
		con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
		con.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
	}
} catch (e: SecurityException) {
	Response(null, e.message)
}
