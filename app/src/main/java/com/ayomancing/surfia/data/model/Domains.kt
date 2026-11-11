package com.ayomancing.surfia.data.model

import java.net.URI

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
