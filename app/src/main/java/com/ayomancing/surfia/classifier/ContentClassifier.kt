package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory

/** Where a verdict came from. */
enum class VerdictSource {
    /** A parent whitelist/blacklist rule for the domain. */
    Rule,
    /** The Gemini LLM (Google AI Studio), through the Surfia Worker's /v1/classify endpoints. */
    Llm,
    /** The offline keyword fallback (no network, LLM error, or demo mode). */
    Keyword,
    /** A recent result for the same content, from the in-memory cache. */
    Cache,
    /**
     * Nothing was judged: the LLM couldn't answer an image (offline, rate limit) and keywords can't
     * judge images. [Verdict.blocked] is false, but callers that hide content until it is
     * checked should keep it hidden and may ask again later.
     */
    Unavailable,
}

/**
 * The classifier's answer and what to do with the content.
 *
 * - [blocked]: hide the whole page or screen behind the block screen.
 * - [censor]: cover only this image (images in Surfia's browser); the page stays open.
 * - [notifyParent]: file an incident and push it to the parent.
 *
 * With the LLM all three are its own decision (worker/src/gemini.ts); there is no threshold. A
 * rule or the keyword fallback blocks by rule or threshold and always notifies when it blocks.
 */
data class Verdict(
    val category: ContentCategory,
    val confidence: Float,
    val probabilities: Map<ContentCategory, Float>,
    val blocked: Boolean,
    val source: VerdictSource,
    val censor: Boolean = false,
    val notifyParent: Boolean = blocked,
) {
    /** The content must not be seen: blocked, or (an image) covered. */
    val hidden: Boolean get() = blocked || censor
}

/**
 * Fungsi 1: decides whether content may be shown on a child device. Implementations check the
 * family's domain rules first, then ask the LLM, and fall back to keywords when the LLM can't answer.
 * Safe to call from any coroutine; does network work off the main thread.
 */
interface ContentClassifier {
    /** [url] may be null for text seen in other apps. [text] is the visible page text (trimmed by the implementation). */
    suspend fun classifyText(url: String?, text: String): Verdict

    /**
     * A PNG or JPEG of one image (or video frame), at least 280×280 px. [context] says where it was
     * seen: only an image on a browser page can be censored on its own.
     */
    suspend fun classifyImage(
        url: String?,
        image: ByteArray,
        format: ImageFormat,
        context: ImageContext = ImageContext.Page,
    ): Verdict

    /** Rule-only check for a URL, before loading it (no network). Null = no rule for this domain. */
    fun ruleVerdict(url: String): Verdict?

    /**
     * Judges a site by its name, before its page is read: [DomainKeywords] at once, then the LLM.
     * [domain] is normalized. Null when it couldn't be decided (LLM unreachable); the caller
     * then relies on the page text and may ask again later. Rules are not applied here.
     */
    suspend fun classifyDomain(domain: String): Verdict?
}

enum class ImageFormat(val id: String) { Png("png"), Jpeg("jpeg") }

/** Where an image was seen: on a page in Surfia's browser, or a screenshot of another app. */
enum class ImageContext(val id: String) { Page("page"), Screen("screen") }

/** Default probability a negative category needs before content is blocked (keyword fallback only). */
const val DEFAULT_BLOCK_THRESHOLD = 0.6f
