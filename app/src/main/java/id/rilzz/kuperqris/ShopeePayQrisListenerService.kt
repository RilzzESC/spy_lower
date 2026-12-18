package id.rilzz.kuperqris

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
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

        if (config.filterStrictQris && !isShopeePayQrisPayment(combined)) {
            store.appendLog("[$pkg] $title: $text", "Dilewati (bukan QRIS)")
            return
        }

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
            val res = NetworkClient.postJson(config.serverUrl, config.apiKey, payload)
            store.recordResult(res.message, "$title: $text", incremented = res.ok)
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

    override fun onDestroy() {
        ioExecutor.shutdownNow()
        super.onDestroy()
    }
}
