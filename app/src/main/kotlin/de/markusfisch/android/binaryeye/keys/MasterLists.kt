package de.markusfisch.android.binaryeye.keys

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.VisibleForTesting
import androidx.core.util.writeBytes
import de.markusfisch.android.binaryeye.R
import org.bouncycastle.cert.X509CertificateHolder
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

enum class MasterListUpdate(val messageResId: Int) {
	UPDATED(R.string.master_list_updated),
	UP_TO_DATE(R.string.master_list_up_to_date),
	UNTRUSTED(R.string.master_list_untrusted),
	FAILED(R.string.master_list_failed)
}

// The German list is only downloaded if it's needed. The app just comes with
// the German issuers, which are required to trust that list.
// Other lists only exist if somebody has imported them.
class MasterLists(private val context: Context) {
	private val directory = File(context.noBackupFilesDir, "master_lists")
	private val germanFile = File(directory, "german.ml")

	fun german(): MasterList? {
		cachedGerman?.let { return it }
		return synchronized(MasterLists) {
			cachedGerman ?: read(germanFile)?.also { cachedGerman = it }
		}
	}

	// A new list doesn't need to be downloaded for every unknown issuer.
	fun isOutdated(now: Long = System.currentTimeMillis()) =
		german() == null ||
				// Also if the clock was wrong the last time.
				now - germanFile.lastModified() !in 0 until UPDATE_INTERVAL

	fun imported(): Map<String, MasterList> = directory.listFiles().orEmpty()
		.filter { it.name.endsWith(IMPORTED_SUFFIX) }
		.sortedBy { it.name }
		.mapNotNull { file -> read(file)?.let { file.name to it } }
		.toMap()

	fun issuers(): List<X509CertificateHolder> {
		cachedIssuers?.let { return it }
		return synchronized(MasterLists) {
			cachedIssuers ?: (listOfNotNull(german()) + imported().values)
				.flatMap { it.certificates }
				.plus(context.loadCertificateAssets(ISSUERS_ASSET))
				.distinct()
				.also { cachedIssuers = it }
		}
	}

	private fun read(file: File) = runCatching {
		MasterList.of(AtomicFile(file).readFully())
	}.getOrNull()

	// Never goes back to an older list.
	@Throws(IOException::class)
	fun replaceGerman(list: MasterList): MasterListUpdate =
		synchronized(MasterLists) {
			val current = german()
			val trusted = context.loadCertificateAssets(ISSUERS_ASSET) +
					current?.certificates.orEmpty()
			when {
				!list.isTrustedBy(trusted) -> MasterListUpdate.UNTRUSTED
				current != null && list.date <= current.date ->
					MasterListUpdate.UP_TO_DATE

				else -> {
					write(germanFile, list)
					// An imported list may be older than the current one.
					germanFile.setLastModified(list.date.time)
					MasterListUpdate.UPDATED
				}
			}
		}

	// The list of the same signer gets replaced.
	@Throws(IOException::class)
	fun import(list: MasterList) = write(
		File(
			directory,
			list.signer.fingerprint().replace(" ", "") + IMPORTED_SUFFIX
		),
		list
	)

	fun remove(name: String) {
		AtomicFile(File(directory, name)).delete()
		clearCache()
	}

	private fun write(file: File, list: MasterList) {
		directory.mkdirs()
		AtomicFile(file).writeBytes(list.encoded)
		clearCache()
	}

	fun update(): MasterListUpdate = try {
		readKeys(download())
			.filterIsInstance<KeyItem.Issuers>()
			.firstOrNull()
			?.let { replaceGerman(it.masterList) }
			?.also {
				if (it != MasterListUpdate.UNTRUSTED) {
					germanFile.setLastModified(System.currentTimeMillis())
				}
			}
			?: MasterListUpdate.FAILED
	} catch (_: IOException) {
		MasterListUpdate.FAILED
	}

	companion object {
		private const val ISSUERS_ASSET = "issuer_certificates"
		private const val IMPORTED_SUFFIX = ".imported.ml"
		private val UPDATE_INTERVAL = TimeUnit.DAYS.toMillis(30)

		// Tests must not access the network.
		@VisibleForTesting
		internal var download: () -> ByteArray = ::downloadGermanMasterList

		@Volatile
		private var cachedGerman: MasterList? = null

		@Volatile
		private var cachedIssuers: List<X509CertificateHolder>? = null

		private fun clearCache() = synchronized(this) {
			cachedGerman = null
			cachedIssuers = null
		}
	}
}

// The list is signed, so it doesn't matter how it gets here.
const val MASTER_LIST_HOST = "www.bsi.bund.de"
private const val MASTER_LIST_URL = "https://$MASTER_LIST_HOST/" +
		"SharedDocs/Downloads/DE/BSI/ElekAusweise/CSCA/" +
		"GermanMasterList.zip?__blob=publicationFile"
private const val TIMEOUT = 20_000

private fun downloadGermanMasterList(): ByteArray {
	val connection = URL(MASTER_LIST_URL).openConnection() as HttpURLConnection
	return try {
		connection.connectTimeout = TIMEOUT
		connection.readTimeout = TIMEOUT
		// The default would tell the model of the device. Nobody needs to know
		// the app either.
		connection.setRequestProperty("User-Agent", "Android")
		if (connection.responseCode != HttpURLConnection.HTTP_OK) {
			throw IOException("HTTP ${connection.responseCode}")
		}
		connection.inputStream.use { it.readBytesOrThrow(MAX_KEY_FILE_SIZE) }
	} finally {
		connection.disconnect()
	}
}
