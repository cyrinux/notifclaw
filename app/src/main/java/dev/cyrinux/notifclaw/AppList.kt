package dev.cyrinux.notifclaw

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable

data class AppEntry(val pkg: String, val label: String, val icon: Drawable?)

object AppList {
    /** Launcher apps + apps seen posting notifications + already-selected packages. Call off the main thread. */
    fun load(context: Context, store: Store): List<AppEntry> {
        val pm = context.packageManager
        val launcher = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
        ).map { it.activityInfo.packageName }
        val pkgs = (launcher + store.seenPackages() + store.config().selected).toSet() - Rules.SELF
        return pkgs.map { entry(pm, it) }.sortedBy { it.label.lowercase() }
    }

    private fun entry(pm: PackageManager, pkg: String): AppEntry = try {
        val info = pm.getApplicationInfo(pkg, 0)
        AppEntry(pkg, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info))
    } catch (e: PackageManager.NameNotFoundException) {
        AppEntry(pkg, pkg, null)
    }
}
