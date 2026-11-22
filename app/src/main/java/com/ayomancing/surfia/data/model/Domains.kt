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

/** A rule's id (also its Firestore document id): the domain, or the domain and its encoded page. */
fun ruleKey(domain: String, path: String): String =
    if (path.isEmpty()) domain else domain + URLEncoder.encode(path, "UTF-8") // The Charset overload is API 33+.
