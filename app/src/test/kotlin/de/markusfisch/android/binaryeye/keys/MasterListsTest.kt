package de.markusfisch.android.binaryeye.keys

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class MasterListsTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val lists = MasterLists(context)
	private val newList = checkNotNull(
		javaClass.getResourceAsStream("/vds/DE_ML_2026-12-03-10-19-33.ml")
	).use { it.readBytes() }

	// Everything is cached for the whole process.
	@After
	fun clearCache() = lists.remove("nothing")

	@Test
	fun updatesGermanList() {
		val bundled = lists.german()
		assertEquals(581, bundled.certificates.size)
		assertEquals(MasterListUpdate.UPDATED, lists.update { newList })
		assertEquals(621, lists.german().certificates.size)
		assertTrue(lists.issuers().size >= 600)
		assertEquals(MasterListUpdate.UP_TO_DATE, lists.update { newList })
		assertEquals(
			MasterListUpdate.UP_TO_DATE,
			lists.update { bundled.encoded }
		)
		assertEquals(621, MasterLists(context).german().certificates.size)
	}

	@Test
	fun rejectsBadLists() {
		val date = lists.german().date
		assertEquals(
			MasterListUpdate.FAILED,
			lists.update { throw IOException() }
		)
		val html = "<html></html>".toByteArray()
		assertEquals(MasterListUpdate.FAILED, lists.update { html })
		// Somewhere in the list of certificates.
		val tampered = newList.clone()
		val middle = tampered.size / 2
		tampered[middle] = tampered[middle].toInt().inv().toByte()
		assertEquals(MasterListUpdate.FAILED, lists.update { tampered })
		assertEquals(date, lists.german().date)
	}

	@Test
	fun keepsImportedListsApart() {
		val date = lists.german().date
		val list = MasterList.of(newList)
		lists.import(list)
		lists.import(list)
		val (name, imported) = lists.imported().entries.single()
		assertEquals(list.date, imported.date)
		assertEquals(date, lists.german().date)
		assertTrue(lists.issuers().containsAll(list.certificates))
		lists.remove(name)
		assertTrue(lists.imported().isEmpty())
		assertFalse(lists.issuers().containsAll(list.certificates))
	}
}
