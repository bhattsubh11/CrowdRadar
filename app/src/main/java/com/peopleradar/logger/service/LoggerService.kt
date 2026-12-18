package com.peopleradar.logger.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.peopleradar.logger.R
import com.peopleradar.logger.ui.MainActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val ACTION_START = "com.peopleradar.logger.START"
private const val ACTION_STOP = "com.peopleradar.logger.STOP"
private const val EXTRA_CATCH_ALL = "catch_all"
private const val CHANNEL = "scanning"
private const val NOTIFICATION_ID = 1
private const val MAX_SESSION_MS = 12 * 60 * 60_000L

/** Keeps the session alive with the screen off. */
class LoggerService : Service() {
    // One thread, so a session that is closing finishes before the next one starts.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private var session: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START) {
            startLogging(intent.getBooleanExtra(EXTRA_CATCH_ALL, true))
        } else {
            session?.cancel()
            session = null
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        }
        return START_NOT_STICKY // Android will not let a killed location service restart itself
    }

    override fun onDestroy() {
        session?.cancel()
        super.onDestroy()
    }

    private fun startLogging(catchAll: Boolean) {
        if (session?.isActive == true) return
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: RuntimeException) {
            report("Could not start: ${e.message}")
            stopSelf()
            return
        }
        // Without this the CPU sleeps with the screen off and the 10 s windows stall.
        val wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "radarlogger:session")
        wakeLock.acquire(MAX_SESSION_MS)

        session = scope.launch {
            try {
                LoggingSession(applicationContext, catchAll).run()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                report("Logging stopped: ${e.message}")
                stopSelf()
            } finally {
                if (wakeLock.isHeld) wakeLock.release()
            }
        }
    }

    private fun report(message: String) {
        LoggerState.live.update { it.copy(logging = false, error = message) }
    }

    private fun notification(): Notification {
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Scanning")
                .build(),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_radar)
            .setContentTitle("Radar Logger is scanning")
            .setContentText("Tap to open")
            .setContentIntent(open)
            .setOngoing(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        fun start(context: Context, catchAll: Boolean) {
            val intent = Intent(context, LoggerService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_CATCH_ALL, catchAll)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, LoggerService::class.java).setAction(ACTION_STOP))
        }
    }
}
