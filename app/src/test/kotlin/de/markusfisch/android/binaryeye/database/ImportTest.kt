package de.markusfisch.android.binaryeye.database

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ImportTest {
	@get:Rule
	val files = TemporaryFolder()

	private val context = RuntimeEnvironment.getApplication()
	private lateinit var db: Database

	private val textScans = listOf(
		Scan(
			text = "Line one\nLine \"two\", with; delimiters",
			raw = null,
			format = BarcodeFormat.QRCode,
			errorCorrectionLevel = "M",
			version = "4",
			sequenceSize = 2,
			sequenceIndex = 1,
			sequenceId = "abc",
			dateTime = "2026-01-02 03:04:05:006",
			label = "Shopping, list",
			pinned = true
		),
		Scan(
			text = "=HYPERLINK(\"http://example.com\")",
			raw = null,
			format = BarcodeFormat.EAN13,
			country = "DE",
			addOn = "12",
			price = "1.99",
			issueNumber = "7",
			dateTime = "2026-01-03 03:04:05:006"
		)
	)

	@Before
	fun setUp() {
		db = Database().apply { open(context) }
	}

	@Test
	fun rollsBackWhenAnInsertFails() {
		val path = context.getDatabasePath(Database.FILE_NAME).path
		SQLiteDatabase.openDatabase(path, null, SQLiteDatabase.OPEN_READWRITE).use {
			it.execSQL(
				"""CREATE TRIGGER reject_ean BEFORE INSERT ON scans
					WHEN NEW.format = 'EAN13'
					BEGIN SELECT RAISE(ABORT, 'Test insert failure'); END"""
			)
		}

		assertThrows(SQLiteException::class.java) { db.importScans(textScans) }
		assertEquals(0, storedScans().size)
	}

	@Test
	fun roundTripsDatabaseWithBinaryContent() {
		val binary = Scan(
			text = "",
			raw = byteArrayOf(0, -1, 16),
			format = BarcodeFormat.DataMatrix,
			dateTime = "2026-01-04 03:04:05:006"
		)
		db.importScans(textScans + binary)
		val snapshot = snapshot()
		db.removeScans()

		val result = import(snapshot)

		assertEquals(3, result?.imported)
		assertEquals(0, result?.skipped)
		assertEquals((textScans + binary).keys(), storedScans().keys())
	}

	@Test
	fun preservesTextMatchingBinaryContentAsHex() {
		val text = textScans.first().copy(text = "00ff")
		val binary = text.copy(text = "", raw = byteArrayOf(0, -1))
		db.importScans(listOf(text, binary))
		val snapshot = snapshot()
		db.removeScans()

		val result = import(snapshot)

		assertEquals(2, result?.imported)
		assertEquals(0, result?.skipped)
	}

	@Test
	fun preservesDistinctRowsWithTheSameTimestampAndText() {
		val scan = textScans.first().copy(raw = byteArrayOf(1))
		val scans = listOf(
			scan,
			scan.copy(raw = byteArrayOf(2)),
			scan.copy(errorCorrectionLevel = "H")
		)
		assertEquals(3, db.importScans(scans))
		val snapshot = snapshot()
		db.removeScans()

		assertEquals(3, import(snapshot)?.imported)
		assertEquals(3, import(snapshot)?.skipped)
		assertEquals(
			scans.keys().sortedBy { it.toString() },
			storedScans().keys().sortedBy { it.toString() }
		)
	}

	@Test
	fun skipsScansThatUsersChangedSinceTheBackup() {
		val newLabel = "Renamed"
		val scan = textScans.first()
		assertEquals(1, db.importScans(listOf(scan)))
		val backup = snapshot()
		db.removeScans()
		assertEquals(
			1,
			db.importScans(
				listOf(scan.copy(label = newLabel, pinned = !scan.pinned, quantity = 3))
			)
		)

		val result = import(backup)

		assertEquals(0, result?.imported)
		assertEquals(1, result?.skipped)
		assertEquals(newLabel, storedScans().single().label)
	}

	@Test
	fun skipsScansAlreadyInHistory() {
		val binary = Scan(
			text = "",
			raw = byteArrayOf(0, -1),
			format = BarcodeFormat.Aztec,
			dateTime = "2026-01-05 03:04:05:006"
		)
		db.importScans(textScans + binary)
		val snapshot = snapshot()
		db.removeScans()
		db.importScans(textScans.take(1) + binary)

		val result = import(snapshot)

		assertEquals(1, result?.imported)
		assertEquals(2, result?.skipped)
		assertEquals((textScans + binary).keys(), storedScans().keys())
	}

	@Test
	fun importsOldDatabaseSchema() {
		val result = import(
			oldDatabase("('2020-01-01 00:00:00:000', 'old', 'QR_CODE')")
		)

		assertEquals(1, result?.imported)
		val scan = storedScans().single()
		assertEquals("old", scan.text)
		assertEquals(BarcodeFormat.QRCode, scan.format)
		assertEquals(-1, scan.sequenceSize)
	}

	@Test
	fun preservesLegacyMetadata() {
		val file = files.newFile("legacy.db")
		SQLiteDatabase.openOrCreateDatabase(file, null).use {
			it.execSQL(
				"""CREATE TABLE scans (
					_datetime DATETIME NOT NULL,
					content TEXT NOT NULL,
					format TEXT NOT NULL,
					version_number INTEGER,
					possible_country TEXT,
					upc_ean_extension TEXT,
					suggested_price TEXT,
					issue_number INTEGER)"""
			)
			it.execSQL(
				"""INSERT INTO scans VALUES
					('2020-01-01 00:00:00:000', 'old', 'QR_CODE', 4, 'DE', '12', '1.99', 7)"""
			)
		}

		assertEquals(1, import(file.readBytes())?.imported)

		val scan = storedScans().single()
		assertEquals("4", scan.version)
		assertEquals("DE", scan.country)
		assertEquals("12", scan.addOn)
		assertEquals("1.99", scan.price)
		assertEquals("7", scan.issueNumber)
	}

	@Test
	fun skipsInvalidRows() {
		val result = import(
			oldDatabase(
				"('2026-01-01 00:00:00:000', 'ok', 'QR_CODE')",
				"('2026-01-01 00:00:00:000', 'bad', 'NOPE')",
				"('2026-01-01 00:00:00:000', '', 'QR_CODE')",
				"('', 'no date', 'QR_CODE')"
			)
		)

		assertEquals(1, result?.imported)
		assertEquals(3, result?.skipped)
	}

	@Test
	fun rejectsOtherFiles() {
		db.importScans(textScans)
		val csv = db.getScansDetailed().use { it.exportCsv(",") }
		val noScans = files.newFile("other.db")
		SQLiteDatabase.openOrCreateDatabase(noScans, null).use {
			it.execSQL("CREATE TABLE notes (text TEXT)")
		}
		val otherFiles = listOf(
			ByteArray(0),
			"just some text".toByteArray(),
			csv.toByteArray(),
			"SQLite format 3\u0000 but not really a database".toByteArray(),
			noScans.readBytes()
		)
		for (bytes in otherFiles) {
			assertNull(String(bytes), import(bytes))
		}
		assertEquals(2, storedScans().size)
	}

	@Test
	fun previewWritesNothing() {
		db.importScans(textScans)
		val snapshot = snapshot()
		db.removeScans()

		val preview = preview(snapshot)

		assertEquals(2, preview?.count)
		assertEquals(0, preview?.skipped)
		assertEquals(0, storedScans().size)
	}

	@Test
	fun previewCountsRepeatedRowsOnce() {
		val row = "('2026-01-01 00:00:00:000', 'twice', 'QR_CODE')"
		val twice = oldDatabase(row, row)

		val preview = preview(twice)
		val result = import(twice)

		assertEquals(1, preview?.count)
		assertEquals(1, preview?.skipped)
		assertEquals(1, result?.imported)
		assertEquals(1, result?.skipped)
	}

	private fun snapshot(): ByteArray {
		val file = files.newFile()
		copyDatabaseSnapshot(
			context.getDatabasePath(Database.FILE_NAME).path,
			file
		)
		return file.readBytes()
	}

	// A database from before most columns were added.
	private fun oldDatabase(vararg rows: String): ByteArray {
		val file = File(files.root, "old-${System.nanoTime()}.db")
		SQLiteDatabase.openOrCreateDatabase(file, null).use {
			it.execSQL(
				"""CREATE TABLE scans (
					_id INTEGER PRIMARY KEY AUTOINCREMENT,
					_datetime DATETIME NOT NULL,
					content TEXT NOT NULL,
					format TEXT NOT NULL)"""
			)
			for (row in rows) {
				it.execSQL(
					"INSERT INTO scans (_datetime, content, format) VALUES $row"
				)
			}
		}
		return file.readBytes()
	}

	private class Outcome(val imported: Int, val skipped: Int)

	private fun preview(bytes: ByteArray) = openImport(bytes)?.use { it.preview(db) }

	// What the history screen does after the user confirms.
	private fun import(bytes: ByteArray): Outcome? = openImport(bytes)?.use {
		val preview = it.preview(db) ?: return null
		val imported = it.import(db, preview)
		Outcome(imported, preview.skipped + preview.count - imported)
	}

	private fun openImport(bytes: ByteArray): HistoryImport? = try {
		copyHistoryImport(bytes.inputStream(), files.root)
	} catch (_: IOException) {
		null
	}

	private fun storedScans(): List<Scan> = db.getScansDetailed().use {
		val scans = mutableListOf<Scan>()
		while (it.moveToNext()) {
			db.getScan(it.getLong(Database.SCANS_ID))?.let { scan ->
				scans.add(scan)
			}
		}
		scans
	}

	// Everything an export keeps; ids and derived values differ.
	// Database.getScan() reads NULL columns as "".
	private fun List<Scan>.keys() = map {
		listOf(
			it.dateTime, it.text, it.raw?.toHexString(), it.format,
			it.label.orEmpty(), it.pinned, it.quantity, it.errorCorrectionLevel.orEmpty(),
			it.version.orEmpty(), it.sequenceSize, it.sequenceIndex,
			it.sequenceId, it.country.orEmpty(), it.addOn.orEmpty(),
			it.price.orEmpty(), it.issueNumber.orEmpty()
		)
	}.sortedBy { it[0] as String }
}
