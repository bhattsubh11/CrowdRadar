package com.peopleradar.logger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScanAggregatorTest {

    private val aggregator = ScanAggregator()

    private fun hear(address: String, rssi: Int, vararg companyIds: Int) =
        aggregator.onAdvertisement(address, rssi, companyIds)

    @Test
    fun countsEachDeviceOncePerWindow() {
        hear("a", -70)
        hear("a", -72)
        hear("b", -70)
        val stats = aggregator.closeWindow()
        assertEquals(3, stats.adCount)
        assertEquals(2, stats.uniqueAll)
    }

    @Test
    fun thresholdsUseStrongestReadingAndAreStrict() {
        hear("near", -85)
        hear("near", -55) // strongest wins
        hear("edge", -60) // not above -60
        hear("far", -90) // not above -90
        val stats = aggregator.closeWindow()
        // above -60, -70, -75, -80, -90
        assertEquals(listOf(1, 2, 2, 2, 2), stats.uniqueAbove)
        assertEquals(3, stats.uniqueAll)
    }

    @Test
    fun medianAndP90AreOverDevices() {
        listOf(-90, -80, -70, -60, -50).forEachIndexed { i, rssi ->
            hear("d$i", rssi)
            hear("d$i", rssi - 5) // weaker repeats do not shift the figures
        }
        val stats = aggregator.closeWindow()
        assertEquals(-70.0, stats.rssiMedian!!, 1e-9)
        assertEquals(-54.0, stats.rssiP90!!, 1e-9)
    }

    @Test
    fun splitsByManufacturer() {
        hear("iphone", -60, APPLE_COMPANY_ID)
        hear("watch", -60, 0x0075)
        hear("silent", -60)
        hear("both", -60, 0x0006)
        hear("both", -60, APPLE_COMPANY_ID) // Apple wins
        val stats = aggregator.closeWindow()
        assertEquals(2, stats.appleCount)
        assertEquals(1, stats.otherMakerCount)
    }

    @Test
    fun eachWindowStartsEmpty() {
        hear("a", -50)
        aggregator.closeWindow()
        val stats = aggregator.closeWindow()
        assertEquals(0, stats.adCount)
        assertEquals(0, stats.uniqueAll)
        assertEquals(listOf(0, 0, 0, 0, 0), stats.uniqueAbove)
        assertNull(stats.rssiMedian)
        assertNull(stats.rssiP90)
    }

    @Test
    fun ignoresReadingsWithNoSignalStrength() {
        hear("a", 127)
        assertEquals(0, aggregator.closeWindow().uniqueAll)
    }
}
