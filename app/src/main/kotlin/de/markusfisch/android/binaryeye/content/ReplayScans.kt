package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.database.Scan
import java.util.UUID

// Hands the parts of a sequence to the decode screen. The parts can
// be too big for an Intent, because each one holds its whole symbol.
object ReplayScans {
	// Only a few screens can be open at once.
	private const val MAX_ENTRIES = 4

	private val entries = object : LinkedHashMap<String, List<Scan>>() {
		override fun removeEldestEntry(
			eldest: MutableMap.MutableEntry<String, List<Scan>>?
		) = size > MAX_ENTRIES
	}

	@Synchronized
	fun put(scans: List<Scan>): String {
		val key = UUID.randomUUID().toString()
		entries[key] = scans
		return key
	}

	// Returns an empty list if the process was restarted meanwhile.
	@Synchronized
	fun get(key: String?): List<Scan> = key?.let { entries[it] }.orEmpty()

	@Synchronized
	fun remove(key: String?) {
		key?.let { entries.remove(it) }
	}
}
