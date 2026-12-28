package de.markusfisch.android.binaryeye.actions.web

import android.content.Context
import de.markusfisch.android.binaryeye.R
import de.markusfisch.android.binaryeye.actions.Action
import de.markusfisch.android.binaryeye.content.EmvQrParser
import de.markusfisch.android.binaryeye.content.Gs1Parser
import de.markusfisch.android.binaryeye.content.openUrl

object WebAction : Action() {
	private const val PREFIX = "URL:"

	// QR codes often have upper case links because those need less space.
	private val colloquialRegex =
		"^($PREFIX[ ]*)*(http[s]*://)*[A-Za-z0-9.-]{3,}\\.[A-Za-z]{2,}[^ \t\r\n]*$"
			.toRegex(RegexOption.IGNORE_CASE)

	// With a scheme, it's a link even if the host isn't a domain name but
	// an IP address or the name of a machine in the local network.
	private val schemeRegex = "^($PREFIX[ ]*)?https?://[^/ \t\r\n][^ \t\r\n]*$"
		.toRegex(RegexOption.IGNORE_CASE)

	private val startsWithScheme = "^[a-z][a-z0-9+.-]*://".toRegex(RegexOption.IGNORE_CASE)

	override val iconResId: Int = R.drawable.ic_action_open
	override val titleResId: Int = R.string.open_website

	override fun canExecuteOn(data: ByteArray): Boolean {
		val url = String(data).trim()
		// Payment codes may contain something that looks like a host name.
		return (url.matches(colloquialRegex) || url.matches(schemeRegex)) &&
				EmvQrParser.parse(url) == null
	}

	// The same goes for GS1 data.
	override fun canExecuteOn(data: ByteArray, format: String?): Boolean =
		canExecuteOn(data) && Gs1Parser.parse(String(data), format) == null

	override suspend fun execute(context: Context, data: ByteArray): Boolean {
		var url = String(data).trim()
		if (url.startsWith(PREFIX, ignoreCase = true)) {
			url = url.substring(PREFIX.length).trim()
		}
		if (!url.contains(startsWithScheme)) {
			url = "http://${url}"
		}
		return context.openUrl(url)
	}
}
