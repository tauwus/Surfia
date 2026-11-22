package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory

/** What the remote classifier (Jev, via the Surfia Worker) answered for one piece of content. */
data class RemoteResult(
    val category: ContentCategory,
    val confidence: Float,
    /** One entry per [ContentCategory]; values are 0..1. */
    val probabilities: Map<ContentCategory, Float>,
)

/** The network half of Fungsi 1. Implementations throw on any failure; the caller falls back to keywords. */
interface RemoteClassifier {
    /** [text] is already trimmed to at most 12,000 characters. */
    suspend fun classifyText(text: String, url: String?): RemoteResult

    /** [base64] is an image already resized so each side is 280..1568 px. */
    suspend fun classifyImage(base64: String, format: ImageFormat, url: String?): RemoteResult

    /** Judges a website by its name alone ([domain] is normalized, e.g. "contoh.com"). */
    suspend fun classifyDomain(domain: String): RemoteResult
}

/**
 * Parses a `classifyText` / `classifyImage` callable result
 * (`{ category, confidence, probabilities: { aman, pornografi, judi, kekerasan } }`).
 *
 * Defensive: unknown or missing probabilities become 0, values are clamped to 0..1, a missing
 * category is taken from the highest probability, and missing probabilities are rebuilt from
 * category + confidence. Throws [IllegalArgumentException] when nothing usable is present, so the
 * caller can fall back.
 */
fun parseRemoteResult(data: Any?): RemoteResult {
    val map = data as? Map<*, *> ?: throw IllegalArgumentException("Result is not an object: $data")
    val categoryId = map["category"] as? String
    val confidence = (map["confidence"] as? Number)?.toFloat()?.takeIf { !it.isNaN() }?.coerceIn(0f, 1f)
    val rawProbabilities = map["probabilities"] as? Map<*, *>

    val parsed: Map<ContentCategory, Float>? = rawProbabilities?.let { raw ->
        ContentCategory.entries.associateWith { category ->
            ((raw[category.id] as? Number)?.toFloat()?.takeIf { !it.isNaN() } ?: 0f).coerceIn(0f, 1f)
        }
    }?.takeIf { probabilities -> probabilities.values.any { it > 0f } }

    val knownCategory = ContentCategory.entries.firstOrNull { it.id == categoryId }
    return when {
        parsed != null -> {
            val category = knownCategory ?: parsed.maxBy { it.value }.key
            RemoteResult(category, confidence ?: parsed.getValue(category), parsed)
        }
        knownCategory != null && confidence != null -> {
            // No probabilities: give the answered category its confidence and spread the rest.
            val rest = (1f - confidence) / (ContentCategory.entries.size - 1)
            val probabilities = ContentCategory.entries.associateWith { if (it == knownCategory) confidence else rest }
            RemoteResult(knownCategory, confidence, probabilities)
        }
        else -> throw IllegalArgumentException("Result has no usable category or probabilities: $data")
    }
}
