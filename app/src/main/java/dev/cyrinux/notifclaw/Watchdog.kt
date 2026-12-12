package dev.cyrinux.notifclaw

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log

/** Listener health checks, rebind requests and the "not receiving" warning. */
object Watchdog {
    private const val TAG = "NotifClaw"
    private const val JOB_ID = 1
    private const val PERIOD_MS = 15 * 60 * 1000L
    private const val CHANNEL = "watchdog"
    private const val WARN_ID = 1
    const val RECHECK_DELAY_MS = 10_000L

    fun health(context: Context): Health {
        val granted = context.getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(listener(context))
        return Health.of(granted, NotifListener.connected)
    }

    fun requestRebind(context: Context) {
        Log.i(TAG, "listener not connected, requesting rebind")
        runCatching { NotificationListenerService.requestRebind(listener(context)) }
            .onFailure { Log.w(TAG, "requestRebind failed: ${it.message}") }
    }

    fun schedule(context: Context) {
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, WatchdogJob::class.java))
            .setPeriodic(PERIOD_MS)
            .setPersisted(true)
            .build()
        context.getSystemService(JobScheduler::class.java).schedule(job)
    }

    fun warn(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Listener health", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = android.app.Notification.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("NotifClaw is not receiving notifications")
            .setContentText("Android did not bind the listener. Enable Autostart for NotifClaw.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(WARN_ID, n) }.onFailure { Log.w(TAG, "warn failed: ${it.message}") }
    }

    fun clearWarning(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(WARN_ID)
    }

    /** HyperOS/MIUI autostart page, falling back to the app's system settings page. */
    fun autostartIntents(context: Context): List<Intent> = listOf(
        Intent().setComponent(
            ComponentName(
                "com.miui.securitycenter",
                "com.miui.permcenter.autostart.AutoStartManagementActivity",
            ),
        ),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
    )

    private fun listener(context: Context) = ComponentName(context, NotifListener::class.java)
}

/** Every ~15 min: if access is granted but the listener is not bound, rebind, then warn if still down. */
class WatchdogJob : JobService() {
    private val handler = Handler(Looper.getMainLooper())

    override fun onStartJob(params: JobParameters): Boolean {
        if (!Watchdog.health(this).needsRebind) return false
        Watchdog.requestRebind(this)
        handler.postDelayed({
            if (Watchdog.health(this).needsRebind) Watchdog.warn(this)
            jobFinished(params, false)
        }, Watchdog.RECHECK_DELAY_MS)
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        handler.removeCallbacksAndMessages(null)
        return false
    }
}
