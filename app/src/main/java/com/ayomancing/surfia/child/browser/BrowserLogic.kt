package com.ayomancing.surfia.child.browser

import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URLEncoder
import java.time.Duration
import java.time.Instant

/*
 * Pure browser logic (no Android classes), unit-tested in app/src/test/.../child/browser.
 */

/** Google search with SafeSearch locked on. [toBrowserUrl] appends the URL-encoded query. */
internal const val SEARCH_URL_PREFIX = "https://www.google.com/search?q="
internal const val SAFE_SEARCH_PARAM = "safe=active"

/**
 * Images (natural size) whose short side is at least [MIN_CHECKED_IMAGE_SIDE] and long side at
 * least [MIN_CHECKED_IMAGE_LONG_SIDE] are sent to the classifier; smaller ones (icons, logos,
 * avatars) are shown once the page is safe. Search thumbnails are 100–190 px and video
 * thumbnails as small as 135×76, so a 200 px rule let Google's thumbnails through unchecked.
 */
internal const val MIN_CHECKED_IMAGE_SIDE = 64
internal const val MIN_CHECKED_IMAGE_LONG_SIDE = 100

/**
 * Safety ceiling on images classified per page (endless pages); images past it stay hidden.
 * The real pace is set by the page script, which reports a large image only when it comes near
 * the screen, and by BrowserViewModel's per-minute budget.
 */
internal const val MAX_IMAGE_CHECKS_PER_PAGE = 200

/** Key for remembering an image source: long `data:` URIs are shortened to a fingerprint. */
internal fun imageKey(src: String): String =
    if (src.length <= 2048) src else "${src.length}:${src.hashCode()}:${src.takeLast(64)}"

/** The same URL is not classified or logged again within this window. */
internal val RECLASSIFY_WINDOW: Duration = Duration.ofSeconds(60)

private val HostLike = Regex("""^[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}(:\d{1,5})?([/?#].*)?$""", RegexOption.IGNORE_CASE)
private val Ipv4Like = Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d{1,5})?([/?#].*)?$""")
private val LocalhostLike = Regex("""^localhost(:\d{1,5})?([/?#].*)?$""")
private val GoogleDomain = Regex("""^google(\.[a-z]{2,3}){1,2}$""")

/**
 * Turns what the child typed into the URL to load: an http(s) URL as is, something that looks
 * like a host ("kompas.com/berita") with https:// in front, anything else as a SafeSearch Google
 * search. Other schemes (javascript:, file:, intent:, …) are searched for, never loaded.
 * Returns null for blank input.
 */
internal fun toBrowserUrl(input: String): String? {
    val text = input.trim()
    if (text.isEmpty()) return null
    return addressBarUrl(text) ?: searchUrl(text)
}

/**
 * The URL an address bar's text stands for: an http(s) URL as is, something that looks like a
 * host ("kompas.com/berita", as browsers show it without the scheme) with https:// in front.
 * Null for anything else (search words, other schemes, blank text).
 */
internal fun addressBarUrl(input: String): String? {
    val text = input.trim()
    if (text.isEmpty() || text.any { it.isWhitespace() }) return null
    val lower = text.lowercase()
    return when {
        lower.startsWith("http://") || lower.startsWith("https://") ->
            text.takeIf { !runCatching { URI(text).host }.getOrNull().isNullOrBlank() }
        !lower.contains("://") && (HostLike.matches(text) || Ipv4Like.matches(text) || LocalhostLike.matches(lower)) ->
            "https://$text"
        else -> null
    }
}

internal fun searchUrl(query: String): String =
    SEARCH_URL_PREFIX + URLEncoder.encode(query, "UTF-8") + "&" + SAFE_SEARCH_PARAM

/**
 * For a Google search URL without SafeSearch, the same URL with `safe=active` (replacing any
 * other `safe=` value). Null when [url] is not a Google search or already has it.
 */
internal fun enforceSafeSearch(url: String): String? {
    val uri = runCatching { URI(url) }.getOrNull() ?: return null
    if (!GoogleDomain.matches(normalizeDomain(url))) return null
    if (uri.rawPath != "/search") return null
    val params = uri.rawQuery?.split('&')?.filter { it.isNotEmpty() }.orEmpty()
    if (SAFE_SEARCH_PARAM in params) return null
    val query = (params.filterNot { it.startsWith("safe=") } + SAFE_SEARCH_PARAM).joinToString("&")
    val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
    return url.substringBefore('#').substringBefore('?') + "?" + query + fragment
}

/** The address bar text while it isn't being edited: the URL without "https://" / "http://". */
internal fun displayUrl(url: String): String = url.removePrefix("https://").removePrefix("http://")

/** Key for throttling: the URL without its #fragment, so in-page anchors don't count as new pages. */
internal fun throttleKey(url: String): String = url.substringBefore('#')

/** True for URLs the browser classifies and logs (http and https pages). */
internal fun isWebUrl(url: String?): Boolean {
    val lower = url?.lowercase() ?: return false
    return lower.startsWith("http://") || lower.startsWith("https://")
}

/**
 * A small time-limited map: [get] returns a value only while it is younger than [ttl].
 * Used to avoid classifying or logging the same URL twice within a minute. Not thread-safe;
 * the ViewModel uses it from the main thread only.
 */
internal class RecentCache<V : Any>(
    private val ttl: Duration,
    private val maxSize: Int = 200,
) {
    private val entries = LinkedHashMap<String, Pair<V, Instant>>(16, 0.75f, true)

    fun get(key: String, now: Instant): V? {
        val (value, at) = entries[key] ?: return null
        if (Duration.between(at, now) >= ttl) {
            entries.remove(key)
            return null
        }
        return value
    }

    fun put(key: String, value: V, now: Instant) {
        entries[key] = value to now
        if (entries.size > maxSize) entries.remove(entries.keys.first())
    }

    /** Stores [key] and returns true when it wasn't seen within [ttl]; false (and no change) otherwise. */
    fun tryAcquire(key: String, now: Instant, value: V): Boolean {
        if (get(key, now) != null) return false
        put(key, value, now)
        return true
    }
}

/** One image the page script reported: its `data-surfia-id`, source URL and natural size in pixels. */
@Serializable
data class PageImage(
    val id: String,
    val src: String,
    @SerialName("w") val width: Int,
    @SerialName("h") val height: Int,
)

/** What is already known about an image source on this page. */
internal enum class ImageCheck { Checking, Safe, Blocked }

/**
 * What to do with a batch of reported images (all lists are element ids, except [check] and
 * [waiting], which group ids by image source).
 */
internal data class ImagePlan(
    /** Already judged safe: show now. */
    val reveal: List<String> = emptyList(),
    /** Already judged harmful: cover now. */
    val cover: List<String> = emptyList(),
    /** Too small (or vector) to check: show once the page text is judged safe. */
    val revealWhenPageSafe: List<String> = emptyList(),
    /** New sources to download and classify. */
    val check: Map<String, List<String>> = emptyMap(),
    /** Sources already being classified; these ids get the same result. */
    val waiting: Map<String, List<String>> = emptyMap(),
    /** Large images past the per-page cap: they stay blurred. */
    val keepHidden: List<String> = emptyList(),
)

internal fun isSmallImage(image: PageImage, minSide: Int = MIN_CHECKED_IMAGE_SIDE): Boolean =
    minOf(image.width, image.height) < minSide || maxOf(image.width, image.height) < MIN_CHECKED_IMAGE_LONG_SIDE

/** SVGs are drawings (logos, icons) and can't be decoded for the classifier, so they're treated like small images. */
internal fun isVectorImage(src: String): Boolean {
    val lower = src.lowercase()
    return lower.startsWith("data:image/svg") || lower.substringBefore('?').substringBefore('#').endsWith(".svg")
}

/** Sources the classifier can't get bytes for (blob:, about:, …); they stay hidden. */
internal fun isFetchable(src: String): Boolean {
    val lower = src.lowercase()
    return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("data:image/")
}

/**
 * The image selection rule: a source judged harmful before is covered whatever its size (also
 * when it failed to load because Surfia refused it: the page script reports it with size 0);
 * small images ([isSmallImage]) and SVGs are shown once the page is safe; larger
 * ones are classified, at most [maxChecks] new sources per page ([checksUsed] already spent);
 * known sources reuse their earlier result.
 */
internal fun planImages(
    images: List<PageImage>,
    statusOf: (src: String) -> ImageCheck?,
    checksUsed: Int,
    maxChecks: Int = MAX_IMAGE_CHECKS_PER_PAGE,
    minSide: Int = MIN_CHECKED_IMAGE_SIDE,
): ImagePlan {
    val reveal = mutableListOf<String>()
    val cover = mutableListOf<String>()
    val whenSafe = mutableListOf<String>()
    val check = LinkedHashMap<String, MutableList<String>>()
    val waiting = LinkedHashMap<String, MutableList<String>>()
    val hidden = mutableListOf<String>()
    var used = checksUsed
    for (image in images) {
        val src = image.src
        val status = statusOf(src)
        when {
            status == ImageCheck.Blocked -> cover += image.id
            isVectorImage(src) || isSmallImage(image, minSide) -> whenSafe += image.id
            else -> when (status) {
                ImageCheck.Safe -> reveal += image.id
                ImageCheck.Blocked -> cover += image.id
                ImageCheck.Checking -> waiting.getOrPut(src) { mutableListOf() } += image.id
                null -> when {
                    src in check -> check.getValue(src) += image.id
                    isFetchable(src) && used < maxChecks -> {
                        check[src] = mutableListOf(image.id)
                        used++
                    }
                    else -> hidden += image.id
                }
            }
        }
    }
    return ImagePlan(reveal, cover, whenSafe, check, waiting, hidden)
}
