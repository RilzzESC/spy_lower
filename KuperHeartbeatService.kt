package id.rilzz.kuperqris

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class KuperHeartbeatService : Service() {

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private lateinit var store: QrisConfigStore
    private var future: ScheduledFuture<*>? = null
    private val heartbeatInFlight = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        store = QrisConfigStore(applicationContext)
        ensureChannel()
        Log.d(TAG, "onCreate")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            Log.d(TAG, "ACTION_STOP received")
            cancelAlarm(applicationContext)
            future?.cancel(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val config = store.load()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                title = "Kuper QRIS Bridge • RUNNING",
                text = "Server: ${config.lastCheckStatus} | TTL: ${config.ttlSeconds}s | Terkirim: ${config.forwardedCount}"
            )
        )

        val triggerNow = intent?.getBooleanExtra(EXTRA_TRIGGER_NOW, false) ?: false
        scheduleNextAlarm(applicationContext, config.ttlSeconds)

        if (triggerNow) {
            scheduler.execute { runHeartbeatCycle(force = true) }
        } else if (future == null || future?.isDone == true) {
            restartScheduler(config.ttlSeconds)
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val config = store.load()
        Log.d(TAG, "onTaskRemoved, isRunning=${config.isRunning}")
        if (config.isRunning) {
            scheduleNextAlarm(applicationContext, config.ttlSeconds)
            start(applicationContext, triggerHeartbeatNow = false)
        }
    }

    private fun restartScheduler(ttlSeconds: Int) {
        future?.cancel(false)
        val period = ttlSeconds.coerceIn(5, 300).toLong()
        future = scheduler.scheduleAtFixedRate({
            runHeartbeatCycle(force = false)
        }, 0L, period, TimeUnit.SECONDS)
    }

    private fun runHeartbeatCycle(force: Boolean) {
        val config = store.load()
        if (!config.isRunning) {
            Log.d(TAG, "isRunning=false, stopping service")
            stopSelf()
            return
        }

        val minGapMs = (config.ttlSeconds.coerceIn(5, 300) * 1000L) - 1500L
        val now = System.currentTimeMillis()
        if (!force && config.lastCheckTime > 0L && (now - config.lastCheckTime) < minGapMs) {
            Log.d(TAG, "Skip duplicate health check within TTL window")
            return
        }

        if (!heartbeatInFlight.compareAndSet(false, true)) {
            Log.d(TAG, "Heartbeat already in flight, skipping")
            return
        }

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KuperQris:HeartbeatLock").apply {
            setReferenceCounted(false)
            acquire(10_000L)
        }

        try {
            val health = NetworkClient.checkHealth(config.serverUrl)
            store.recordHealthCheck(health.message, health.latencyMs)

            flushRetryQueue(config)

            val updated = store.load()
            updateNotification(
                title = "Kuper QRIS Bridge • RUNNING",
                text = "Server: ${health.message} | TTL: ${updated.ttlSeconds}s | Queue: ${updated.pendingQueueCount} | OK: ${updated.forwardedCount}"
            )
            scheduleNextAlarm(applicationContext, updated.ttlSeconds)
        } catch (e: Exception) {
            Log.e(TAG, "Heartbeat error", e)
        } finally {
            heartbeatInFlight.set(false)
            if (wakeLock.isHeld) {
                runCatching { wakeLock.release() }
            }
        }
    }

    private fun flushRetryQueue(config: QrisConfig) {
        val queue = store.getRetryQueue()
        if (queue.isEmpty()) return

        val remaining = mutableListOf<JSONObject>()
        for (item in queue) {
            val payload = item.optString("payload", "")
            val preview = item.optString("preview", "Retry QRIS")
            if (payload.isBlank()) continue
            val res = NetworkClient.postJson(config.serverUrl, config.apiKey, payload)
            if (res.ok) {
                store.recordResult("Retry ${res.message}", preview, incremented = true)
            } else {
                remaining.add(item)
            }
        }
        store.saveRetryQueue(remaining)
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy")
        future?.cancel(false)
        scheduler.shutdownNow()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Kuper QRIS Status",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Menampilkan status realtime Kuper QRIS Bridge"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(title, text))
    }

    companion object {
        const val TAG = "KuperHeartbeatService"
        const val CHANNEL_ID = "kuper_qris_status_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "id.rilzz.kuperqris.ACTION_START"
        const val ACTION_STOP = "id.rilzz.kuperqris.ACTION_STOP"
        const val EXTRA_TRIGGER_NOW = "trigger_now"

        fun start(context: Context, triggerHeartbeatNow: Boolean = false) {
            val intent = Intent(context, KuperHeartbeatService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TRIGGER_NOW, triggerHeartbeatNow)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, KuperHeartbeatService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun scheduleNextAlarm(context: Context, ttlSeconds: Int) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, HeartbeatAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = SystemClock.elapsedRealtime() + ttlSeconds.coerceIn(5, 300) * 1000L
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        }

        fun cancelAlarm(context: Context) {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, HeartbeatAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                2001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi)
        }
    }
}
