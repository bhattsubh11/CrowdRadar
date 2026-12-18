package com.peopleradar.logger.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class CsvTest {

    private val stats = WindowStats(
        adCount = 40,
        uniqueAll = 9,
        uniqueAbove = listOf(1, 3, 5, 7, 8),
        rssiMedian = -74.0,
        rssiP90 = -61.5,
        appleCount = 2,
        otherMakerCount = 4,
        persistence = 0.625,
    )

    private val row = LogRow(
        timeMillis = 0,
        windowSeconds = 10.004,
        fix = Fix(22.5726, 88.3639, 4.5f, 0.0f),
        stats = stats,
        batteryPct = 81,
        manualCount = 12,
        note = "queue",
        screenOn = false,
        scanState = "ok",
        scanConfig = "catchall+passive",
    )

    @Test
    fun headerHasTheSpecColumnsThenThreeExtras() {
        assertEquals(
            "timestamp_utc,window_s,lat,lon,gps_accuracy_m,speed_mps,n_ads_total,n_unique_all," +
                "n_unique_rssi_gt_minus60,n_unique_rssi_gt_minus70,n_unique_rssi_gt_minus75," +
                "n_unique_rssi_gt_minus80,n_unique_rssi_gt_minus90,rssi_median,rssi_p90,persistence_60s," +
                "n_unique_apple_mfr,n_unique_other_mfr,battery_pct,manual_count,note," +
                "screen_on,scan_state,scan_config",
            Csv.HEADER,
        )
    }

    @Test
    fun formatsARow() {
        assertEquals(
            "1970-01-01T00:00:00Z,10.0,22.572600,88.363900,4.5,0.00,40,9,1,3,5,7,8,-74.0,-61.5,0.625," +
                "2,4,81,12,queue,0,ok,catchall+passive",
            Csv.row(row),
        )
    }

    @Test
    fun missingValuesAreBlank() {
        val blank = row.copy(
            fix = null,
            batteryPct = null,
            manualCount = null,
            note = "",
            stats = stats.copy(rssiMedian = null, rssiP90 = null, persistence = null),
        )
        assertEquals(
            "1970-01-01T00:00:00Z,10.0,,,,,40,9,1,3,5,7,8,,,,2,4,,,,0,ok,catchall+passive",
            Csv.row(blank),
        )
    }

    @Test
    fun numbersStayAsciiOnABengaliPhone() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("bn-IN-u-nu-beng"))
            assertEquals(Csv.row(row).all { it.code < 128 }, true)
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun notesAreQuotedAndKeptOnOneLine() {
        val cells = Csv.row(row.copy(note = "temple queue, \"packed\"\nstuck"))
        assertEquals(true, "\"temple queue, \"\"packed\"\" stuck\"" in cells)
        assertEquals(false, "\n" in cells)
    }

    @Test
    fun addressTypedIntoANoteIsRemoved() {
        val cells = Csv.row(row.copy(note = "saw AA:bb:CC:11:22:33 and aa-bb-cc-11-22-33"))
        assertEquals(true, "saw [removed] and [removed]" in cells)
    }
}
