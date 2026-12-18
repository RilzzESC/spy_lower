package id.rilzz.kuperqris

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class QrisConfig(
    val isRunning: Boolean = false,
    val serverUrl: String = "http://192.168.1.10:8000/webhook/qris",
    val apiKey: String = "",
    val allowedPackages: Set<String> = setOf("com.shopeepay.id"),
    val lastStatus: String = "Idle",
    val forwardedCount: Int = 0,
    val lastPayloadPreview: String = "-"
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
        return QrisConfig(
            isRunning = prefs.getBoolean("is_running", false),
            serverUrl = prefs.getString("server_url", "http://192.168.1.10:8000/webhook/qris").orEmpty(),
            apiKey = prefs.getString("api_key", "").orEmpty(),
            allowedPackages = if (pkgs.isEmpty()) setOf("com.shopeepay.id") else pkgs,
            lastStatus = prefs.getString("last_status", "Idle").orEmpty(),
            forwardedCount = prefs.getInt("forwarded_count", 0),
            lastPayloadPreview = prefs.getString("last_preview", "-").orEmpty()
        )
    }

    fun saveConfig(isRunning: Boolean, serverUrl: String, apiKey: String, packagesCsv: String) {
        prefs.edit()
            .putBoolean("is_running", isRunning)
            .putString("server_url", serverUrl.trim())
            .putString("api_key", apiKey.trim())
            .putString("packages", packagesCsv.trim())
            .apply()
    }

    fun recordResult(status: String, preview: String, incremented: Boolean) {
        val currentCount = prefs.getInt("forwarded_count", 0)
        prefs.edit()
            .putString("last_status", status)
            .putString("last_preview", preview)
            .putInt("forwarded_count", if (incremented) currentCount + 1 else currentCount)
            .apply()
        appendLog(preview, status)
    }

    private fun appendLog(summary: String, status: String) {
        val arr = runCatching {
            JSONArray(prefs.getString("logs_json", "[]"))
        }.getOrElse { JSONArray() }

        val entry = JSONObject().apply {
            put("ts", System.currentTimeMillis())
            put("summary", summary)
            put("status", status)
        }

        val next = JSONArray().put(entry)
        for (i in 0 until minOf(arr.length(), 29)) {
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
