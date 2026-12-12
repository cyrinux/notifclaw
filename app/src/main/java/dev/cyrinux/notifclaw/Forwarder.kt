package dev.cyrinux.notifclaw

import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** POSTs {"message": ...} to ZeroClaw's /webhook with the paired bearer token. */
object Forwarder {
    private const val TAG = "NotifClaw"
    private const val CONNECT_TIMEOUT_MS = 15_000
    // /webhook is synchronous: it answers once the agent turn is done.
    private const val READ_TIMEOUT_MS = 300_000
    private val BACKOFF_MS = longArrayOf(0, 5_000, 30_000)

    // A few workers so one slow agent turn does not hold every other notification back.
    private val pool = Executors.newFixedThreadPool(3)

    fun send(store: Store, config: Config, sessionId: String, message: String) {
        pool.execute { deliver(store, config, sessionId, message) }
    }

    private fun deliver(store: Store, config: Config, sessionId: String, message: String) {
        val url = Rules.webhookUrl(config.url, config.agent)
        var outcome = "not sent"
        for ((attempt, delay) in BACKOFF_MS.withIndex()) {
            if (delay > 0) Thread.sleep(delay)
            val result = runCatching { post(url, config.token, sessionId, message) }
            outcome = result.fold({ "HTTP $it" }, { "error: ${it.javaClass.simpleName}: ${it.message}" })
            val code = result.getOrNull()
            if (code != null && code < 500 && code != 429) break
            Log.w(TAG, "attempt ${attempt + 1} to $sessionId failed: $outcome")
        }
        if (outcome.startsWith("HTTP 2")) Log.i(TAG, "delivered to $sessionId: $outcome")
        else Log.w(TAG, "gave up on $sessionId: $outcome")
        store.setLastStatus("${now()} · $sessionId · $outcome")
    }

    private fun post(url: String, token: String, sessionId: String, message: String): Int {
        val body = JSONObject().put("message", message).toString().toByteArray(Charsets.UTF_8)
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.doOutput = true
            conn.setFixedLengthStreamingMode(body.size)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("X-Session-Id", sessionId)
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            // Drain so the connection can be reused; the agent's answer is not needed here.
            runCatching { (if (code < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes() } }
            return code
        } finally {
            conn.disconnect()
        }
    }

    fun now(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).format(Date())
}
