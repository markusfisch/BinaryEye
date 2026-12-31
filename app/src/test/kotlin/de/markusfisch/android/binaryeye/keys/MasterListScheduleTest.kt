package de.markusfisch.android.binaryeye.keys

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
class MasterListScheduleTest {
	private val schedule = MasterListSchedule(RuntimeEnvironment.getApplication())
	private val now = System.currentTimeMillis()

	@Test
	fun isOffByDefault() = assertFalse(schedule.isDue(now))

	@Test
	fun waitsForAMonth() {
		schedule.enabled = true
		assertTrue(schedule.isDue(now))
		schedule.update(now) { MasterListUpdate.FAILED }
		assertTrue(schedule.isDue(now))
		schedule.update(now) { MasterListUpdate.UP_TO_DATE }
		assertFalse(schedule.isDue(now + TimeUnit.DAYS.toMillis(29)))
		assertTrue(schedule.isDue(now + TimeUnit.DAYS.toMillis(30)))
		// The clock was wrong.
		assertTrue(schedule.isDue(now - 1))
	}
}
