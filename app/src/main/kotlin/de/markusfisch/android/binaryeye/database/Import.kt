package de.markusfisch.android.binaryeye.database

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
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
						yield(cursor.toScan())
					}
				})
			}
		}
}

private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray()
