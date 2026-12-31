package de.markusfisch.android.binaryeye.keys

import android.content.Context
import android.util.AtomicFile
import androidx.core.util.writeBytes
import de.markusfisch.android.binaryeye.R
import org.bouncycastle.cert.X509CertificateHolder
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class MasterListUpdate(val messageResId: Int) {
	UPDATED(R.string.master_list_updated),
	UP_TO_DATE(R.string.master_list_up_to_date),
	UNTRUSTED(R.string.master_list_untrusted),
	FAILED(R.string.master_list_failed)
}

// The German list comes with the app and can be replaced by a newer one.
// Other lists only exist if somebody has imported them.
class MasterLists(private val context: Context) {
	private val directory = File(context.noBackupFilesDir, "master_lists")
	private val updateFile = File(directory, "german.ml")

	fun german(): MasterList {
		cachedGerman?.let { return it }
		return synchronized(MasterLists) {
			cachedGerman ?: loadGerman().also { cachedGerman = it }
		}
	}

	// A new version of the app may come with a newer list.
	private fun loadGerman(): MasterList = listOfNotNull(
		context.assets.open(ASSET).use { MasterList.of(it.readBytes()) },
		read(updateFile)
	).maxByOrNull { it.date }!!

	fun imported(): Map<String, MasterList> = directory.listFiles().orEmpty()
		.filter { it.name.endsWith(IMPORTED_SUFFIX) }
		.sortedBy { it.name }
		.mapNotNull { file -> read(file)?.let { file.name to it } }
		.toMap()

	fun issuers(): List<X509CertificateHolder> {
		cachedIssuers?.let { return it }
		return synchronized(MasterLists) {
			cachedIssuers ?: (listOf(german()) + imported().values)
				.flatMap { it.certificates }
				.distinct()
				.also { cachedIssuers = it }
		}
	}

	private fun read(file: File) = runCatching {
		MasterList.of(AtomicFile(file).readFully())
	}.getOrNull()

	// Never goes back to an older list.
	@Throws(IOException::class)
	fun replaceGerman(list: MasterList): MasterListUpdate {
		val current = german()
		return when {
			!list.isTrustedBy(current) -> MasterListUpdate.UNTRUSTED
			list.date <= current.date -> MasterListUpdate.UP_TO_DATE
			else -> {
				write(updateFile, list)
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

	fun update(
		download: () -> ByteArray = ::downloadGermanMasterList
	): MasterListUpdate = try {
		readKeys(download())
			.filterIsInstance<KeyItem.Issuers>()
			.firstOrNull()
			?.let { replaceGerman(it.masterList) }
			?: MasterListUpdate.FAILED
	} catch (_: IOException) {
		MasterListUpdate.FAILED
	}

	companion object {
		private const val ASSET = "DE_ML_2026-01-08-12-20-54.ml"
		private const val IMPORTED_SUFFIX = ".imported.ml"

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
