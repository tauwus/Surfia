package com.ayomancing.surfia.child.monitor

import com.ayomancing.surfia.data.model.knownAppName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The name the child's phone shows for an app ("TikTok" for com.ss.android.ugc.trill), sent with
 * usage, incidents and rules because the parent's phone can't look up the child's apps.
 * Launcher apps are visible through the manifest's `<queries>`; anything else falls back to a
 * few well-known names, then to the package name. Results are cached for the process.
 */
class AppLabels(context: Context) {
    private val packageManager = context.applicationContext.packageManager
    private val cache = HashMap<String, String>()

    fun of(packageName: String): String = cache.getOrPut(packageName) {
        lookUp(packageName) ?: knownAppName(packageName) ?: packageName
    }

    private fun lookUp(packageName: String): String? = try {
        // The int-flags overload: the ApplicationInfoFlags one is API 33+ and crashes on API 30.
        @Suppress("DEPRECATION")
        val info = packageManager.getApplicationInfo(packageName, 0)
        packageManager.getApplicationLabel(info).toString().trim().takeIf { it.isNotEmpty() && it != packageName }
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
}
