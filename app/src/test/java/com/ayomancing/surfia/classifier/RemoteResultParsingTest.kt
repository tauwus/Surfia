package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteResultParsingTest {

    @Test
    fun parsesFullResultWithMixedNumberTypes() {
        val result = parseRemoteResult(
            mapOf(
                "category" to "judi",
                "confidence" to 0.82,
                "probabilities" to mapOf("aman" to 0.1, "pornografi" to 0, "judi" to 0.82, "kekerasan" to 0.08f),
            ),
        )

        assertEquals(ContentCategory.Judi, result.category)
        assertEquals(0.82f, result.confidence, 0.0001f)
        assertEquals(0.82f, result.probabilities.getValue(ContentCategory.Judi), 0.0001f)
        assertEquals(0f, result.probabilities.getValue(ContentCategory.Pornografi), 0.0001f)
        assertEquals(ContentCategory.entries.toSet(), result.probabilities.keys)
    }

    @Test
    fun missingCategoryAndConfidenceComeFromProbabilities() {
        val result = parseRemoteResult(
            mapOf("probabilities" to mapOf("aman" to 0.2, "kekerasan" to 1.7, "unknown" to 0.5)),
        )

        assertEquals(ContentCategory.Kekerasan, result.category)
        assertEquals(1f, result.confidence, 0.0001f) // clamped
        assertEquals(0f, result.probabilities.getValue(ContentCategory.Judi), 0.0001f)
    }

    @Test
    fun missingProbabilitiesAreRebuilt() {
        val result = parseRemoteResult(mapOf("category" to "pornografi", "confidence" to 0.7))

        assertEquals(ContentCategory.Pornografi, result.category)
        assertEquals(0.7f, result.probabilities.getValue(ContentCategory.Pornografi), 0.0001f)
        assertEquals(1f, result.probabilities.values.sum(), 0.001f)
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonMapIsRejected() {
        parseRemoteResult("oops")
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyMapIsRejected() {
        parseRemoteResult(mapOf("category" to "aman"))
    }
}
