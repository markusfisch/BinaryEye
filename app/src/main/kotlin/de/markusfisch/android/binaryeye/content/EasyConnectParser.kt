package de.markusfisch.android.binaryeye.content

data class EasyConnectDevice(
	val information: String?,
	val macAddress: String?,
	val channels: String?,
	val version: String?,
	val publicKey: String
)

/** Parses the codes of devices that can be added to a Wi-Fi network with
 * Wi-Fi Easy Connect (DPP). */
object EasyConnectParser {
	private const val PREFIX = "DPP:"

	private val fieldRegex = Regex("([A-Z]):(.+)")
	private val macAddressRegex = Regex("[0-9A-Fa-f]{12}")

	fun parse(s: String): EasyConnectDevice? {
		val text = s.trim()
		if (!text.startsWith(PREFIX)) {
			return null
		}
		// Unknown fields have to be ignored.
		val fields = text.substring(PREFIX.length)
			.split(';')
			.mapNotNull { fieldRegex.matchEntire(it)?.destructured }
			.associate { (key, value) -> key to value }
		return EasyConnectDevice(
			information = fields["I"],
			macAddress = fields["M"]?.let {
				if (it.matches(macAddressRegex)) {
					it.chunked(2).joinToString(":")
				} else {
					it
				}
			},
			channels = fields["C"],
			version = fields["V"],
			publicKey = fields["K"] ?: return null
		)
	}
}
