package com.peopleradar.logger.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.time.ZoneOffset

/** No device address or hash may appear in any file or log. */
class PrivacyTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val addresses = (0 until 40).map { "D4:3B:04:9F:%02X:%02X".format(it, 255 - it) }

    @Test
    fun aFullSessionFileHoldsNoAddressOrHash() {
        // Known salts, so the test can work out every hash the session could have produced.
        val salts = mutableListOf<ByteArray>()
        val aggregator = ScanAggregator { ByteArray(16) { salts.size.toByte() }.also { salts.add(it) } }

        val log = SessionLog.create(folder.root, startMillis = 0, zone = ZoneOffset.UTC)
        repeat(30) { window ->
            addresses.forEachIndexed { i, address ->
                aggregator.onAdvertisement(address, -50 - i, intArrayOf(APPLE_COMPANY_ID))
            }
            log.append(
                LogRow(
                    timeMillis = window * WINDOW_MS,
                    windowSeconds = 10.0,
                    fix = Fix(22.5726, 88.3639, 4f, 1f),
                    stats = aggregator.closeWindow(),
                    batteryPct = 90,
                    manualCount = 3,
                    note = "near ${addresses[window % addresses.size]}",
                    screenOn = true,
                    scanState = "ok",
                    scanConfig = "catchall+passive",
                ),
            )
        }
        log.close()

        val text = folder.root.walk().filter { it.isFile }.joinToString("\n") { it.readText() }.lowercase()
        assertEquals(31, log.file.readLines().size)

        val macLike = Regex("([0-9a-f]{2}[:-]){5}[0-9a-f]{2}")
        assertTrue("MAC-like text found", macLike.find(text) == null)
        assertTrue("long hex run found", Regex("[0-9a-f]{12,}").find(text) == null)

        val sha = MessageDigest.getInstance("SHA-256")
        for (address in addresses) {
            assertTrue(address.lowercase().replace(":", "") !in text)
            for (salt in salts) {
                sha.update(address.toByteArray(Charsets.US_ASCII))
                sha.update(salt)
                val hash = ByteBuffer.wrap(sha.digest()).long
                assertTrue(java.lang.Long.toHexString(hash) !in text)
                assertTrue(hash.toString() !in text)
                assertTrue(java.lang.Long.toUnsignedString(hash) !in text)
            }
        }
        assertTrue("salts should have rotated", salts.size >= 5)
    }

    @Test
    fun appSourcesNeverWriteToTheSystemLog() {
        val sources = File("src/main/java").walk().filter { it.extension == "kt" }.toList()
        assertTrue("run from the app module directory", sources.isNotEmpty())
        val logging = Regex("""\bLog\.[vdiwe]\b|\bLog\.wtf\b|\bprintln\(|printStackTrace|\bTimber\b""")
        sources.forEach { file ->
            assertTrue("${file.name} writes to a log", logging.find(file.readText()) == null)
        }
    }
}
