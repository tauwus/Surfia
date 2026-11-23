package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory

/** Where a verdict came from. */
enum class VerdictSource {
    /** A parent whitelist/blacklist rule for the domain. */
    Rule,
    /** Jev, through the Surfia Worker's /v1/classify endpoints. */
    Jev,
    /** The offline keyword fallback (no network, Jev error, or demo mode). */
    Keyword,
    /** A recent result for the same content, from the in-memory cache. */
    Cache,
    /**
     * Nothing was judged: Jev couldn't answer an image (offline, rate limit) and keywords can't
     * judge images. [Verdict.blocked] is false, but callers that hide content until it is
     * checked should keep it hidden and may ask again later.
     */
    Unavailable,
}

/**
 * The classifier's answer. [category] is the most likely one; [blocked] applies the threshold:
 * negative content is blocked when its probability ≥ the threshold, or when a rule says so.
 */
data class Verdict(
    val category: ContentCategory,
    val confidence: Float,
    val probabilities: Map<ContentCategory, Float>,
    val blocked: Boolean,
    val source: VerdictSource,
)

/**
 * Fungsi 1: decides whether content may be shown on a child device. Implementations check the
 * family's domain rules first, then ask Jev, and fall back to keywords when Jev can't answer.
 * Safe to call from any coroutine; does network work off the main thread.
 */
interface ContentClassifier {
    /** [url] may be null for text seen in other apps. [text] is the visible page text (trimmed by the implementation). */
    suspend fun classifyText(url: String?, text: String): Verdict

    /** A PNG or JPEG of one image (or video frame), at least 280×280 px. */
    suspend fun classifyImage(url: String?, image: ByteArray, format: ImageFormat): Verdict

    /** Rule-only check for a URL, before loading it (no network). Null = no rule for this domain. */
    fun ruleVerdict(url: String): Verdict?

    /**
     * Judges a site by its name, before its page is read: [DomainKeywords] at once, then Jev.
     * [domain] is normalized. Null when it couldn't be decided (Jev unreachable); the caller
     * then relies on the page text and may ask again later. Rules are not applied here.
     */
    suspend fun classifyDomain(domain: String): Verdict?
}

enum class ImageFormat(val id: String) { Png("png"), Jpeg("jpeg") }

/** Default probability a negative category needs before content is blocked. */
const val DEFAULT_BLOCK_THRESHOLD = 0.6f
