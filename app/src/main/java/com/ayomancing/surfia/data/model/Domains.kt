package com.ayomancing.surfia.data.model

import java.net.URI
import java.net.URLEncoder

/**
 * The domain key used for rules and logs: host only, lowercase, without "www." and port.
 * Accepts full URLs ("https://www.Example.com/a?b") or bare hosts ("example.com").
 * Returns "" when nothing host-like is found.
 */
fun normalizeDomain(urlOrHost: String): String {
    val raw = urlOrHost.trim()
    if (raw.isEmpty()) return ""
    val withScheme = if ("://" in raw) raw else "http://$raw"
    val host = runCatching { URI(withScheme).host }.getOrNull()
        ?: raw.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    return host.lowercase().substringBefore(':').removePrefix("www.").trim('.')
}

/** True when [domain] is [ruleDomain] or one of its subdomains ("m.example.com" matches "example.com"). */
fun domainMatches(domain: String, ruleDomain: String): Boolean =
    domain == ruleDomain || domain.endsWith(".$ruleDomain")

/**
 * The page part of a web address, for page rules: path and query, without the fragment or a
 * trailing "/"; "/" for a site's start page. Works with and without a scheme, as browsers'
 * address bars show both. "" when [url] has no host part (an app package, blank).
 *
 * "" never names a page: a rule with an empty path covers the whole domain.
 */
fun pagePath(url: String): String {
    val raw = url.trim()
    if (normalizeDomain(raw).isEmpty()) return ""
    val noScheme = raw.substringAfter("://")
    val slash = noScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
    if (slash < 0) return "/"
    val rest = noScheme.substring(slash).substringBefore('#')
    val path = rest.substringBefore('?').trimEnd('/').ifEmpty { "/" }
    val query = rest.substringAfter('?', "")
    return if (query.isEmpty()) path else "$path?$query"
}

/**
 * Apps a parent's rule never blocks, so a child can always reach Settings, make a call or get
 * emergency help: the child's phone skips their rules, and the parent's screens offer no Blokir.
 */
fun isAlwaysAllowedApp(packageName: String): Boolean =
    packageName in ALWAYS_ALLOWED_APPS || "emergency" in packageName.lowercase()

private val ALWAYS_ALLOWED_APPS = setOf(
    "com.android.settings",
    "com.android.phone",
    "com.android.server.telecom",
    "com.android.dialer",
    "com.google.android.dialer",
    "com.samsung.android.dialer",
    "com.samsung.android.incallui",
    "com.android.incallui",
    "com.android.emergency",
    "com.google.android.apps.safetyhub",
    "com.android.permissioncontroller",
    "com.google.android.permissioncontroller",
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
)

/**
 * Names of popular apps, for when the child's phone couldn't send one (incidents from before
 * app names were stored, or an app PackageManager can't see). Null for the rest.
 */
fun knownAppName(packageName: String): String? = KNOWN_APP_NAMES[packageName]

private val KNOWN_APP_NAMES = mapOf(
    "com.ss.android.ugc.trill" to "TikTok",
    "com.zhiliaoapp.musically" to "TikTok",
    "com.ss.android.ugc.aweme.lite" to "TikTok Lite",
    "com.google.android.youtube" to "YouTube",
    "com.instagram.android" to "Instagram",
    "com.facebook.katana" to "Facebook",
    "com.whatsapp" to "WhatsApp",
    "com.twitter.android" to "X",
    "com.roblox.client" to "Roblox",
    "com.mobile.legends" to "Mobile Legends",
    "com.dts.freefireth" to "Free Fire",
)

/** The id (and Firestore document id) of the rule that blocks an app; package names keep their case. */
fun appRuleKey(packageName: String, childId: String? = null): String =
    if (childId.isNullOrBlank()) "app:$packageName" else "app:$childId:$packageName"

/** A rule's id (also its Firestore document id): the domain, or the domain and its encoded page. */
fun ruleKey(domain: String, path: String, childId: String? = null): String {
    val base = if (path.isEmpty()) domain else domain + URLEncoder.encode(path, "UTF-8") // The Charset overload is API 33+.
    return if (childId.isNullOrBlank()) base else "child:$childId~$base"
}
