package dev.cyrinux.notifclaw

import org.json.JSONObject

/** One-line summary of ZeroClaw's /webhook answer, for the log and the status line. */
object Reply {
    const val MAX = 200
    private val FIELDS = listOf("response", "reply", "message", "content", "text")

    fun summary(body: String): String {
        val text = extract(body).replace(Regex("\\s+"), " ").trim()
        return if (text.length > MAX) text.take(MAX) + "…" else text
    }

    private fun extract(body: String): String {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return body
        return FIELDS.firstNotNullOfOrNull { key -> json.optString(key, "").takeIf { it.isNotBlank() } } ?: body
    }
}
