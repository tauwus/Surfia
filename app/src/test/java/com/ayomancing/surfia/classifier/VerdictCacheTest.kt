package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class VerdictCacheTest {

    private val verdict = Verdict(
        ContentCategory.Judi, 0.9f, mapOf(ContentCategory.Judi to 0.9f), blocked = true, source = VerdictSource.Llm,
    )

    @Test
    fun leastRecentlyUsedEntryIsEvicted() {
        val cache = VerdictCache(maxEntries = 2)
        cache.put("a", verdict, 0)
        cache.put("b", verdict, 0)
        cache.get("a", 0) // a is now the most recently used
        cache.put("c", verdict, 0)

        assertNotNull(cache.get("a", 0))
        assertNull(cache.get("b", 0))
        assertNotNull(cache.get("c", 0))
        assertEquals(2, cache.size)
    }

    @Test
    fun entriesExpireAfterTtl() {
        val cache = VerdictCache(ttlMillis = 1_000)
        cache.put("a", verdict, 10_000)

        assertNotNull(cache.get("a", 10_999))
        assertNull(cache.get("a", 11_000))
        assertEquals(0, cache.size)
    }

    @Test
    fun textKeyIgnoresCaseWhitespaceAndWww() {
        val key = VerdictCache.textKey("https://www.Example.com/a", "Halo   Dunia\n")

        assertEquals(key, VerdictCache.textKey("http://example.com/b", "halo dunia"))
        assertNotEquals(key, VerdictCache.textKey("https://other.com", "halo dunia"))
        assertNotEquals(key, VerdictCache.textKey("https://example.com", "halo dunia!"))
        assertNotEquals(key, VerdictCache.textKey(null, "halo dunia"))
    }

    @Test
    fun imageKeyDependsOnBytes() {
        assertEquals(
            VerdictCache.imageKey("a.com", byteArrayOf(1, 2)),
            VerdictCache.imageKey("https://a.com/x", byteArrayOf(1, 2)),
        )
        assertNotEquals(
            VerdictCache.imageKey("a.com", byteArrayOf(1, 2)),
            VerdictCache.imageKey("a.com", byteArrayOf(1, 3)),
        )
    }
}
