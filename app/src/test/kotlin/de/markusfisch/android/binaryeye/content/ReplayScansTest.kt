package de.markusfisch.android.binaryeye.content

import de.markusfisch.android.binaryeye.activity.DecodeActivity
import de.markusfisch.android.binaryeye.database.Scan
import de.markusfisch.android.zxingcpp.ZxingCpp.BarcodeFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ReplayScansTest {
	private fun part(index: Int) = Scan(
		"part $index",
		ByteArray(3000) { index.toByte() },
		BarcodeFormat.QRCode,
		sequenceSize = 16,
		sequenceIndex = index,
		sequenceId = "1",
		dateTime = "2026-12-10 12:00:00"
	)

	@Test
	fun storesAndRemovesParts() {
		val parts = listOf(part(0), part(1))
		val key = ReplayScans.put(parts)
		assertEquals(parts, ReplayScans.get(key))
		ReplayScans.remove(key)
		assertTrue(ReplayScans.get(key).isEmpty())
		assertTrue(ReplayScans.get(null).isEmpty())
	}

	@Test
	fun dropsOldestEntries() {
		val first = ReplayScans.put(listOf(part(0)))
		repeat(4) { ReplayScans.put(listOf(part(it))) }
		assertTrue(ReplayScans.get(first).isEmpty())
	}

	@Test
	fun keepsLargeSequencesOutOfTheIntent() {
		val parts = (0 until 16).map { part(it) }
		val intent = DecodeActivity.newIntent(
			RuntimeEnvironment.getApplication(),
			parts.mergeSequence(),
			replayScans = parts
		)
		val key = intent.getStringExtra(DecodeActivity.SEQUENCE_SCANS)
		assertEquals(parts, ReplayScans.get(key))
	}
}
