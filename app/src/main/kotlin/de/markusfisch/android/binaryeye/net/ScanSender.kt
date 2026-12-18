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
import java.net.MalformedURLException
import java.net.URL
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

private const val READ_TIMEOUT_MS = 10_000
private const val RESPONSE_PREVIEW_LENGTH = 240
private const val MAX_REDIRECTS = 5
private const val MAX_PENDING_IMAGE_UPLOADS = 8
private val redirectCodes = setOf(
	HttpURLConnection.HTTP_MOVED_PERM,
	HttpURLConnection.HTTP_MOVED_TEMP,
	HttpURLConnection.HTTP_SEE_OTHER,
	307, // Temporary Redirect
	308 // Permanent Redirect
)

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

internal fun isExternalBrowserSendType(type: String) =
	type == SEND_TYPE_EXTERNAL_BROWSER

/** Test the URL of an external browser in the background, too. */
internal fun testSendType(type: String) =
	if (isExternalBrowserSendType(type)) SEND_TYPE_GET_ADD_CONTENT else type

internal fun shouldSendScanImage() = prefs.sendScanActive &&
		prefs.sendScanUrl.isNotEmpty() && isImageSendType(prefs.sendScanType)

/** Longest side of the camera image to send, or null for the full frame. */
internal fun scanImageMaxSize(type: String = prefs.sendScanType) =
	if (type == SEND_TYPE_POST_MULTIPART_SMALL_IMAGE) SMALL_SCAN_IMAGE_SIZE else null

// Send camera images one after another so they don't pile up in memory
// when the network is slow.
private val imageUploads = Dispatchers.IO.limitedParallelism(1)
private val imageUploadLimit = UploadLimit(MAX_PENDING_IMAGE_UPLOADS)

internal class UploadLimit(private val max: Int) {
	private val pending = AtomicInteger()

	fun tryAcquire() = if (pending.incrementAndGet() > max) {
		pending.decrementAndGet()
		false
	} else {
		true
	}

	fun release() {
		pending.decrementAndGet()
	}
}

/** Returns true if the scan was opened in an external browser. */
internal fun FragmentActivity.sendAsync(
	scan: Scan,
	url: String = prefs.sendScanUrl,
	type: String = prefs.sendScanType,
	image: ByteArray? = null,
	callback: (Int?, String?) -> Unit
): Boolean {
	if (isExternalBrowserSendType(type)) {
		return openUrl(addContent(url, scan.text))
	}
	val extras = mapOf(
		"deviceId" to prefs.sendScanDeviceId.trim()
	)
	withLocalNetworkPermission {
		// Public destinations remain accessible if permission is denied.
		val limited = image != null
		if (limited && !imageUploadLimit.tryAcquire()) {
			// Drop this scan rather than run out of memory.
			callback(null, null)
			return@withLocalNetworkPermission
		}
		CoroutineScope(Dispatchers.IO).launch(
			if (limited) imageUploads else Dispatchers.IO
		) {
			val response = try {
				scan.send(url, type, extras, image)
			} finally {
				if (limited) {
					imageUploadLimit.release()
				}
			} ?: return@launch
			withContext(Dispatchers.Main) {
				callback(response.code, response.body)
			}
		}
	}
	return false
}

internal fun Scan.send(
	url: String,
	type: String,
	extras: Map<String, String>,
	image: ByteArray?
): Response? = when (type) {
	SEND_TYPE_GET_ADD_CONTENT -> request(
		addContent(url, text)
	)

	SEND_TYPE_GET_QUERY_STRING -> request(
		buildUrl(url, asUrlArguments(extras))
	)

	SEND_TYPE_POST_FORM -> request(url) { con ->
		con.requestMethod = "POST"
		con.doOutput = true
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
		con.doOutput = true
		con.setRequestProperty("Content-Type", "application/json")
		con.outputStream.apply {
			write(asJson(extras).toString().toByteArray())
			close()
		}
	}

	SEND_TYPE_POST_MULTIPART_IMAGE,
	SEND_TYPE_POST_MULTIPART_SMALL_IMAGE -> request(url) { con ->
		val boundary = "BinaryEye-${UUID.randomUUID()}"
		val parts = multipartParts(getMap(extras), image, boundary)
		con.requestMethod = "POST"
		con.doOutput = true
		con.setRequestProperty(
			"Content-Type",
			"multipart/form-data; boundary=$boundary"
		)
		// Write the image as it is instead of copying it into one body.
		con.setFixedLengthStreamingMode(parts.sumOf { it.size.toLong() })
		con.outputStream.use { out -> parts.forEach { out.write(it) } }
	}

	else -> null
}

internal fun addContent(url: String, content: String) =
	url + content.urlEncode()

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

internal fun multipartParts(
	fields: Map<String, String>,
	jpeg: ByteArray?,
	boundary: String
): List<ByteArray> {
	val head = ByteArrayOutputStream().apply {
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
		}
	}.toByteArray()
	val tail = "${if (jpeg != null) "\r\n" else ""}--$boundary--\r\n".toByteArray()
	return listOfNotNull(head, jpeg, tail)
}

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
	var target = url
	var write = writer
	var redirects = 0
	while (true) {
		val (response, location) = connect(
			target,
			followRedirects && redirects < MAX_REDIRECTS,
			readTimeout,
			readSuccessBody,
			write
		)
		location ?: return response
		if (response.code == HttpURLConnection.HTTP_SEE_OTHER) {
			// The server has taken the request and points to a result.
			write = null
		}
		target = location
		++redirects
	}
}

/** Returns the response, or the location to send the request to next. */
private fun connect(
	url: String,
	followRedirects: Boolean,
	readTimeout: Int,
	readSuccessBody: Boolean,
	writer: ((HttpURLConnection) -> Any)?
): Pair<Response, String?> {
	var con: HttpURLConnection? = null
	return try {
		val target = URL(url)
		if (target.protocol != "http" && target.protocol != "https") {
			return Response(null, null) to null
		}
		con = target.openConnection() as HttpURLConnection
		con.connectTimeout = 5000
		con.readTimeout = readTimeout
		// HttpURLConnection would turn a POST into a GET without a body,
		// or fail because a streamed body can't be sent again.
		con.instanceFollowRedirects = false
		writer?.invoke(con)
		val code = con.responseCode
		if (code == -1) {
			return Response(null, null) to null
		}
		if (followRedirects) {
			redirectTarget(target, code, con.getHeaderField("Location"))?.let {
				return Response(code, null) to it
			}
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
		Response(code, body) to null
	} catch (e: IOException) {
		Response(null, e.message) to null
	} catch (e: SecurityException) {
		// Thrown if access to the local network is denied.
		Response(null, e.message) to null
	} finally {
		con?.disconnect()
	}
}

internal fun redirectTarget(from: URL, code: Int, location: String?): String? {
	if (location.isNullOrEmpty() || code !in redirectCodes) {
		return null
	}
	val to = try {
		URL(from, location)
	} catch (_: MalformedURLException) {
		return null
	}
	// Never downgrade to an unencrypted connection.
	return when (to.protocol) {
		"https" -> to.toString()
		"http" -> to.toString().takeIf { from.protocol == "http" }
		else -> null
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
): Response = request(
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
