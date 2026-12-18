package de.markusfisch.android.binaryeye.database

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.binaryeye.app.prefs
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val IGNORE_CONSECUTIVE = "ignore_consecutive_duplicates"
private const val IGNORE_ANY = "ignore_any_duplicates"

@RunWith(RobolectricTestRunner::class)
class QuantityTest {
	private fun scan(text: String) = Scan(
		text,
		null,
		BarcodeFormat.EAN13,
		dateTime = "2026-12-09 12:00:00"
	)

	@After
	fun reset() {
		prefs.ignoreDuplicatesName = IGNORE_CONSECUTIVE
	}

	@Test
	fun countsDuplicates() {
		val ean = "4006381333931"
		prefs.ignoreDuplicatesName = "count_duplicates"
		val first = db.insertScan(scan(ean))
		val other = db.insertScan(scan("96385074"))
		assertEquals(first, db.insertScan(scan(ean)))
		assertEquals(first, db.insertScan(scan(ean)))
		assertNotEquals(first, other)
		assertEquals(3, db.getScan(first)?.quantity)
		assertEquals(3, db.getQuantity(first))
		assertEquals(1, db.getScan(other)?.quantity)
		db.getScans().use { assertEquals(2, it.count) }
	}

	// Text with trailing NUL bytes is the same text, see scanText().
	@Test
	fun ignoresRawBytesOfTextForAllModes() {
		val text = "foo"
		val withNul = Scan(text, "$text\u0000".toByteArray(), BarcodeFormat.QRCode)
		val withoutNul = withNul.copy(raw = text.toByteArray())
		for (mode in listOf(IGNORE_CONSECUTIVE, IGNORE_ANY)) {
			prefs.ignoreDuplicatesName = mode
			val id = db.insertScan(withNul)
			assertEquals(id, db.insertScan(withoutNul))
		}
	}

	@Test
	fun keepsQuantityOneForOtherModes() {
		val ean = "4006381333931"
		prefs.ignoreDuplicatesName = IGNORE_ANY
		val id = db.insertScan(scan(ean))
		assertEquals(id, db.insertScan(scan(ean)))
		assertEquals(1, db.getScan(id)?.quantity)
	}
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class QuantityMigrationTest {
	@Test
	fun addsQuantityToExistingScans() {
		val context = RuntimeEnvironment.getApplication()
		val path = context.getDatabasePath(Database.FILE_NAME)
		path.parentFile?.mkdirs()
		SQLiteDatabase.openOrCreateDatabase(path, null).use {
			it.execSQL(
				"""CREATE TABLE scans (
					_id INTEGER PRIMARY KEY AUTOINCREMENT,
					_datetime DATETIME NOT NULL,
					name TEXT,
					content TEXT NOT NULL,
					raw BLOB,
					format TEXT NOT NULL,
					error_correction_level TEXT,
					version TEXT,
					data_mask INTEGER,
					symbol_width INTEGER,
					symbol_height INTEGER,
					symbol_data BLOB,
					sequence_size INTEGER,
					sequence_index INTEGER,
					sequence_id TEXT,
					gtin_country TEXT,
					gtin_add_on TEXT,
					gtin_price TEXT,
					gtin_issue_number TEXT,
					pinned INTEGER NOT NULL DEFAULT 0,
					content_type TEXT NOT NULL DEFAULT 'UNKNOWN'
				)"""
			)
			it.execSQL("CREATE INDEX scans_datetime ON scans (_datetime)")
			it.execSQL(
				"""INSERT INTO scans (_datetime, content, format)
					VALUES ('2026-12-09 12:00:00', 'old', 'QRCode')"""
			)
			it.version = 12
		}
		val database = Database().apply { open(context) }
		database.getScans().use {
			it.moveToFirst()
			assertEquals(1, it.getInt(it.getColumnIndexOrThrow(Database.SCANS_QUANTITY)))
		}
	}
}
