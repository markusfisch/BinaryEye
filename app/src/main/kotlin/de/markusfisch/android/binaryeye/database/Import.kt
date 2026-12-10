package de.markusfisch.android.binaryeye.database

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import de.markusfisch.android.binaryeye.zxingcpp.migrateBarcodeFormatName
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import java.io.Closeable
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.BitSet

internal fun copyHistoryImport(
	inputStream: InputStream,
	tempDir: File
): HistoryImport? {
	var temporary: File? = null
	var complete = false
	try {
		val source = inputStream.use { input ->
			val header = ByteArray(SQLITE_HEADER.size)
			DataInputStream(input).readFully(header)
			if (!header.contentEquals(SQLITE_HEADER)) {
				return null
			}
			val file = File.createTempFile("history-import-", ".db", tempDir)
			temporary = file
			file.outputStream().use {
				it.write(header)
				input.copyTo(it)
			}
			HistoryImport(file)
		}
		complete = true
		return source
	} finally {
		if (!complete) {
			temporary?.let(SQLiteDatabase::deleteDatabase)
		}
	}
}

internal class HistoryImport(private val file: File) : Closeable {
	class Preview(internal val rows: BitSet, val skipped: Int) {
		val count: Int = rows.cardinality()
	}

	fun preview(target: Database): Preview? = try {
		readRows { target.previewImport(it) }
	} catch (_: SQLiteException) {
		null
	}

	fun import(target: Database, preview: Preview): Int = readRows { rows ->
		target.importScans(
			rows.filterIndexed { index, _ -> preview.rows[index] }
				.filterNotNull().asIterable()
		)
	}

	override fun close() {
		SQLiteDatabase.deleteDatabase(file)
	}

	private fun <T> readRows(block: (Sequence<Scan?>) -> T): T =
		SQLiteDatabase.openDatabase(
			file.path,
			null,
			SQLiteDatabase.OPEN_READONLY
		).use { source ->
			// Both passes use the same order on the private, read-only snapshot.
			source.rawQuery(
				"SELECT * FROM ${Database.SCANS} ORDER BY ${Database.SCANS_DATETIME}, rowid",
				null
			).use { cursor ->
				block(sequence {
					while (cursor.moveToNext()) {
						yield(cursor.toImportedScan())
					}
				})
			}
		}
}

// Columns missing from older database versions fall back to defaults.
internal fun Cursor.toImportedScan(): Scan? {
	val text = getString(Database.SCANS_TEXT)
	val raw = getBlob(Database.SCANS_RAW)
	val format = getString(Database.SCANS_FORMAT).toBarcodeFormat()
	val dateTime = getString(Database.SCANS_DATETIME).ifEmpty { null }
	if ((text.isEmpty() && raw == null) || format == null || dateTime == null) {
		return null
	}
	return Scan(
		text = text,
		raw = raw,
		format = format,
		errorCorrectionLevel = getStringOrNull(
			Database.SCANS_ERROR_CORRECTION_LEVEL
		),
		version = getStringOrNull(Database.SCANS_VERSION, Database.SCANS_VERSION_NUMBER),
		dataMask = getIntOrDefault(Database.SCANS_DATA_MASK, -1),
		symbol = getBitMatrix(
			Database.SCANS_SYMBOL_WIDTH,
			Database.SCANS_SYMBOL_HEIGHT,
			Database.SCANS_SYMBOL_DATA
		),
		sequenceSize = getIntOrDefault(Database.SCANS_SEQUENCE_SIZE, -1),
		sequenceIndex = getIntOrDefault(Database.SCANS_SEQUENCE_INDEX, -1),
		sequenceId = getString(Database.SCANS_SEQUENCE_ID),
		country = getStringOrNull(
			Database.SCANS_GTIN_COUNTRY,
			Database.SCANS_POSSIBLE_COUNTRY
		),
		addOn = getStringOrNull(
			Database.SCANS_GTIN_ADD_ON,
			Database.SCANS_UPC_EAN_EXTENSION
		),
		price = getStringOrNull(
			Database.SCANS_GTIN_PRICE,
			Database.SCANS_SUGGESTED_PRICE
		),
		issueNumber = getStringOrNull(
			Database.SCANS_GTIN_ISSUE_NUMBER,
			Database.SCANS_ISSUE_NUMBER
		),
		dateTime = dateTime,
		label = getStringOrNull(Database.SCANS_NAME),
		pinned = getIntOrDefault(Database.SCANS_PINNED, 0) != 0,
		quantity = getIntOrDefault(Database.SCANS_QUANTITY, 1).coerceAtLeast(1)
	)
}

// Keeps NULL and "" apart so a database import restores rows exactly.
private fun Cursor.getStringOrNull(name: String, legacyName: String? = null): String? {
	var idx = getColumnIndex(name)
	if (idx < 0 && legacyName != null) {
		idx = getColumnIndex(legacyName)
	}
	return if (idx < 0 || isNull(idx)) null else getString(idx)
}

private fun Cursor.getIntOrDefault(name: String, default: Int): Int {
	val idx = getColumnIndex(name)
	return if (idx < 0 || isNull(idx)) default else getInt(idx)
}

private fun String.toBarcodeFormat(): BarcodeFormat? = try {
	BarcodeFormat.valueOf(migrateBarcodeFormatName())
} catch (_: IllegalArgumentException) {
	null
}

private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray()
