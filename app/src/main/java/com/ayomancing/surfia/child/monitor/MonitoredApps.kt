package com.ayomancing.surfia.child.monitor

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
