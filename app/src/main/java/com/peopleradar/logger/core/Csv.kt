package com.peopleradar.logger.core

import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

data class Fix(val lat: Double, val lon: Double, val accuracyM: Float?, val speedMps: Float?)

data class LogRow(
    val timeMillis: Long,
    val windowSeconds: Double,
    val fix: Fix?,
    val stats: WindowStats,
    val batteryPct: Int?,
    val manualCount: Int?,
    val note: String,
    val screenOn: Boolean,
    /** "ok", or what interrupted scanning during this window. */
    val scanState: String,
    /** How the scan was configured, e.g. "catchall+passive". */
    val scanConfig: String,
)

object Csv {

    val HEADER: String = (
        listOf("timestamp_utc", "window_s", "lat", "lon", "gps_accuracy_m", "speed_mps", "n_ads_total", "n_unique_all") +
            RSSI_THRESHOLDS.map { "n_unique_rssi_gt_minus${-it}" } +
            listOf(
                "rssi_median", "rssi_p90", "persistence_60s", "n_unique_apple_mfr", "n_unique_other_mfr",
                "battery_pct", "manual_count", "note", "screen_on", "scan_state", "scan_config",
            )
        ).joinToString(",")

    private val macLike = Regex("(?<![0-9A-Fa-f])(?:[0-9A-Fa-f]{2}[:-]){5}[0-9A-Fa-f]{2}(?![0-9A-Fa-f])")

    fun row(row: LogRow): String {
        val stats = row.stats
        val cells = listOf(
            Instant.ofEpochMilli(row.timeMillis).truncatedTo(ChronoUnit.SECONDS).toString(),
            number(row.windowSeconds, 1),
            number(row.fix?.lat, 6),
            number(row.fix?.lon, 6),
            number(row.fix?.accuracyM?.toDouble(), 1),
            number(row.fix?.speedMps?.toDouble(), 2),
            stats.adCount.toString(),
            stats.uniqueAll.toString(),
        ) + stats.uniqueAbove.map { it.toString() } + listOf(
            number(stats.rssiMedian, 1),
            number(stats.rssiP90, 1),
            number(stats.persistence, 3),
            stats.appleCount.toString(),
            stats.otherMakerCount.toString(),
            row.batteryPct?.toString().orEmpty(),
            row.manualCount?.toString().orEmpty(),
            text(row.note),
            if (row.screenOn) "1" else "0",
            text(row.scanState),
            text(row.scanConfig),
        )
        return cells.joinToString(",")
    }

    // Locale.US so that a Hindi or Bengali phone still writes ASCII digits and dots.
    private fun number(value: Double?, decimals: Int): String =
        if (value == null) "" else String.format(Locale.US, "%.${decimals}f", value)

    /** One line, no address-like text even if someone types it into a note, quoted if needed. */
    private fun text(value: String): String {
        val clean = value.replace(Regex("[\\r\\n]+"), " ").replace(macLike, "[removed]").trim()
        return if (clean.any { it == ',' || it == '"' }) "\"${clean.replace("\"", "\"\"")}\"" else clean
    }
}
