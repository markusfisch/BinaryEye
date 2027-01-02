package de.markusfisch.android.binaryeye.keys

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class MasterListsTest {
	private val context: Context = RuntimeEnvironment.getApplication()
	private val lists = MasterLists(context)
	private val oldList = resource("DE_ML_2026-01-08-12-20-54.ml")
	private val newList = resource("DE_ML_2026-12-03-10-19-33.ml")
	private val originalDownload = MasterLists.download

	private fun resource(name: String) = checkNotNull(
		javaClass.getResourceAsStream("/vds/$name")
	).use { it.readBytes() }

	private fun update(download: () -> ByteArray): MasterListUpdate {
		MasterLists.download = download
		return lists.update()
	}

	@After
	fun restore() {
		MasterLists.download = originalDownload
		// Everything is cached for the whole process.
		lists.remove("nothing")
	}

	@Test
	fun updatesGermanList() {
		assertNull(lists.german())
		assertEquals(MasterListUpdate.UPDATED, update { oldList })
		assertEquals(581, lists.german()?.certificates?.size)
		assertEquals(MasterListUpdate.UPDATED, update { newList })
		assertEquals(MasterListUpdate.UP_TO_DATE, update { newList })
		assertEquals(MasterListUpdate.UP_TO_DATE, update { oldList })
		assertEquals(621, MasterLists(context).german()?.certificates?.size)
		assertTrue(lists.issuers().size >= 600)
	}

	@Test
	fun isOutdatedAfterAMonth() {
		val now = System.currentTimeMillis()
		assertTrue(lists.isOutdated(now))
		// Importing an old list doesn't mean there's no newer one.
		lists.replaceGerman(MasterList.of(oldList))
		assertTrue(lists.isOutdated(now))
		update { oldList }
		assertFalse(lists.isOutdated(now + TimeUnit.DAYS.toMillis(29)))
		assertTrue(lists.isOutdated(now + TimeUnit.DAYS.toMillis(31)))
		// The clock was wrong.
		assertTrue(lists.isOutdated(now - TimeUnit.DAYS.toMillis(1)))
	}

	@Test
	fun trustsSuccessorsOfKnownIssuers() {
		val list = MasterList.of(newList)
		val issuers = list.certificates.filter { it.country() == COUNTRY }
			.sortedBy { it.notBefore }
		assertTrue(list.isTrustedBy(issuers))
		assertTrue(list.isTrustedBy(issuers.take(1)))
		assertFalse(list.isTrustedBy(emptyList()))
		assertFalse(
			list.isTrustedBy(
				list.certificates.filterNot { it.country() == COUNTRY }
			)
		)
	}

	@Test
	fun rejectsBadLists() {
		assertEquals(
			MasterListUpdate.FAILED,
			update { throw IOException() }
		)
		assertEquals(
			MasterListUpdate.FAILED,
			update { "<html></html>".toByteArray() }
		)
		// Somewhere in the list of certificates.
		val tampered = newList.clone()
		val middle = tampered.size / 2
		tampered[middle] = tampered[middle].toInt().inv().toByte()
		assertEquals(MasterListUpdate.FAILED, update { tampered })
		assertNull(lists.german())
	}

	@Test
	fun keepsImportedListsApart() {
		val list = MasterList.of(newList)
		lists.import(list)
		lists.import(list)
		val (name, imported) = lists.imported().entries.single()
		assertEquals(list.date, imported.date)
		assertNull(lists.german())
		assertTrue(lists.issuers().containsAll(list.certificates))
		lists.remove(name)
		assertTrue(lists.imported().isEmpty())
		assertFalse(lists.issuers().containsAll(list.certificates))
	}

	private companion object {
		const val COUNTRY = "DE"
	}
}
