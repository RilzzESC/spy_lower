package id.rilzz.kuperqris

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.regex.Pattern

class ShopeePayQrisListenerService : NotificationListenerService() {

    private val ioExecutor = Executors.newSingleThreadExecutor()
    private lateinit var store: QrisConfigStore
    private var lastFingerprint: String = ""
    private var lastSentAt: Long = 0L

    override fun onCreate() {
        super.onCreate()
        store = QrisConfigStore(applicationContext)
        Log.d(TAG, "onCreate")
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

        Log.d(TAG, "pkg=$pkg title=$title text=$text")

        if (config.filterStrictQris && !isShopeePayPayment(combined)) {
            store.appendLog("[$pkg] $title: $text", "Dilewati (bukan payment)")
            return
        }

        val fingerprint = "$pkg|$title|$text"
        val now = System.currentTimeMillis()
        if (fingerprint == lastFingerprint && (now - lastSentAt) < 10_000L) return
        lastFingerprint = fingerprint
        lastSentAt = now

        val refCode = extractRef(combined)
        val amountRaw = extractAmount(combined)

        val payload = JSONObject().apply {
            put("source", "shopeepay_payment")
            put("package_name", sbn.packageName)
            put("title", title)
            put("message", text)
            put("amount_raw", amountRaw)
            put("ref_code", refCode)
            put("post_time_ms", sbn.postTime)
            put("device_time_ms", now)
        }.toString()

        val preview = "$title: $text"
        ioExecutor.execute {
            val res = NetworkClient.postJson(config.serverUrl, config.apiKey, payload)
            if (res.ok) {
                store.recordResult(res.message, preview, incremented = true)
            } else {
                store.enqueueRetry(payload, preview)
                store.recordResult("Queued (${res.message})", preview, incremented = false)
            }
        }
    }

    private fun isShopeePayPayment(lowerContent: String): Boolean {
        val blockedPromo = listOf("voucher", "diskon", "cashback promo", "gratis ongkir", "klaim", "iklan")
        if (blockedPromo.any { lowerContent.contains(it) }) return false

        val hasPaymentSignal = lowerContent.contains("payment of") ||
            lowerContent.contains("has been received") ||
            lowerContent.contains("received") ||
            lowerContent.contains("pembayaran") ||
            lowerContent.contains("diterima") ||
            lowerContent.contains("berhasil") ||
            lowerContent.contains("qris") ||
            lowerContent.contains("qr code")

        val hasCurrency = lowerContent.contains("rp") || lowerContent.contains("idr")
        return hasPaymentSignal && hasCurrency
    }

    private fun extractAmount(lowerContent: String): String {
        val matcher = Pattern.compile("(?:rp|idr)\s*[0-9][0-9.,]*").matcher(lowerContent)
        return if (matcher.find()) matcher.group().trim() else ""
    }

    private fun extractRef(lowerContent: String): String {
        val matcher = Pattern.compile("ref[:\s]+([a-z0-9_-]+)").matcher(lowerContent)
        return if (matcher.find()) matcher.group(1).orEmpty() else ""
    }

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        const val TAG = "ShopeePayQrisListenerService"
    }
}
