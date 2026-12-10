package de.markusfisch.android.binaryeye.database

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.database.sqlite.SQLiteOpenHelper
import androidx.core.database.sqlite.transaction
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.binaryeye.content.ParsedContentType
import de.markusfisch.android.binaryeye.content.parseData
import de.markusfisch.android.binaryeye.content.parsedContentTypeFromName
import de.markusfisch.android.binaryeye.io.writeExternalFile
import de.markusfisch.android.binaryeye.preference.Preferences
import de.markusfisch.android.binaryeye.zxingcpp.migrateBarcodeFormatName
import de.markusfisch.android.binaryeye.zxingcpp.oldToNewFormatNames
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import java.io.File
import java.io.IOException
import java.util.BitSet

class Database {
	private lateinit var db: SQLiteDatabase
	private lateinit var context: Context

	fun open(context: Context) {
		this.context = context.applicationContext
		db = OpenHelper(context).writableDatabase
		fillMissingContentTypes()
	}

	fun exportDatabase(fileName: String, query: String?): Boolean = try {
		val snapshot = File.createTempFile("history-export-", ".db", context.cacheDir)
		try {
			copyDatabaseSnapshot(
				db.path, snapshot, getWhereClause(query), getWhereArguments(query).orEmpty()
			)
			context.writeExternalFile(fileName, "application/vnd.sqlite3") { output ->
				snapshot.inputStream().use { it.copyTo(output) }
			}
		} finally {
			SQLiteDatabase.deleteDatabase(snapshot)
		}
	} catch (_: IOException) {
		false
	} catch (_: SQLiteException) {
		false
	}

	fun getScans(query: String? = null): Cursor = db.rawQuery(
		"""SELECT
			$SCANS_ID,
			$SCANS_PINNED,
			$SCANS_QUANTITY,
			$SCANS_DATETIME,
			$SCANS_NAME,
			$SCANS_TEXT,
			$SCANS_RAW,
			$SCANS_CONTENT_TYPE,
			$SCANS_FORMAT
			FROM $SCANS
			${getWhereClause(query)}
			ORDER BY $SCANS_PINNED DESC, $SCANS_DATETIME DESC
		""".trimMargin(), getWhereArguments(query)
	)

	fun getScansDetailed(query: String? = null): Cursor = db.rawQuery(
		"""SELECT
			$SCANS_ID,
			$SCANS_PINNED,
			$SCANS_QUANTITY,
			$SCANS_DATETIME,
			$SCANS_NAME,
			$SCANS_TEXT,
			$SCANS_RAW,
			$SCANS_FORMAT,
			$SCANS_ERROR_CORRECTION_LEVEL,
			$SCANS_VERSION,
			$SCANS_SEQUENCE_SIZE,
			$SCANS_SEQUENCE_INDEX,
			$SCANS_SEQUENCE_ID,
			$SCANS_GTIN_COUNTRY,
			$SCANS_GTIN_ADD_ON,
			$SCANS_GTIN_PRICE,
			$SCANS_GTIN_ISSUE_NUMBER,
			$SCANS_CONTENT_TYPE
			FROM $SCANS
			${getWhereClause(query)}
			ORDER BY $SCANS_PINNED DESC, $SCANS_DATETIME DESC
		""".trimMargin(), getWhereArguments(query)
	)

	private fun getWhereClause(
		query: String?,
		prefix: String = "WHERE"
	) = if (query?.isNotEmpty() == true) {
		"""$prefix $SCANS_TEXT LIKE ?
			OR $SCANS_NAME LIKE ?
			OR $SCANS_FORMAT LIKE ?"""
	} else {
		""
	}

	private fun getWhereArguments(
		query: String?
	) = if (query?.isNotEmpty() == true) {
		val instr = "%$query%"
		arrayOf(instr, instr, instr)
	} else {
		null
	}

	fun getScansDetailed(ids: LongArray): Cursor = db.rawQuery(
		"""SELECT
			$SCANS_ID,
			$SCANS_PINNED,
			$SCANS_QUANTITY,
			$SCANS_DATETIME,
			$SCANS_NAME,
			$SCANS_TEXT,
			$SCANS_RAW,
			$SCANS_FORMAT,
			$SCANS_ERROR_CORRECTION_LEVEL,
			$SCANS_VERSION,
			$SCANS_SEQUENCE_SIZE,
			$SCANS_SEQUENCE_INDEX,
			$SCANS_SEQUENCE_ID,
			$SCANS_GTIN_COUNTRY,
			$SCANS_GTIN_ADD_ON,
			$SCANS_GTIN_PRICE,
			$SCANS_GTIN_ISSUE_NUMBER,
			$SCANS_CONTENT_TYPE
			FROM $SCANS
			WHERE $SCANS_ID IN (${ids.joinToString(",")})
			ORDER BY $SCANS_PINNED DESC, $SCANS_DATETIME DESC
		""".trimMargin(), null
	)

	fun getScan(id: Long): Scan? = db.rawQuery(
		"""SELECT
			$SCANS_ID,
			$SCANS_PINNED,
			$SCANS_QUANTITY,
			$SCANS_DATETIME,
			$SCANS_NAME,
			$SCANS_TEXT,
			$SCANS_RAW,
			$SCANS_FORMAT,
			$SCANS_ERROR_CORRECTION_LEVEL,
			$SCANS_VERSION,
			$SCANS_DATA_MASK,
			$SCANS_SYMBOL_WIDTH,
			$SCANS_SYMBOL_HEIGHT,
			$SCANS_SYMBOL_DATA,
			$SCANS_SEQUENCE_SIZE,
			$SCANS_SEQUENCE_INDEX,
			$SCANS_SEQUENCE_ID,
			$SCANS_GTIN_COUNTRY,
			$SCANS_GTIN_ADD_ON,
			$SCANS_GTIN_PRICE,
			$SCANS_GTIN_ISSUE_NUMBER,
			$SCANS_CONTENT_TYPE
			FROM $SCANS
			WHERE $SCANS_ID = ?
		""".trimMargin(), arrayOf("$id")
	).use {
		if (it.moveToFirst()) {
			Scan(
				it.getString(SCANS_TEXT),
				it.getBlob(SCANS_RAW),
				BarcodeFormat.valueOf(
					it.getString(SCANS_FORMAT).migrateBarcodeFormatName()
				),
				it.getString(SCANS_ERROR_CORRECTION_LEVEL),
				it.getString(SCANS_VERSION),
				it.getInt(SCANS_DATA_MASK),
				it.getBitMatrix(
					SCANS_SYMBOL_WIDTH,
					SCANS_SYMBOL_HEIGHT,
					SCANS_SYMBOL_DATA
				),
				it.getInt(SCANS_SEQUENCE_SIZE),
				it.getInt(SCANS_SEQUENCE_INDEX),
				it.getString(SCANS_SEQUENCE_ID),
				it.getString(SCANS_GTIN_COUNTRY),
				it.getString(SCANS_GTIN_ADD_ON),
				it.getString(SCANS_GTIN_PRICE),
				it.getString(SCANS_GTIN_ISSUE_NUMBER),
				it.getString(SCANS_DATETIME),
				it.getLong(SCANS_ID),
				it.getString(SCANS_NAME),
				it.getInt(SCANS_PINNED) != 0,
				parsedContentTypeFromName(it.getString(SCANS_CONTENT_TYPE)),
				it.getInt(SCANS_QUANTITY)
			)
		} else {
			null
		}
	}

	fun insertScan(scan: Scan): Long {
		when (prefs.ignoreDuplicates()) {
			Preferences.Companion.IgnoreDuplicates.Consecutive -> {
				val id = getIdOfLastScan(
					scan.text,
					scan.raw,
					scan.format
				)
				if (id > 0L) {
					return id
				}
			}

			Preferences.Companion.IgnoreDuplicates.Any -> {
				val id = getIdOfScanByContent(scan.text, scan.raw, scan.format)
				if (id > 0L) {
					return id
				}
			}

			Preferences.Companion.IgnoreDuplicates.Count -> {
				val id = getIdOfScanByContent(scan.text, scan.raw, scan.format)
				if (id > 0L) {
					db.execSQL(
						"UPDATE $SCANS SET $SCANS_QUANTITY = $SCANS_QUANTITY + 1 WHERE $SCANS_ID = ?",
						arrayOf(id)
					)
					return id
				}
			}

			else -> Unit
		}
		return db.insert(SCANS, null, scan.toContentValues())
	}

	// Inserts all or nothing and skips scans that are already there.
	fun importScans(scans: Iterable<Scan>): Int = db.transaction {
		scans.count {
			!hasScan(it) && insertOrThrow(SCANS, null, it.toContentValues()) > 0
		}
	}

	// Input is ordered by timestamp, so only one timestamp's keys are needed.
	internal fun previewImport(scans: Sequence<Scan?>): HistoryImport.Preview {
		val rows = BitSet()
		val seen = HashSet<ImportKey>()
		var dateTime: String? = null
		var skipped = 0
		scans.forEachIndexed { index, scan ->
			if (scan != null && dateTime != scan.dateTime) {
				dateTime = scan.dateTime
				seen.clear()
			}
			if (scan != null && seen.add(scan.importKey()) && !hasScan(scan)) {
				rows.set(index)
			} else {
				skipped++
			}
		}
		return HistoryImport.Preview(rows, skipped)
	}

	private data class ImportKey(
		val scan: Scan,
		val symbolWidth: Int?,
		val symbolHeight: Int?,
		val symbolData: String?
	)

	// Only compare what was scanned, not what users changed later, so
	// importing an older backup doesn't duplicate renamed, pinned or
	// counted scans.
	private fun Scan.importKey() = ImportKey(
		copy(
			id = 0L,
			contentType = ParsedContentType.UNKNOWN,
			symbol = null,
			label = null,
			pinned = false,
			quantity = 1
		),
		symbol?.width,
		symbol?.height,
		symbol?.data?.toHexString()
	)

	private fun hasScan(scan: Scan): Boolean {
		val key = scan.importKey()
		return db.rawQuery(
			"""SELECT *
				FROM $SCANS
				WHERE $SCANS_DATETIME = ?
					AND $SCANS_FORMAT = ?
					AND $SCANS_TEXT = ?
			""".trimMargin(),
			arrayOf(scan.dateTime, scan.format.name, scan.text)
		).use { cursor ->
			while (cursor.moveToNext()) {
				if (cursor.toImportedScan()?.importKey() == key) {
					return@use true
				}
			}
			false
		}
	}

	private fun Scan.toContentValues() = ContentValues().apply {
		put(SCANS_DATETIME, dateTime)
		put(SCANS_TEXT, text)
		if (raw != null) {
			put(SCANS_RAW, raw)
		}
		put(SCANS_FORMAT, format.name)
		errorCorrectionLevel?.let {
			put(SCANS_ERROR_CORRECTION_LEVEL, it)
		}
		put(SCANS_VERSION, version)
		put(SCANS_DATA_MASK, dataMask)
		if (symbol != null) {
			put(SCANS_SYMBOL_WIDTH, symbol.width)
			put(SCANS_SYMBOL_HEIGHT, symbol.height)
			put(SCANS_SYMBOL_DATA, symbol.data)
		}
		put(SCANS_SEQUENCE_SIZE, sequenceSize)
		put(SCANS_SEQUENCE_INDEX, sequenceIndex)
		put(SCANS_SEQUENCE_ID, sequenceId)
		country?.let { put(SCANS_GTIN_COUNTRY, it) }
		addOn?.let { put(SCANS_GTIN_ADD_ON, it) }
		price?.let { put(SCANS_GTIN_PRICE, it) }
		issueNumber?.let { put(SCANS_GTIN_ISSUE_NUMBER, it) }
		label?.let { put(SCANS_NAME, it) }
		put(SCANS_PINNED, if (pinned) 1 else 0)
		put(SCANS_QUANTITY, quantity)
		put(
			SCANS_CONTENT_TYPE,
			getContentType(text, raw, format.name).name
		)
	}

	private fun getIdOfLastScan(
		content: String,
		raw: ByteArray?,
		format: BarcodeFormat
	): Long = db.rawQuery(
		"""SELECT
				$SCANS_ID,
				$SCANS_TEXT,
				$SCANS_RAW,
				$SCANS_FORMAT
				FROM $SCANS
				ORDER BY $SCANS_ID DESC
				LIMIT 1
			""".trimMargin(), null
	).use {
		if (it.count > 0 &&
			it.moveToFirst() &&
			it.getString(SCANS_TEXT) == content &&
			(raw == null || it.getBlob(SCANS_RAW)
				?.contentEquals(raw) == true) &&
			it.getString(SCANS_FORMAT) == format.name
		) {
			it.getLong(SCANS_ID)
		} else {
			0L
		}
	}

	private fun getIdOfScanByContent(
		content: String,
		raw: ByteArray?,
		format: BarcodeFormat
	): Long {
		val arguments = mutableListOf(content, format.name)
		val rawCondition = when {
			content.isNotEmpty() -> ""
			raw == null -> "AND $SCANS_RAW IS NULL"
			else -> {
				arguments.add(raw.toHexString().uppercase())
				"AND $SCANS_RAW IS NOT NULL AND hex($SCANS_RAW) = ?"
			}
		}
		return db.rawQuery(
			"""SELECT
				$SCANS_ID
				FROM $SCANS
				WHERE $SCANS_TEXT = ?
					AND $SCANS_FORMAT = ?
					$rawCondition
				LIMIT 1
			""".trimMargin(), arguments.toTypedArray()
		).use {
			if (it.moveToFirst()) {
				it.getLong(SCANS_ID)
			} else {
				0L
			}
		}
	}

	fun getQuantity(id: Long): Int = db.rawQuery(
		"SELECT $SCANS_QUANTITY FROM $SCANS WHERE $SCANS_ID = ?",
		arrayOf("$id")
	).use {
		if (it.moveToFirst()) it.getInt(0) else 0
	}

	fun removeScan(id: Long) {
		db.delete(SCANS, "$SCANS_ID = ?", arrayOf("$id"))
	}

	fun removeScans(query: String? = null) {
		db.delete(SCANS, getWhereClause(query, ""), getWhereArguments(query))
	}

	fun renameScan(id: Long, name: String) {
		val cv = ContentValues()
		cv.put(SCANS_NAME, name)
		db.update(SCANS, cv, "$SCANS_ID = ?", arrayOf("$id"))
	}

	fun setPinned(id: Long, pinned: Boolean) {
		val cv = ContentValues()
		cv.put(SCANS_PINNED, if (pinned) 1 else 0)
		db.update(SCANS, cv, "$SCANS_ID = ?", arrayOf("$id"))
	}

	private fun fillMissingContentTypes() {
		Thread {
			db.rawQuery(
				"""SELECT
					$SCANS_ID,
					$SCANS_TEXT,
					$SCANS_RAW,
					$SCANS_FORMAT
					FROM $SCANS
					WHERE $SCANS_CONTENT_TYPE IS NULL
				""".trimMargin(),
				null
			).use {
				while (it.moveToNext()) {
					val id = it.getLong(SCANS_ID)
					val type = getContentType(
						it.getString(SCANS_TEXT),
						it.getBlob(SCANS_RAW),
						it.getString(SCANS_FORMAT)
					)
					db.update(
						SCANS,
						ContentValues().apply {
							put(SCANS_CONTENT_TYPE, type.name)
						},
						"$SCANS_ID = ?",
						arrayOf("$id")
					)
				}
			}
		}.start()
	}

	private fun getContentType(
		text: String,
		raw: ByteArray?,
		format: String
	) = parseData(
		context,
		text,
		raw ?: text.toByteArray(),
		format
	).type

	private class OpenHelper(context: Context) :
		SQLiteOpenHelper(context, FILE_NAME, null, 13) {
		override fun onCreate(db: SQLiteDatabase) {
			db.createScans()
			db.createScanDateIndex()
		}

		override fun onUpgrade(
			db: SQLiteDatabase,
			oldVersion: Int,
			newVersion: Int
		) {
			if (oldVersion < 2) {
				db.addRawColumn()
			}
			if (oldVersion < 3) {
				db.addMetaDataColumns()
			}
			if (oldVersion < 4) {
				db.addNameColumn()
			}
			if (oldVersion < 5) {
				db.migrateToZxingCpp()
			}
			if (oldVersion < 6) {
				db.migrateToVersionString()
			}
			if (oldVersion < 7) {
				db.addDataMaskColumn()
			}
			if (oldVersion < 8) {
				db.addSymbolColumns()
			}
			if (oldVersion < 9) {
				db.migrateToNativeFormatNames()
			}
			if (oldVersion < 10) {
				db.addPinnedColumn()
			}
			if (oldVersion < 11) {
				db.addContentTypeColumn()
			}
			if (oldVersion < 12) {
				db.createScanDateIndex()
			}
			if (oldVersion < 13) {
				db.addQuantityColumn()
			}
		}
	}

	companion object {
		const val FILE_NAME = "history.db"
		const val SCANS = "scans"
		const val SCANS_ID = "_id"
		const val SCANS_DATETIME = "_datetime"
		const val SCANS_NAME = "name"
		const val SCANS_TEXT = "content"
		const val SCANS_RAW = "raw"
		const val SCANS_FORMAT = "format"
		const val SCANS_ERROR_CORRECTION_LEVEL = "error_correction_level"
		const val SCANS_VERSION_NUMBER = "version_number"
		const val SCANS_VERSION = "version"
		const val SCANS_DATA_MASK = "data_mask"
		const val SCANS_SYMBOL_WIDTH = "symbol_width"
		const val SCANS_SYMBOL_HEIGHT = "symbol_height"
		const val SCANS_SYMBOL_DATA = "symbol_data"
		const val SCANS_ISSUE_NUMBER = "issue_number"
		const val SCANS_ORIENTATION = "orientation"
		const val SCANS_OTHER_META_DATA = "other_meta_data"
		const val SCANS_PDF417_EXTRA_METADATA = "pdf417_extra_metadata"
		const val SCANS_POSSIBLE_COUNTRY = "possible_country"
		const val SCANS_SUGGESTED_PRICE = "suggested_price"
		const val SCANS_UPC_EAN_EXTENSION = "upc_ean_extension"
		const val SCANS_SEQUENCE_SIZE = "sequence_size"
		const val SCANS_SEQUENCE_INDEX = "sequence_index"
		const val SCANS_SEQUENCE_ID = "sequence_id"
		const val SCANS_GTIN_COUNTRY = "gtin_country"
		const val SCANS_GTIN_ADD_ON = "gtin_add_on"
		const val SCANS_GTIN_PRICE = "gtin_price"
		const val SCANS_GTIN_ISSUE_NUMBER = "gtin_issue_number"
		const val SCANS_PINNED = "pinned"
		const val SCANS_CONTENT_TYPE = "content_type"
		const val SCANS_QUANTITY = "quantity"

		private fun SQLiteDatabase.createScans() {
			execSQL("DROP TABLE IF EXISTS $SCANS".trimMargin())
			execSQL(
				"""CREATE TABLE $SCANS (
					$SCANS_ID INTEGER PRIMARY KEY AUTOINCREMENT,
					$SCANS_DATETIME DATETIME NOT NULL,
					$SCANS_NAME TEXT,
					$SCANS_TEXT TEXT NOT NULL,
					$SCANS_RAW BLOB,
					$SCANS_FORMAT TEXT NOT NULL,
					$SCANS_ERROR_CORRECTION_LEVEL TEXT,
					$SCANS_VERSION TEXT,
					$SCANS_DATA_MASK INTEGER,
					$SCANS_SYMBOL_WIDTH INTEGER,
					$SCANS_SYMBOL_HEIGHT INTEGER,
					$SCANS_SYMBOL_DATA BLOB,
					$SCANS_SEQUENCE_SIZE INTEGER,
					$SCANS_SEQUENCE_INDEX INTEGER,
					$SCANS_SEQUENCE_ID TEXT,
					$SCANS_GTIN_COUNTRY TEXT,
					$SCANS_GTIN_ADD_ON TEXT,
					$SCANS_GTIN_PRICE TEXT,
					$SCANS_GTIN_ISSUE_NUMBER TEXT,
					$SCANS_PINNED INTEGER NOT NULL DEFAULT 0,
					$SCANS_CONTENT_TYPE TEXT NOT NULL DEFAULT '${ParsedContentType.UNKNOWN.name}',
					$SCANS_QUANTITY INTEGER NOT NULL DEFAULT 1
				)""".trimMargin()
			)
		}

		private fun SQLiteDatabase.addRawColumn() {
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_RAW BLOB".trimMargin())
		}

		private fun SQLiteDatabase.createScanDateIndex() {
			execSQL("CREATE INDEX scans_datetime ON $SCANS ($SCANS_DATETIME)")
		}

		private fun SQLiteDatabase.addMetaDataColumns() {
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_ERROR_CORRECTION_LEVEL TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_ISSUE_NUMBER INT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_ORIENTATION INT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_OTHER_META_DATA TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_PDF417_EXTRA_METADATA TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_POSSIBLE_COUNTRY TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_SUGGESTED_PRICE TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_UPC_EAN_EXTENSION TEXT".trimMargin())
		}

		private fun SQLiteDatabase.addNameColumn() {
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_NAME TEXT")
		}

		private fun SQLiteDatabase.migrateToZxingCpp() {
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_VERSION_NUMBER INTEGER".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_SEQUENCE_SIZE INTEGER".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_SEQUENCE_INDEX INTEGER".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_SEQUENCE_ID TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_GTIN_COUNTRY TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_GTIN_ADD_ON TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_GTIN_PRICE TEXT".trimMargin())
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_GTIN_ISSUE_NUMBER TEXT".trimMargin())
			execSQL("UPDATE $SCANS SET $SCANS_SEQUENCE_SIZE = -1")
			execSQL("UPDATE $SCANS SET $SCANS_SEQUENCE_INDEX = -1")
			execSQL("UPDATE $SCANS SET $SCANS_GTIN_COUNTRY = $SCANS_POSSIBLE_COUNTRY")
			execSQL("UPDATE $SCANS SET $SCANS_GTIN_ADD_ON = $SCANS_UPC_EAN_EXTENSION")
			execSQL("UPDATE $SCANS SET $SCANS_GTIN_PRICE = $SCANS_SUGGESTED_PRICE")
			execSQL("UPDATE $SCANS SET $SCANS_GTIN_ISSUE_NUMBER = $SCANS_ISSUE_NUMBER")
		}

		private fun SQLiteDatabase.migrateToNativeFormatNames() {
			for ((oldName, newName) in oldToNewFormatNames) {
				execSQL(
					"UPDATE $SCANS SET $SCANS_FORMAT = ? WHERE $SCANS_FORMAT = ?",
					arrayOf(newName, oldName)
				)
			}
		}

		private fun SQLiteDatabase.migrateToVersionString() {
			execSQL("ALTER TABLE $SCANS ADD $SCANS_VERSION TEXT")
			execSQL("UPDATE $SCANS SET $SCANS_VERSION = $SCANS_VERSION_NUMBER")
		}

		private fun SQLiteDatabase.addDataMaskColumn() {
			execSQL("ALTER TABLE $SCANS ADD $SCANS_DATA_MASK INTEGER")
			execSQL("UPDATE $SCANS SET $SCANS_DATA_MASK = -1")
		}

		private fun SQLiteDatabase.addSymbolColumns() {
			execSQL("ALTER TABLE $SCANS ADD $SCANS_SYMBOL_WIDTH INTEGER")
			execSQL("ALTER TABLE $SCANS ADD $SCANS_SYMBOL_HEIGHT INTEGER")
			execSQL("ALTER TABLE $SCANS ADD $SCANS_SYMBOL_DATA BLOB")
		}

		private fun SQLiteDatabase.addPinnedColumn() {
			execSQL(
				"ALTER TABLE $SCANS ADD COLUMN $SCANS_PINNED INTEGER NOT NULL DEFAULT 0"
			)
		}

		private fun SQLiteDatabase.addContentTypeColumn() {
			execSQL("ALTER TABLE $SCANS ADD COLUMN $SCANS_CONTENT_TYPE TEXT")
		}

		private fun SQLiteDatabase.addQuantityColumn() {
			execSQL(
				"ALTER TABLE $SCANS ADD COLUMN $SCANS_QUANTITY INTEGER NOT NULL DEFAULT 1"
			)
		}
	}
}
