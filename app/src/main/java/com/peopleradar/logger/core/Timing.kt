package com.peopleradar.logger.core

/**
 * When the next window should end. Stays on a fixed 10 s grid; if we fell a whole window
 * behind (the CPU was asleep), starts a fresh grid instead of emitting a burst of empty rows.
 */
fun nextDeadline(previousDeadline: Long, now: Long): Long {
    val next = previousDeadline + WINDOW_MS
    return if (next > now) next else now + WINDOW_MS
}

/**
 * Android silently ignores a scan that is started more than 5 times in 30 s.
 * We stop at 4 to leave a margin. Not thread safe.
 */
class ScanStartLimiter(private val maxStarts: Int = 4, private val periodMs: Long = 30_000) {
    private val starts = ArrayDeque<Long>()

    /** True (and counted) if a scan may be started at [now]. */
    fun tryAcquire(now: Long): Boolean {
        while (starts.isNotEmpty() && now - starts.first() >= periodMs) starts.removeFirst()
        if (starts.size >= maxStarts) return false
        starts.addLast(now)
        return true
    }
}
