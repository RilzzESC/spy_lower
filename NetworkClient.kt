package id.rilzz.kuperqris

import android.util.Log
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class HttpResult(
    val ok: Boolean,
    val code: Int,
    val latencyMs: Long,
    val message: String
)

object NetworkClient {
    private const val TAG = "NetworkClient"

    fun deriveHealthUrl(webhookUrl: String): String {
        val trimmed = webhookUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return runCatching {
            val u = URL(trimmed)
            val portPart = if (u.port != -1) ":${u.port}" else ""
            "${u.protocol}://${u.host}$portPart/health"
        }.getOrElse {
            trimmed.substringBefore("/webhook") + "/health"
        }
    }

    fun checkHealth(webhookUrl: String, timeoutMs: Int = 5000): HttpResult {
        val healthUrl = deriveHealthUrl(webhookUrl)
        if (healthUrl.isBlank()) {
            return HttpResult(false, 0, -1L, "URL kosong")
        }
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(healthUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
            }
            val code = conn.responseCode
            val latency = System.currentTimeMillis() - start
            val res = if (code in 200..299) {
                HttpResult(true, code, latency, "Online (${latency}ms)")
            } else {
                HttpResult(false, code, latency, "HTTP $code (${latency}ms)")
            }
            Log.d(TAG, "health $healthUrl -> ${res.message}")
            res
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            Log.e(TAG, "health error $healthUrl", e)
            HttpResult(false, 0, latency, "Offline: ${e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    fun postJson(
        serverUrl: String,
        apiKey: String,
        payload: String,
        timeoutMs: Int = 8000
    ): HttpResult {
        if (serverUrl.isBlank()) {
            return HttpResult(false, 0, -1L, "URL kosong")
        }
        val start = System.currentTimeMillis()
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(serverUrl.trim()).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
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
            val latency = System.currentTimeMillis() - start
            val res = if (code in 200..299) {
                HttpResult(true, code, latency, "Terkirim ($code • ${latency}ms)")
            } else {
                HttpResult(false, code, latency, "Gagal HTTP $code")
            }
            Log.d(TAG, "post $serverUrl -> ${res.message}")
            res
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            Log.e(TAG, "post error $serverUrl", e)
            HttpResult(false, 0, latency, "Error: ${e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }
}
