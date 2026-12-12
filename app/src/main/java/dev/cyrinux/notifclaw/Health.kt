package dev.cyrinux.notifclaw

/**
 * Whether the listener can actually receive notifications.
 * UNBOUND is the silent failure: access is granted but Android (or HyperOS autostart) never bound it.
 */
enum class Health(val needsRebind: Boolean) {
    OK(false),
    NO_ACCESS(false),
    UNBOUND(true);

    companion object {
        fun of(granted: Boolean, connected: Boolean): Health = when {
            !granted -> NO_ACCESS
            !connected -> UNBOUND
            else -> OK
        }
    }
}
