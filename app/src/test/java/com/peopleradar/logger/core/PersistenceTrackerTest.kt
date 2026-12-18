package com.peopleradar.logger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersistenceTrackerTest {

    private val tracker = PersistenceTracker()

    /** Runs one window in which [devices] are heard, and returns its persistence. */
    private fun window(vararg devices: String): Double? {
        devices.forEach { tracker.observe(it) }
        return tracker.closeWindow()
    }

    @Test
    fun unknownUntilTwoFullMinutes() {
        repeat(11) { assertNull(window("a")) }
        assertEquals(1.0, window("a")!!, 0.0)
    }

    @Test
    fun devicesThatStayGiveOne_acrossManySaltRotations() {
        repeat(11) { window("a", "b") }
        repeat(60) { assertEquals(1.0, window("a", "b")!!, 0.0) }
    }

    @Test
    fun alwaysNewDevicesGiveZero() {
        val results = (0 until 30).map { window("device-$it") }
        results.drop(11).forEach { assertEquals(0.0, it!!, 0.0) }
    }

    @Test
    fun rollsEveryTenSeconds() {
        val results = (0 until 18).map { if (it < 12) window("a", "b") else window("b", "c") }
        // Window 14: last minute heard a, b, c; the minute before heard a, b.
        assertEquals(2.0 / 3, results[14]!!, 1e-9)
        // Window 17: last minute heard b, c; the minute before heard a, b.
        assertEquals(0.5, results[17]!!, 1e-9)
    }

    @Test
    fun sightingsOlderThanTwoMinutesAreForgotten() {
        window("x")
        repeat(19) { window("other") }
        // x is back after 200 s: it counts as new (half of {x, other}).
        assertEquals(0.5, window("x", "other")!!, 1e-9)
    }

    @Test
    fun nullWhenNothingHeardInTheLastMinute() {
        repeat(12) { window("a") }
        val results = (0 until 6).map { window() }
        assertNull(results.last())
    }

    @Test
    fun keyIsStableWithinAnEpochAndChangesWithTheSalt() {
        val first = tracker.observe("a")
        tracker.closeWindow()
        assertEquals(first, tracker.observe("a"))
        repeat(WINDOWS_PER_EPOCH - 1) { tracker.closeWindow() }
        assertNotEquals(first, tracker.observe("a"))
    }
}
