package id.rilzz.kuperqris

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QrisConfig(
    val isRunning: Boolean = false,
    val serverUrl: String = "http://192.168.1.10:8000/webhook/qris",
    val apiKey: String = "",
    val allowedPackages: Set<String> = setOf("com.shopeepay.id"),
    val ttlSeconds: Int = 15,
    val filterStrictQris: Boolean = true,
    val lastStatus: String = "Idle",
    val lastCheckStatus: String = "Belum dicek",
    val lastCheckTime: Long = 0L,
    val forwardedCount: Int = 0,
    val pendingQueueCount: Int = 0,
    val lastLatencyMs: Long = -1L
)

data class LogItem(
    val timestamp: Long,
    val title: String,
    val status: String
)

class QrisConfigStore(context: Context) {
    private val prefs = context.getSharedPreferences("kuper_qris_prefs", Context.MODE_PRIVATE)

    fun load(): QrisConfig {
        val rawPkgs = prefs.getString("packages", "com.shopeepay.id") ?: "com.shopeepay.id"
        val pkgs = rawPkgs.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        val queueArr = runCatching { JSONArray(prefs.getString("retry_queue", "[]")) }.getOrElse { JSONArray() }
        return QrisConfig(
            isRunning = prefs.getBoolean("is_running", false),
            serverUrl = prefs.getString("server_url", "http://192.168.1.10:8000/webhook/qris").orEmpty(),
            apiKey = prefs.getString("api_key", "").orEmpty(),
            allowedPackages = if (pkgs.isEmpty()) setOf("com.shopeepay.id") else pkgs,
            ttlSeconds = prefs.getInt("ttl_seconds", 15).coerceIn(5, 300),
            filterStrictQris = prefs.getBoolean("filter_strict_qris", true),
            lastStatus = prefs.getString("last_status", "Idle").orEmpty(),
            lastCheckStatus = prefs.getString("last_check_status", "Belum dicek").orEmpty(),
            lastCheckTime = prefs.getLong("last_check_time", 0L),
            forwardedCount = prefs.getInt("forwarded_count", 0),
            pendingQueueCount = queueArr.length(),
            lastLatencyMs = prefs.getLong("last_latency_ms", -1L)
        )
    }

    fun saveConfig(
        isRunning: Boolean,
        serverUrl: String,
        apiKey: String,
        packagesCsv: String,
        ttlSeconds: Int,
        filterStrictQris: Boolean
    ) {
        prefs.edit()
            .putBoolean("is_running", isRunning)
            .putString("server_url", serverUrl.trim())
            .putString("api_key", apiKey.trim())
            .putString("packages", packagesCsv.trim())
            .putInt("ttl_seconds", ttlSeconds.coerceIn(5, 300))
            .putBoolean("filter_strict_qris", filterStrictQris)
            .apply()
    }

    fun recordResult(status: String, preview: String, incremented: Boolean) {
        val currentCount = prefs.getInt("forwarded_count", 0)
        prefs.edit()
            .putString("last_status", status)
            .putInt("forwarded_count", if (incremented) currentCount + 1 else currentCount)
            .apply()
        appendLog(preview, status)
    }

    fun recordHealthCheck(status: String, latencyMs: Long) {
        prefs.edit()
            .putString("last_check_status", status)
            .putLong("last_check_time", System.currentTimeMillis())
            .putLong("last_latency_ms", latencyMs)
            .apply()
    }

    fun enqueueRetry(payload: String, preview: String) {
        val arr = runCatching { JSONArray(prefs.getString("retry_queue", "[]")) }.getOrElse { JSONArray() }
        if (arr.length() >= 100) return
        val item = JSONObject().apply {
            put("payload", payload)
            put("preview", preview)
            put("ts", System.currentTimeMillis())
        }
        arr.put(item)
        prefs.edit().putString("retry_queue", arr.toString()).apply()
    }

    fun getRetryQueue(): List<JSONObject> {
        val arr = runCatching { JSONArray(prefs.getString("retry_queue", "[]")) }.getOrElse { JSONArray() }
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { add(it) }
            }
        }
    }

    fun saveRetryQueue(items: List<JSONObject>) {
        val arr = JSONArray()
        items.takeLast(100).forEach { arr.put(it) }
        prefs.edit().putString("retry_queue", arr.toString()).apply()
    }

    fun clearLogs() {
        prefs.edit().putString("logs_json", "[]").apply()
    }

    fun appendLog(summary: String, status: String) {
        val arr = runCatching {
            JSONArray(prefs.getString("logs_json", "[]"))
        }.getOrElse { JSONArray() }

        val entry = JSONObject().apply {
            put("ts", System.currentTimeMillis())
            put("summary", summary)
            put("status", status)
        }

        val next = JSONArray().put(entry)
        for (i in 0 until minOf(arr.length(), 49)) {
            next.put(arr.get(i))
        }
        prefs.edit().putString("logs_json", next.toString()).apply()
    }

    fun getLogs(): List<LogItem> {
        val arr = runCatching {
            JSONArray(prefs.getString("logs_json", "[]"))
        }.getOrElse { JSONArray() }

        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    LogItem(
                        timestamp = obj.optLong("ts"),
                        title = obj.optString("summary", "-"),
                        status = obj.optString("status", "-")
                    )
                )
            }
        }
    }
}
