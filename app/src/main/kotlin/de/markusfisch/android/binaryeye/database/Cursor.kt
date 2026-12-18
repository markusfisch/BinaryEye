package de.markusfisch.android.binaryeye.database

import android.database.Cursor
import de.markusfisch.android.binaryeye.content.parsedContentTypeFromName
import de.markusfisch.android.binaryeye.zxingcpp.migrateBarcodeFormatName
import de.markusfisch.android.zxingcpp.ZxingCpp
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat

fun Cursor.getInt(name: String): Int {
	val idx = getColumnIndex(name)
	return if (idx < 0) 0 else getInt(idx)
}

fun Cursor.getLong(name: String): Long {
	val idx = getColumnIndex(name)
	return if (idx < 0) 0L else getLong(idx)
}

fun Cursor.getString(name: String): String {
	val idx = getColumnIndex(name)
	return if (idx < 0) "" else getString(idx) ?: ""
}

fun Cursor.getBlob(name: String): ByteArray? {
	val idx = getColumnIndex(name)
	return if (idx < 0) null else getBlob(idx)
}

fun Cursor.getBitMatrix(
	widthName: String,
	heightName: String,
	dataName: String
): ZxingCpp.BitMatrix? {
	val width = getInt(widthName)
	val height = getInt(heightName)
	val data = getBlob(dataName)
	return if (width > 0 && height > 0 && data != null) {
		ZxingCpp.BitMatrix(width, height, data)
	} else {
		null
	}
}

// Reads a scan from the history or from an imported database.
// Columns missing from older database versions fall back to defaults.
internal fun Cursor.toScan(): Scan? {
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
		id = getLong(Database.SCANS_ID),
		label = getStringOrNull(Database.SCANS_NAME),
		pinned = getIntOrDefault(Database.SCANS_PINNED, 0) != 0,
		contentType = parsedContentTypeFromName(
			getStringOrNull(Database.SCANS_CONTENT_TYPE)
		),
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
