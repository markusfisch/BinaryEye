package de.markusfisch.android.binaryeye.database

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import de.markusfisch.android.binaryeye.zxingcpp.migrateBarcodeFormatName
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

// Scans that are not in the history yet, and how many rows were left out
// because they are already there or cannot be read.
class ImportPreview(val scans: List<Scan>, val skipped: Int)

// Reads a database file written by the history export.
// Writes nothing; pass the scans to importScans() to save them.
fun Database.previewImport(
	inputStream: InputStream,
	tempDir: File
): ImportPreview? = try {
	readScans(inputStream, tempDir)?.let { rows ->
		val newScans = filterNewScans(rows.filterNotNull())
		ImportPreview(newScans, rows.size - newScans.size)
	}
} catch (_: IOException) {
	null
} catch (_: SQLiteException) {
	null
}

// Returns one entry per row, null for rows that cannot be read.
private fun readScans(inputStream: InputStream, tempDir: File): List<Scan?>? {
	val header = ByteArray(SQLITE_HEADER.size)
	DataInputStream(inputStream).readFully(header)
	if (!header.contentEquals(SQLITE_HEADER)) {
		return null
	}
	val file = File.createTempFile("history-import-", ".db", tempDir)
	try {
		file.outputStream().use {
			it.write(header)
			inputStream.copyTo(it)
		}
		SQLiteDatabase.openDatabase(
			file.path,
			null,
			SQLiteDatabase.OPEN_READONLY
		).use { source ->
			source.rawQuery("SELECT * FROM ${Database.SCANS}", null).use {
				val rows = mutableListOf<Scan?>()
				while (it.moveToNext()) {
					rows.add(it.toImportedScan())
				}
				return rows
			}
		}
	} finally {
		SQLiteDatabase.deleteDatabase(file)
	}
}

// Columns missing from older database versions fall back to defaults.
private fun Cursor.toImportedScan(): Scan? {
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
		pinned = getIntOrDefault(Database.SCANS_PINNED, 0) != 0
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
