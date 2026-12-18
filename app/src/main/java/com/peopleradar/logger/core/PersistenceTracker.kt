package com.peopleradar.logger.core

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom

const val WINDOW_MS = 10_000L
const val WINDOWS_PER_EPOCH = 6 // one 60 s epoch

private const val HISTORY = 2 * WINDOWS_PER_EPOCH // the last 60 s and the 60 s before
private const val SALT_LIFETIME = HISTORY + WINDOWS_PER_EPOCH - 1 // in windows: under 3 minutes

private val random = SecureRandom()

fun randomSalt(): ByteArray = ByteArray(16).also(random::nextBytes)

/**
 * Turns device addresses into salted 64-bit keys and measures persistence.
 *
 * A new random salt starts every epoch. Persistence compares two 60 s spans, so both
 * must be hashed with the same salt: each salt therefore stays alive for a little under
 * three epochs, and every sighting is hashed once per live salt. Hash sets older than
 * two minutes are dropped. Nothing here is ever written anywhere.
 *
 * Not thread safe: the owner serialises access.
 */
class PersistenceTracker(private val newSalt: () -> ByteArray = ::randomSalt) {

    private class Salted(val firstWindow: Int, val salt: ByteArray) {
        val closed = ArrayDeque<Set<Long>>() // newest last, at most HISTORY
        var open = HashSet<Long>()
    }

    private val sha = MessageDigest.getInstance("SHA-256")
    private var window = 0
    private val salts = ArrayDeque<Salted>().apply { add(Salted(0, newSalt())) }

    /** Records a sighting in the open window. Returns the device's key for the current epoch. */
    fun observe(address: String): Long {
        val bytes = address.toByteArray(Charsets.US_ASCII)
        var key = 0L
        for (salted in salts) { // newest is last, so its key is the one returned
            sha.update(bytes)
            sha.update(salted.salt)
            key = ByteBuffer.wrap(sha.digest()).long
            salted.open.add(key)
        }
        return key
    }

    /**
     * Closes the open window and returns the share of devices heard in the last 60 s that
     * were also heard in the 60 s before. Null during the first two minutes, or when
     * nothing was heard in the last 60 s.
     */
    fun closeWindow(): Double? {
        for (salted in salts) {
            salted.closed.addLast(salted.open)
            salted.open = HashSet()
            if (salted.closed.size > HISTORY) salted.closed.removeFirst()
        }
        val result = persistence()

        window++
        if (window % WINDOWS_PER_EPOCH == 0) salts.addLast(Salted(window, newSalt()))
        while (window - salts.first().firstWindow >= SALT_LIFETIME) salts.removeFirst()
        return result
    }

    private fun persistence(): Double? {
        // The newest salt that was already alive at the start of the two-minute span.
        val salted = salts.lastOrNull { it.firstWindow <= window - (HISTORY - 1) } ?: return null
        val previous = HashSet<Long>()
        val current = HashSet<Long>()
        salted.closed.forEachIndexed { i, keys ->
            (if (i < WINDOWS_PER_EPOCH) previous else current).addAll(keys)
        }
        if (current.isEmpty()) return null
        return current.count { it in previous }.toDouble() / current.size
    }
}
