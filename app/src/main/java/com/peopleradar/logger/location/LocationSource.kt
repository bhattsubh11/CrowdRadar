package com.peopleradar.logger.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.core.location.LocationListenerCompat
import com.peopleradar.logger.core.Fix

private const val STALE_AFTER_NANOS = 15_000_000_000L

/** GPS only, so it works with no internet. Permissions are checked before the service starts. */
class LocationSource(context: Context) {
    private val manager = context.getSystemService(LocationManager::class.java)

    @Volatile
    private var last: Location? = null
    private val listener = LocationListenerCompat { last = it }

    @SuppressLint("MissingPermission")
    fun start() {
        // Throws on a phone without GPS: rows are then logged without a position.
        runCatching {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1_000L, 0f, listener, Looper.getMainLooper())
        }
    }

    fun stop() = manager.removeUpdates(listener)

    /** The latest position, or null if there is none from the last 15 s. */
    fun currentFix(): Fix? {
        val location = last ?: return null
        if (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos > STALE_AFTER_NANOS) return null
        return Fix(
            lat = location.latitude,
            lon = location.longitude,
            accuracyM = if (location.hasAccuracy()) location.accuracy else null,
            speedMps = if (location.hasSpeed()) location.speed else null,
        )
    }
}
