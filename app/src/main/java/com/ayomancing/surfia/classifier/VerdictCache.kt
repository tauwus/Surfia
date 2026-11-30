package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.normalizeDomain
import java.security.MessageDigest
import java.util.Locale

/**
 * In-memory LRU of recent verdicts, so the same page text or image isn't sent to the LLM again within
 * [ttlMillis]. Thread-safe. Keys come from [textKey] / [imageKey] / [domainKey].
 */
class VerdictCache(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS,
) {
    private class Entry(val verdict: Verdict, val storedAt: Long)

    // accessOrder = true makes iteration order least-recently-used first.
    private val entries = object : LinkedHashMap<String, Entry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?): Boolean =
            size > maxEntries
    }

    /** The cached verdict for [key], or null when missing or older than the TTL at [nowMillis]. */
    fun get(key: String, nowMillis: Long): Verdict? = synchronized(entries) {
        val entry = entries[key] ?: return null
        if (nowMillis - entry.storedAt >= ttlMillis) {
            entries.remove(key)
            null
        } else {
            entry.verdict
        }
    }

    fun put(key: String, verdict: Verdict, nowMillis: Long) {
        synchronized(entries) { entries[key] = Entry(verdict, nowMillis) }
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
    }

    val size: Int get() = synchronized(entries) { entries.size }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 200
        const val DEFAULT_TTL_MILLIS = 10 * 60 * 1000L

        private val whitespace = Regex("\\s+")

        /** Normalized domain + SHA-256 of the text (lowercased, whitespace collapsed). */
        fun textKey(url: String?, text: String): String {
            val normalized = text.lowercase(Locale.ROOT).replace(whitespace, " ").trim()
            return "t|${domainOf(url)}|${sha256(normalized.toByteArray(Charsets.UTF_8))}"
        }

        /** Normalized domain + SHA-256 of the image bytes. */
        fun imageKey(url: String?, image: ByteArray, context: ImageContext = ImageContext.Page): String =
            "i|${context.id}|${domainOf(url)}|${sha256(image)}"

        /** A site judged by its name only. */
        fun domainKey(domain: String): String = "d|${domain.lowercase(Locale.ROOT)}"

        private fun domainOf(url: String?): String = url?.let(::normalizeDomain).orEmpty()

        private fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
