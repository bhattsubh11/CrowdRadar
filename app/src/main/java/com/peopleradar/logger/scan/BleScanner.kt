package com.peopleradar.logger.scan

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.location.LocationManagerCompat
import com.peopleradar.logger.core.ScanStartLimiter

/**
 * Android quietly throttles a scan that runs "too long". The limit varies by phone
 * (5 minutes on the Android 17 test phone), so we restart comfortably inside it.
 */
private const val RESTART_AFTER_MS = 4 * 60_000L
private const val RETRY_AFTER_FAILURE_MS = 30_000L

/** SCAN_TYPE_PASSIVE where the phone has it (it is newer than the SDK we build with). */
private val passiveScanType: Int? =
    runCatching { ScanSettings::class.java.getField("SCAN_TYPE_PASSIVE").getInt(null) }.getOrNull()

private fun ScanSettings.Builder.trySetPassive(): Boolean = runCatching {
    javaClass.getMethod("setScanType", Int::class.javaPrimitiveType).invoke(this, passiveScanType)
}.isSuccess

/**
 * Android suspends a scan with no filters while the screen is off. One filter per common
 * advertisement field matches practically everything and keeps the scan alive.
 *
 * Each type is given with empty data on purpose. Do not shorten this to
 * setAdvertisingDataType(type): up to at least Android 16 that loses the type on its way
 * to the Bluetooth service, the filter arrives blank and the scan is suspended.
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun catchAllFilters(): List<ScanFilter> = listOf(
    0x01, // flags
    0x02, 0x03, 0x04, 0x05, 0x06, 0x07, // service UUIDs
    0x08, 0x09, // local name
    0x0A, // TX power
    0x16, 0x20, 0x21, // service data
    0x19, // appearance
    0xFF, // manufacturer data
).map { ScanFilter.Builder().setAdvertisingDataTypeWithData(it, ByteArray(0), ByteArray(0)).build() }

/**
 * One long-running BLE scan. It only listens: it never connects or pairs.
 * Permissions are checked before the logging service starts.
 */
@SuppressLint("MissingPermission")
class BleScanner(
    private val context: Context,
    wantCatchAll: Boolean,
    private val onAdvertisement: (address: String, rssi: Int, companyIds: IntArray) -> Unit,
) {
    private val catchAll = wantCatchAll && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    private var passive = passiveScanType != null
    private val limiter = ScanStartLimiter()
    private var running: BluetoothLeScanner? = null
    private var startedAt = 0L
    private var retryAt = 0L
    private var problem: String? = null // anything that interrupted the current window

    val config: String
        @Synchronized get() =
            (if (catchAll) "catchall" else "unfiltered") + (if (passive) "+passive" else "+active")

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val data = result.scanRecord?.manufacturerSpecificData
            val ids = IntArray(data?.size() ?: 0) { data!!.keyAt(it) }
            onAdvertisement(result.device.address, result.rssi, ids)
        }

        override fun onScanFailed(errorCode: Int) = failed(errorCode)
    }

    /** Starts the scan, or restarts it when it is old or broken. Call once per window. */
    @Synchronized
    fun keepRunning() {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) {
            bluetoothOff()
            return
        }
        if (!LocationManagerCompat.isLocationEnabled(context.getSystemService(LocationManager::class.java))) {
            problem = "location_off" // Android withholds scan results while location is off
        }
        val now = SystemClock.elapsedRealtime()
        if (running != null && now - startedAt < RESTART_AFTER_MS) return
        val scanner = adapter.bluetoothLeScanner ?: return
        if (now < retryAt || !limiter.tryAcquire(now)) return

        stop()
        try {
            val filters = if (catchAll && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                catchAllFilters()
            } else {
                null
            }
            scanner.startScan(filters, settings(), callback)
            running = scanner
            startedAt = now
        } catch (e: RuntimeException) {
            passive = false // in case this phone rejects passive scans from ordinary apps
            problem = "start_failed"
        }
    }

    @Synchronized
    fun bluetoothOff() {
        running = null // the system has already dropped the scan
        problem = "bt_off"
    }

    @Synchronized
    fun stop() {
        running?.let { runCatching { it.stopScan(callback) } }
        running = null
    }

    /** "ok", or what went wrong since the last call. */
    @Synchronized
    fun takeWindowState(): String {
        val state = problem ?: if (running != null) "ok" else "not_scanning"
        problem = null
        return state
    }

    @Synchronized
    private fun failed(errorCode: Int) {
        if (errorCode == ScanCallback.SCAN_FAILED_ALREADY_STARTED) return
        if (errorCode == ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED) passive = false
        running = null
        retryAt = SystemClock.elapsedRealtime() + RETRY_AFTER_FAILURE_MS
        problem = "failed_$errorCode"
    }

    private fun settings(): ScanSettings {
        val builder = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .setLegacy(false) // also report BLE 5 extended advertisements
        if (passive) passive = builder.trySetPassive()
        return builder.build()
    }
}
