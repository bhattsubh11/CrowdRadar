package com.peopleradar.logger.core

import kotlin.math.ceil
import kotlin.math.floor

/** A device counts at threshold t if its strongest reading in the window is above t dBm. */
val RSSI_THRESHOLDS = listOf(-60, -70, -75, -80, -90)

const val APPLE_COMPANY_ID = 0x004C

/** Android reports 127 when it has no RSSI reading. */
private const val RSSI_UNAVAILABLE = 127

data class WindowStats(
    val adCount: Int,
    val uniqueAll: Int,
    /** Unique devices above each of [RSSI_THRESHOLDS], in the same order. */
    val uniqueAbove: List<Int>,
    /** Median and 90th percentile over devices (each device's strongest reading). */
    val rssiMedian: Double?,
    val rssiP90: Double?,
    val appleCount: Int,
    val otherMakerCount: Int,
    val persistence: Double?,
)

/**
 * Collects advertisements for one window at a time. Safe to call from any thread.
 */
class ScanAggregator(newSalt: () -> ByteArray = ::randomSalt) {

    private class Device(var rssi: Int) {
        var apple = false
        var otherMaker = false
    }

    private val tracker = PersistenceTracker(newSalt)
    private var devices = HashMap<Long, Device>()
    private var adCount = 0

    /** [companyIds] are the manufacturer-data company IDs in this advertisement. */
    @Synchronized
    fun onAdvertisement(address: String, rssi: Int, companyIds: IntArray) {
        if (rssi == RSSI_UNAVAILABLE) return
        adCount++
        val device = devices.getOrPut(tracker.observe(address)) { Device(rssi) }
        if (rssi > device.rssi) device.rssi = rssi
        for (id in companyIds) {
            if (id == APPLE_COMPANY_ID) device.apple = true else device.otherMaker = true
        }
    }

    /** Returns the statistics for the window that is ending and starts the next one. */
    @Synchronized
    fun closeWindow(): WindowStats {
        val strengths = devices.values.map { it.rssi }.sorted()
        val stats = WindowStats(
            adCount = adCount,
            uniqueAll = devices.size,
            uniqueAbove = RSSI_THRESHOLDS.map { threshold -> strengths.count { it > threshold } },
            rssiMedian = percentile(strengths, 0.5),
            rssiP90 = percentile(strengths, 0.9),
            appleCount = devices.values.count { it.apple },
            otherMakerCount = devices.values.count { it.otherMaker && !it.apple },
            persistence = tracker.closeWindow(),
        )
        devices = HashMap()
        adCount = 0
        return stats
    }
}

/** Linear-interpolation percentile (numpy's default) of an ascending list. */
fun percentile(sorted: List<Int>, q: Double): Double? {
    if (sorted.isEmpty()) return null
    val position = q * (sorted.size - 1)
    val low = floor(position).toInt()
    val high = ceil(position).toInt()
    return sorted[low] + (position - low) * (sorted[high] - sorted[low])
}
