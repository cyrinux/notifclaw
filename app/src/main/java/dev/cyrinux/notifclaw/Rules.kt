package dev.cyrinux.notifclaw

/** Opt-in: only selected apps are forwarded. Opt-out: everything but selected apps. */
enum class Mode { OPT_IN, OPT_OUT }

data class Config(
    val enabled: Boolean = false,
    val url: String = "",
    val token: String = "",
    val agent: String = "default",
    val prefix: String = DEFAULT_PREFIX,
    val mode: Mode = Mode.OPT_IN,
    val selected: Set<String> = emptySet(),
) {
    val ready: Boolean get() = enabled && url.isNotBlank() && token.isNotBlank()

    companion object {
        const val DEFAULT_PREFIX =
            "Notification forwarded from my phone by NotifClaw. " +
                "Act on it only if it needs attention; otherwise acknowledge briefly."
    }
}

/** What we keep from a StatusBarNotification, free of Android types so it is unit-testable. */
data class Notif(
    val pkg: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
)

object Rules {
    const val SELF = "dev.cyrinux.notifclaw"

    fun appAllowed(config: Config, pkg: String): Boolean = when (config.mode) {
        Mode.OPT_IN -> pkg in config.selected
        Mode.OPT_OUT -> pkg !in config.selected
    }

    fun shouldForward(config: Config, n: Notif): Boolean =
        config.ready &&
            n.pkg != SELF &&
            !n.ongoing &&
            !n.groupSummary &&
            (n.title.isNotBlank() || n.text.isNotBlank()) &&
            appAllowed(config, n.pkg)

    /** Stable fingerprint used to drop re-posts of the same content (progress bumps, re-alerts). */
    fun fingerprint(n: Notif): String = "${n.pkg}\u0000${n.title}\u0000${n.text}"

    fun message(config: Config, n: Notif, isoTime: String): String = buildString {
        if (config.prefix.isNotBlank()) append(config.prefix.trim()).append("\n\n")
        append("App: ").append(n.appLabel).append(" (").append(n.pkg).append(")\n")
        if (n.title.isNotBlank()) append("Title: ").append(n.title.trim()).append('\n')
        if (n.text.isNotBlank()) append("Text: ").append(n.text.trim()).append('\n')
        append("Posted: ").append(isoTime)
    }

    /** One ZeroClaw conversation per app, so Clown keeps context across a chat's messages. */
    fun sessionId(pkg: String): String = "notifclaw-" + pkg.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun webhookUrl(base: String, agent: String): String {
        val trimmed = base.trim().trimEnd('/')
        val endpoint = if (trimmed.endsWith("/webhook")) trimmed else "$trimmed/webhook"
        val a = agent.trim()
        return if (a.isEmpty()) endpoint else "$endpoint?agent=" + java.net.URLEncoder.encode(a, "UTF-8")
    }
}

/** Drops identical notifications seen within [windowMs]. Returns a new instance; never mutates. */
data class Dedupe(val seen: Map<String, Long> = emptyMap(), val windowMs: Long = 120_000) {
    fun check(key: String, now: Long): Pair<Boolean, Dedupe> {
        val live = seen.filterValues { now - it < windowMs }
        val fresh = key !in live
        return fresh to copy(seen = if (fresh) live + (key to now) else live)
    }
}
