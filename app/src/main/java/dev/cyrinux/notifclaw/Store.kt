package dev.cyrinux.notifclaw

import android.content.Context
import android.content.SharedPreferences

/** SharedPreferences-backed settings. Every write stores a new value; nothing is mutated in place. */
class Store(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("notifclaw", Context.MODE_PRIVATE)

    fun config(): Config = Config(
        enabled = prefs.getBoolean(K_ENABLED, false),
        url = prefs.getString(K_URL, "") ?: "",
        token = prefs.getString(K_TOKEN, "") ?: "",
        agent = prefs.getString(K_AGENT, "default") ?: "default",
        prefix = prefs.getString(K_PREFIX, null) ?: Config.DEFAULT_PREFIX,
        mode = runCatching { Mode.valueOf(prefs.getString(K_MODE, null) ?: "") }.getOrDefault(Mode.OPT_IN),
        selected = prefs.getStringSet(K_SELECTED, null)?.toSet() ?: emptySet(),
    )

    fun save(c: Config) {
        prefs.edit()
            .putBoolean(K_ENABLED, c.enabled)
            .putString(K_URL, c.url.trim())
            .putString(K_TOKEN, c.token.trim())
            .putString(K_AGENT, c.agent.trim())
            .putString(K_PREFIX, c.prefix)
            .putString(K_MODE, c.mode.name)
            .putStringSet(K_SELECTED, c.selected.toSet())
            .apply()
    }

    /** Packages that posted at least one notification, so non-launcher apps can be picked too. */
    fun seenPackages(): Set<String> = prefs.getStringSet(K_SEEN, null)?.toSet() ?: emptySet()

    fun markSeen(pkg: String) {
        val seen = seenPackages()
        if (pkg !in seen) prefs.edit().putStringSet(K_SEEN, seen + pkg).apply()
    }

    fun lastStatus(): String = prefs.getString(K_STATUS, "") ?: ""

    fun setLastStatus(status: String) {
        prefs.edit().putString(K_STATUS, status).apply()
    }

    private companion object {
        const val K_ENABLED = "enabled"
        const val K_URL = "url"
        const val K_TOKEN = "token"
        const val K_AGENT = "agent"
        const val K_PREFIX = "prefix"
        const val K_MODE = "mode"
        const val K_SELECTED = "selected"
        const val K_SEEN = "seen"
        const val K_STATUS = "last_status"
    }
}
