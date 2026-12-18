package id.rilzz.kuperqris

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class ShopeePayQrisListenerService : NotificationListenerService() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var store: QrisConfigStore
    private var lastFingerprint: String = ""
    private var lastSentAt: Long = 0L

    override fun onCreate() {
        super.onCreate()
        store = QrisConfigStore(applicationContext)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        val config = store.load()
        if (!config.isRunning) return

        val pkg = sbn.packageName.orEmpty().lowercase()
        if (pkg !in config.allowedPackages) return

        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
        val text = (bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()).trim()
        val combined = "$title $text".lowercase()

        if (!isShopeePayQrisPayment(combined)) return

        val fingerprint = "$pkg|$title|$text"
        val now = System.currentTimeMillis()
        if (fingerprint == lastFingerprint && (now - lastSentAt) < 10_000L) return
        lastFingerprint = fingerprint
        lastSentAt = now

        val payload = JSONObject().apply {
            put("source", "shopeepay_qris")
            put("package_name", sbn.packageName)
            put("title", title)
            put("message", text)
            put("post_time_ms", sbn.postTime)
            put("device_time_ms", now)
        }.toString()

        ioExecutor.execute {
            postToServer(config.serverUrl, config.apiKey, payload, "$title: $text")
        }
    }

    private fun isShopeePayQrisPayment(lowerContent: String): Boolean {
        val blockedPromo = listOf("voucher", "diskon", "cashback promo", "gratis ongkir", "klaim", "iklan")
        if (blockedPromo.any { lowerContent.contains(it) }) return false

        val hasQris = lowerContent.contains("qris") || lowerContent.contains("qr code")
        val hasIncomingSignal = lowerContent.contains("diterima") ||
            lowerContent.contains("berhasil") ||
            lowerContent.contains("masuk") ||
            lowerContent.contains("pembayaran") ||
            lowerContent.contains("rp")

        return hasQris && hasIncomingSignal
    }

    private fun postToServer(serverUrl: String, apiKey: String, payload: String, preview: String) {
        if (serverUrl.isBlank()) {
            store.recordResult("URL kosong", preview, incremented = false)
            return
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL(serverUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 8000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                if (apiKey.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }

            val code = conn.responseCode
            if (code in 200..299) {
                store.recordResult("Terkirim ($code)", preview, incremented = true)
            } else {
                store.recordResult("Gagal HTTP $code", preview, incremented = false)
            }
        } catch (e: Exception) {
            store.recordResult("Error: ${e.javaClass.simpleName}", preview, incremented = false)
        } finally {
            conn?.disconnect()
        }
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }
}
