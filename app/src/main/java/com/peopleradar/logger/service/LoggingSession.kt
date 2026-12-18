package com.peopleradar.logger.service

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.peopleradar.logger.core.LogRow
import com.peopleradar.logger.core.ScanAggregator
import com.peopleradar.logger.core.SessionLog
import com.peopleradar.logger.core.WINDOW_MS
import com.peopleradar.logger.core.nextDeadline
import com.peopleradar.logger.location.LocationSource
import com.peopleradar.logger.scan.BleScanner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import java.io.File

fun logDir(context: Context) = File(context.filesDir, "logs")

/** Records one CSV file from [run] until the coroutine is cancelled. */
class LoggingSession(private val context: Context, catchAll: Boolean) {
    private val aggregator = ScanAggregator()
    private val scanner = BleScanner(context, catchAll, aggregator::onAdvertisement)
    private val location = LocationSource(context)
    private val power = context.getSystemService(PowerManager::class.java)
    private val battery = context.getSystemService(BatteryManager::class.java)

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            if (state != BluetoothAdapter.STATE_ON) scanner.bluetoothOff()
        }
    }

    suspend fun run() {
        val log = SessionLog.create(logDir(context), System.currentTimeMillis())
        LoggerState.live.value = LiveStatus(logging = true, fileName = log.file.name, scanConfig = scanner.config)
        // Exported because the Bluetooth stack is not the system process; the action is protected.
        ContextCompat.registerReceiver(
            context,
            bluetoothReceiver,
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        var windowStart = SystemClock.elapsedRealtime()
        var deadline = windowStart + WINDOW_MS
        try {
            location.start()
            scanner.keepRunning() // one long scan; restarted only every few minutes
            while (true) {
                delay(deadline - SystemClock.elapsedRealtime())
                val now = SystemClock.elapsedRealtime()
                write(log, now - windowStart)
                windowStart = now
                deadline = nextDeadline(deadline, now)
                scanner.keepRunning()
            }
        } finally {
            // A count logged just before Stop must not be lost.
            if (LoggerState.manual.value.isQueued) {
                runCatching { write(log, SystemClock.elapsedRealtime() - windowStart) }
            }
            scanner.stop()
            location.stop()
            context.unregisterReceiver(bluetoothReceiver)
            log.close()
            LoggerState.live.update { it.copy(logging = false) }
        }
    }

    private fun write(log: SessionLog, windowMs: Long) {
        val manual = LoggerState.manual.getAndUpdate { it.written() }
        val fix = location.currentFix()
        val row = LogRow(
            timeMillis = System.currentTimeMillis(),
            windowSeconds = windowMs / 1000.0,
            fix = fix,
            stats = aggregator.closeWindow(),
            batteryPct = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 },
            manualCount = manual.queuedCount,
            note = manual.queuedNote,
            screenOn = power.isInteractive,
            scanState = scanner.takeWindowState(),
            scanConfig = scanner.config,
        )
        log.append(row)
        LoggerState.live.update {
            it.copy(
                rows = log.rows,
                stats = row.stats,
                gpsAccuracyM = fix?.accuracyM,
                scanState = row.scanState,
                scanConfig = row.scanConfig,
            )
        }
    }
}
