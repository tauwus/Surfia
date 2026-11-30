package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.data.model.isAlwaysAllowedApp
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings

/**
 * Decides which foreground apps get a screenshot ([ScreenCapture]). Surfia screenshots the apps a
 * child actually opens (media, social, galleries) and skips surfaces that aren't content:
 * - Surfia itself (its own screens and the Konten diblokir cover);
 * - the system UI and bare "android" system dialogs;
 * - the home launcher;
 * - the active keyboard;
 * - browsers, which are already covered by the text path ([ScreenMonitor]).
 *
 * It also decides which apps count for the parent's app report ([shouldTrack]) and which ones a
 * parent's rule may block ([canBlock]): never Surfia, the system, the launcher, the keyboard,
 * Settings or the phone and emergency apps, so a child can always call for help.
 */
class MonitoredApps private constructor(
    private val ownPackage: String,
    private val skip: Set<String>,
) {
    fun shouldMonitor(packageName: String): Boolean {
        if (packageName.isEmpty() || packageName == ownPackage) return false
        if (!packageName.contains('.')) return false // bare "android" and the like
        if (packageName in skip) return false
        if (packageName in ALWAYS_SKIP) return false
        return !BrowserApps.isBrowser(packageName)
    }

    /** Apps whose time goes in the parent's report: what [shouldMonitor] takes, plus browsers. */
    fun shouldTrack(packageName: String): Boolean =
        shouldMonitor(packageName) || BrowserApps.isBrowser(packageName)

    /** Whether a parent's app rule may take [packageName] off the screen. */
    fun canBlock(packageName: String): Boolean =
        shouldTrack(packageName) && !isAlwaysAllowedApp(packageName)

    companion object {
        private val ALWAYS_SKIP = setOf("com.android.systemui")


        fun of(context: Context): MonitoredApps {
            val app = context.applicationContext
            val skip = buildSet {
                addAll(homePackages(app))
                currentImePackage(app)?.let(::add)
            }
            return MonitoredApps(app.packageName, skip)
        }

        private fun homePackages(context: Context): Set<String> {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return context.packageManager
                .queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
                .toSet()
        }

        private fun currentImePackage(context: Context): String? =
            Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
                ?.substringBefore('/')
                ?.takeIf { it.isNotEmpty() }
    }
}
