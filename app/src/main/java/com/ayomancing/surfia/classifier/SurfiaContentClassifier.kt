package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.domainMatches
import com.ayomancing.surfia.data.model.pagePath
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Fungsi 1's decision engine: domain rules → cache → DeepSeek LLM ([remote]) → keyword fallback.
 * [classifyDomain] judges a site by its name before its page is read.
 *
 * - [remote] null means the Worker is not configured: text is judged by [KeywordClassifier],
 *   images are always Aman.
 * - [rules] is the family's live rule list (whitelist + blacklist); the most specific matching
 *   domain wins, so a whitelisted `edu.example.com` beats a blacklisted `example.com`. A page
 *   rule (from a decision on an incident) beats any domain rule, but only on that exact page.
 * - A blacklist rule without a negative category (e.g. a site the parent added by hand) reports
 *   [ContentCategory.Pornografi], so a blocked Verdict always carries a negative category. Rules
 *   written from an incident keep the incident's category.
 * - Only LLM answers (and demo-mode keyword answers) are cached. A keyword answer given because
 *   the LLM failed is not cached, so the next call retries the LLM.
 * - [imagePreparer] turns raw PNG/JPEG bytes into the base64 JPEG the callable accepts; it is a
 *   parameter only so tests can avoid android.graphics.
 */
class SurfiaContentClassifier(
    private val remote: RemoteClassifier?,
    private val rules: StateFlow<List<BlockRule>>,
    private val threshold: Float = DEFAULT_BLOCK_THRESHOLD,
    private val cache: VerdictCache = VerdictCache(),
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val imagePreparer: (ByteArray) -> String? = { ImagePreparer.toBase64Jpeg(it) },
    /** Debug trace of why an LLM call failed (error type and message, never content). */
    private val onRemoteFailure: (String) -> Unit = {},
    /** Active child on this device; null on parent devices or in unit tests. */
    private val activeChildId: () -> String? = { null },
) : ContentClassifier {

    override fun ruleVerdict(url: String): Verdict? {
        val domain = normalizeDomain(url)
        if (domain.isEmpty()) return null
        val page = pagePath(url)
        val childId = activeChildId()
        val rule = rules.value
            .filter {
                !it.isApp &&
                    (it.childId == null || it.childId == childId) &&
                    it.domain.isNotEmpty() &&
                    domainMatches(domain, it.domain) &&
                    (it.path.isEmpty() || it.path == page)
            }
            .maxWithOrNull(compareBy<BlockRule>({ it.path.isNotEmpty() }, { it.childId != null }, { it.domain.length }))
            ?: return null
        return if (rule.blocked) {
            val category = rule.category?.takeIf { it.isNegative } ?: ContentCategory.Pornografi
            Verdict(category, 1f, certain(category), blocked = true, source = VerdictSource.Rule)
        } else {
            Verdict(ContentCategory.Aman, 1f, certain(ContentCategory.Aman), blocked = false, source = VerdictSource.Rule)
        }
    }

    override suspend fun classifyText(url: String?, text: String): Verdict {
        url?.let(::ruleVerdict)?.let { return it }

        val trimmed = text.trim()
        if (!hasMeaningfulLength(trimmed)) return safe()
        val payload = trimmed.take(MAX_TEXT_CHARS)

        val key = VerdictCache.textKey(url, payload)
        cache.get(key, nowMillis())?.let { return it.copy(source = VerdictSource.Cache) }

        val remoteResult = remote?.let { r -> callRemote { r.classifyText(payload, url) } }
        val verdict = if (remoteResult != null) {
            verdictFrom(remoteResult.probabilities, VerdictSource.Llm, remoteResult)
        } else {
            val probabilities = withContext(Dispatchers.Default) { KeywordClassifier.probabilities(payload) }
            verdictFrom(probabilities, VerdictSource.Keyword)
        }
        if (remoteResult != null || remote == null) cache.put(key, verdict, nowMillis())
        return verdict
    }

    override suspend fun classifyImage(url: String?, image: ByteArray, format: ImageFormat, context: ImageContext): Verdict {
        url?.let(::ruleVerdict)?.let { return it }
        // Keywords can't judge images; without the LLM an image is shown.
        val client = remote ?: return safe()

        val key = VerdictCache.imageKey(url, image, context)
        cache.get(key, nowMillis())?.let { return it.copy(source = VerdictSource.Cache) }

        val base64 = withContext(Dispatchers.Default) { runCatching { imagePreparer(image) }.getOrNull() }
            ?: return unavailable()
        val result = callRemote(IMAGE_REMOTE_TIMEOUT_MILLIS) {
            client.classifyImage(base64, ImageFormat.Jpeg, url, context)
        } ?: return unavailable()
        return verdictFrom(result.probabilities, VerdictSource.Llm, result)
            // A Worker that only sends scores: an image over the threshold is covered and
            // reported, as before; only the LLM's own decision blocks a whole page for an image.
            .let {
                if (context == ImageContext.Page && result.action == null && it.blocked) {
                    it.copy(blocked = false, censor = true, notifyParent = true)
                } else {
                    it
                }
            }
            .also { cache.put(key, it, nowMillis()) }
    }

    override suspend fun classifyDomain(domain: String): Verdict? {
        if (domain.isEmpty()) return null
        DomainKeywords.match(domain)?.let { category ->
            return Verdict(category, 1f, certain(category), blocked = true, source = VerdictSource.Keyword)
        }
        // Demo mode has no LLM: a name without keywords says nothing more.
        val client = remote ?: return safe()

        val key = VerdictCache.domainKey(domain)
        cache.get(key, nowMillis())?.let { return it.copy(source = VerdictSource.Cache) }
        val result = callRemote { client.classifyDomain(domain) } ?: return null
        return verdictFrom(result.probabilities, VerdictSource.Llm, result).also { cache.put(key, it, nowMillis()) }
    }

    /**
     * Turns an answer into a verdict.
     *
     * - An LLM answer with a decision ([RemoteResult.action]) is followed as it is: no threshold.
     *   Aman is never hidden or reported, whatever the action says.
     * - Otherwise (keywords, or a Worker that only sends scores) the threshold applies: blocked
     *   when the most likely negative category has probability ≥ [threshold]; that category is
     *   then reported even if Aman scored higher (only possible with a threshold below 0.5).
     *   Otherwise the most likely category is reported.
     */
    private fun verdictFrom(
        probabilities: Map<ContentCategory, Float>,
        source: VerdictSource,
        remoteResult: RemoteResult? = null,
    ): Verdict {
        val complete = ContentCategory.entries.associateWith { probabilities[it] ?: 0f }
        val action = remoteResult?.action
        if (remoteResult != null && action != null) {
            val negative = remoteResult.category.isNegative
            val blocked = negative && action == RemoteAction.Block
            val censor = negative && action == RemoteAction.Censor
            return Verdict(
                remoteResult.category, remoteResult.confidence, complete, blocked, source,
                censor = censor,
                notifyParent = (blocked || censor) && remoteResult.notifyParent == true,
            )
        }
        val topNegative = complete.filterKeys { it.isNegative }.maxBy { it.value }
        val blocked = topNegative.value >= threshold
        val category = if (blocked) topNegative.key else complete.maxBy { it.value }.key
        val confidence = remoteResult?.takeIf { it.category == category }?.confidence
            ?: complete.getValue(category)
        return Verdict(category, confidence, complete, blocked, source)
    }

    /** Calls the LLM with a timeout; null on timeout or any error (the caller falls back). */
    private suspend fun <T> callRemote(timeoutMillis: Long = REMOTE_TIMEOUT_MILLIS, block: suspend () -> T): T? = try {
        val started = nowMillis()
        withTimeoutOrNull(timeoutMillis) { block() }
            .also { if (it == null) onRemoteFailure("no answer within ${nowMillis() - started} ms") }
    } catch (e: CancellationException) {
        // Rethrow if we were cancelled; a cancelled Firebase task just counts as a failure.
        currentCoroutineContext().ensureActive()
        onRemoteFailure("cancelled: ${e.message?.take(160)}")
        null
    } catch (e: Exception) {
        onRemoteFailure("${e::class.simpleName}: ${e.message?.take(160)}${e.cause?.let { " (cause ${it::class.simpleName}: ${it.message?.take(120)})" }.orEmpty()}")
        null
    }

    private fun hasMeaningfulLength(text: String): Boolean {
        var count = 0
        for (c in text) {
            if (c.isLetterOrDigit() && ++count >= MIN_TEXT_CHARS) return true
        }
        return false
    }

    private fun safe() = Verdict(
        ContentCategory.Aman, 1f, certain(ContentCategory.Aman), blocked = false, source = VerdictSource.Keyword,
    )

    private fun unavailable() = safe().copy(source = VerdictSource.Unavailable)

    private fun certain(category: ContentCategory): Map<ContentCategory, Float> =
        ContentCategory.entries.associateWith { if (it == category) 1f else 0f }

    companion object {
        /** Text with fewer letters/digits than this is Aman without asking the LLM. */
        const val MIN_TEXT_CHARS = 40

        /** Text is cut to this many characters before classifying (the callable's own limit). */
        const val MAX_TEXT_CHARS = 12_000

        const val REMOTE_TIMEOUT_MILLIS = 8_000L

        /**
         * Images get longer: on a slow uplink (a few hundred kbit/s) the upload alone takes
         * seconds, before the Worker's own 7 s LLM budget starts. Images are covered or blurred
         * while they wait, so waiting longer only delays showing a safe one.
         */
        const val IMAGE_REMOTE_TIMEOUT_MILLIS = 15_000L
    }
}
