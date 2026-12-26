package de.markusfisch.android.binaryeye.database

import de.markusfisch.android.binaryeye.app.db
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HistorySearchTest {
	@Test
	fun escapesWildcardsInContentAndNames() {
		insert("Discount 50% off", "SKUA1")
		insert("Discount 50 EUR off", "SKU_1")

		assertMatches("""\%""", "Discount 50% off")
		assertMatches("""\_""", "Discount 50 EUR off")
		assertMatches("""50\%%off""", "Discount 50% off")
		assertMatches("SKU_1", "Discount 50% off", "Discount 50 EUR off")
		assertMatches("50%off", "Discount 50% off", "Discount 50 EUR off")
	}

	@Test
	fun keepsOrdinaryAndTrailingBackslashes() {
		insert("""C:\Temp""")
		insert("C:Temp")
		insert("C:%")

		assertMatches("""C:\Temp""", """C:\Temp""")
		assertMatches("C:\\", """C:\Temp""")
		assertMatches("""\\""", """C:\Temp""")
		assertMatches("""\\%mp""", """C:\Temp""")
	}

	@Test
	fun usesTheSameFilterForDetailsAndDeletion() {
		insert("A_B")
		insert("AXB")

		db.getScansDetailed("""\_""").use { assertEquals(1, it.count) }
		db.removeScans("""\_""")
		assertMatches("", "AXB")
	}

	private fun insert(text: String, label: String? = null) {
		db.insertScan(Scan(text, null, BarcodeFormat.QRCode, label = label))
	}

	private fun assertMatches(query: String, vararg expected: String) {
		db.getScans(query).use { cursor ->
			val column = cursor.getColumnIndexOrThrow(Database.SCANS_TEXT)
			val matches = mutableSetOf<String>()
			while (cursor.moveToNext()) {
				matches.add(cursor.getString(column))
			}
			assertEquals(query, expected.toSet(), matches)
		}
	}
}
