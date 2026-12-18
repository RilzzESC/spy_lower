package id.rilzz.kuperqris

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors

class KuperHeartbeatService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var store: QrisConfigStore
    private var isActive = false

    private val checkRunnable = object : Runnable {
        override fun run() {
            if (!isActive) return
            val config = store.load()
            if (!config.isRunning) {
                stopSelf()
                return
            }

            ioExecutor.execute {
                val res = NetworkClient.checkHealth(config.serverUrl)
                store.recordHealthCheck(res.message, res.latencyMs)
                updateNotification(
                    title = "Kuper QRIS Bridge • RUNNING",
                    text = "Server: ${res.message} | TTL: ${config.ttlSeconds}s | Terkirim: ${config.forwardedCount}"
                )
            }

            val delayMs = config.ttlSeconds.coerceIn(5, 300) * 1000L
            handler.postDelayed(this, delayMs)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = QrisConfigStore(applicationContext)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            isActive = false
            handler.removeCallbacks(checkRunnable)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val config = store.load()
        startForeground(
            NOTIFICATION_ID,
            buildNotification(
                title = "Kuper QRIS Bridge • RUNNING",
                text = "Memantau QRIS ShopeePay • TTL ${config.ttlSeconds}s"
            )
        )

        isActive = true
        handler.removeCallbacks(checkRunnable)
        handler.post(checkRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        isActive = false
        handler.removeCallbacks(checkRunnable)
        ioExecutor.shutdownNow()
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
        const val CHANNEL_ID = "kuper_qris_status_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "id.rilzz.kuperqris.ACTION_START"
        const val ACTION_STOP = "id.rilzz.kuperqris.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, KuperHeartbeatService::class.java).apply {
                action = ACTION_START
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
    }
}
