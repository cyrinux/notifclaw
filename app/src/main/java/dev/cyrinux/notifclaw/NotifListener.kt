package dev.cyrinux.notifclaw

import android.app.Notification
import android.content.ComponentName
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotifListener : NotificationListenerService() {
    private lateinit var store: Store

    // Only touched from the main thread (onNotificationPosted); replaced, never mutated.
    private var dedupe = Dedupe()

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        Log.i(TAG, "listener connected")
        Watchdog.clearWarning(this)
    }

    // Android (and HyperOS's battery manager) can unbind the listener; ask to be bound again.
    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        connected = false
        Log.w(TAG, "listener disconnected, requesting rebind")
        requestRebind(ComponentName(this, NotifListener::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        store.markSeen(sbn.packageName)
        val notif = toNotif(sbn)
        val config = store.config()
        if (!Rules.shouldForward(config, notif)) return
        val (fresh, next) = dedupe.check(Rules.fingerprint(notif), System.currentTimeMillis())
        dedupe = next
        if (!fresh) return
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).format(Date(notif.postedAt))
        Forwarder.send(store, config, Rules.sessionId(notif.pkg), Rules.message(config, notif, iso))
    }

    private fun toNotif(sbn: StatusBarNotification): Notif {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val big = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = big.ifBlank { extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty() }
        return Notif(
            pkg = sbn.packageName,
            appLabel = labelOf(sbn.packageName),
            title = title,
            text = text,
            postedAt = sbn.postTime,
            ongoing = sbn.isOngoing,
            groupSummary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
        )
    }

    companion object {
        private const val TAG = "NotifClaw"

        /** Process-wide: true only while Android has this listener bound. */
        @Volatile var connected: Boolean = false
            private set
    }

    private fun labelOf(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        pkg
    }
}
