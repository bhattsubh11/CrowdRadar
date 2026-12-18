package com.peopleradar.logger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.ZoneOffset

class SessionBehaviourTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun windowsStayOnATenSecondGrid() {
        assertEquals(20_000L, nextDeadline(previousDeadline = 10_000, now = 10_040))
    }

    @Test
    fun aLongSleepStartsAFreshGridInsteadOfABurstOfRows() {
        assertEquals(55_000L, nextDeadline(previousDeadline = 10_000, now = 45_000))
    }

    @Test
    fun scanStartsStayUnderAndroidsLimit() {
        val limiter = ScanStartLimiter()
        repeat(4) { assertTrue(limiter.tryAcquire(it * 1_000L)) }
        assertFalse(limiter.tryAcquire(29_999))
        assertTrue(limiter.tryAcquire(30_000)) // the first start has aged out
    }

    @Test
    fun logCountQueuesTheTallyOnceAndStartsAgain() {
        val logged = ManualEntry().plusOne().plusOne().logCount("queue")
        assertEquals(2, logged.queuedCount)
        assertEquals(0, logged.tally)
        // A double tap must not overwrite the queued 2 with 0.
        assertEquals(2, logged.logCount("queue").queuedCount)

        val after = logged.plusOne().written()
        assertNull(after.queuedCount)
        assertEquals("", after.queuedNote)
        assertEquals(1, after.tally)
    }

    @Test
    fun aCountOfZeroIsStillLogged() {
        assertEquals(0, ManualEntry().logCount("").queuedCount)
        assertTrue(ManualEntry().logCount("").isQueued)
    }

    @Test
    fun sessionFilesAreNamedByStartTimeAndNeverOverwritten() {
        val first = SessionLog.create(folder.root, 0, ZoneOffset.UTC).apply { close() }
        val second = SessionLog.create(folder.root, 0, ZoneOffset.UTC).apply { close() }
        assertEquals("radar_19700101_0000.csv", first.file.name)
        assertEquals("radar_19700101_0000_2.csv", second.file.name)
        assertEquals(Csv.HEADER + "\n", first.file.readText())
    }

    @Test
    fun batteryHintsKnowTheCommonBrands() {
        assertEquals("Xiaomi / Redmi / POCO", batteryHintFor("POCO").brand)
        assertEquals("Vivo / iQOO", batteryHintFor("vivo").brand)
        assertEquals("Oppo / Realme", batteryHintFor("realme").brand)
        assertEquals("Samsung", batteryHintFor("samsung").brand)
        assertEquals("Motorola", batteryHintFor("motorola").brand)
    }
}
