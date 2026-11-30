package com.ayomancing.surfia.child.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class BrowserLogicTest {

    // --- URL or search -------------------------------------------------------------------

    @Test
    fun `http and https URLs load as typed`() {
        assertEquals("https://example.com/a?b=1", toBrowserUrl("https://example.com/a?b=1"))
        assertEquals("http://example.com", toBrowserUrl("  http://example.com  "))
        assertEquals("HTTPS://Example.com/", toBrowserUrl("HTTPS://Example.com/"))
    }

    @Test
    fun `host-like input gets https`() {
        assertEquals("https://kompas.com", toBrowserUrl("kompas.com"))
        assertEquals("https://id.wikipedia.org/wiki/Indonesia", toBrowserUrl("id.wikipedia.org/wiki/Indonesia"))
        assertEquals("https://www.google.co.id/?hl=id", toBrowserUrl("www.google.co.id/?hl=id"))
        assertEquals("https://192.168.1.1:8080/", toBrowserUrl("192.168.1.1:8080/"))
        assertEquals("https://localhost:3000", toBrowserUrl("localhost:3000"))
    }

    @Test
    fun `everything else is a SafeSearch Google search`() {
        assertEquals(
            "https://www.google.com/search?q=cara+membuat+kue&safe=active",
            toBrowserUrl("cara membuat kue"),
        )
        assertEquals("https://www.google.com/search?q=dinosaurus&safe=active", toBrowserUrl("dinosaurus"))
        assertEquals("https://www.google.com/search?q=1%2B1%3D%3F&safe=active", toBrowserUrl("1+1=?"))
        // A URL with spaces is a search, not a page.
        assertTrue(toBrowserUrl("kompas.com berita hari ini")!!.startsWith(SEARCH_URL_PREFIX))
    }

    @Test
    fun `other schemes are searched for, never loaded`() {
        listOf("javascript:alert(1)", "file:///sdcard/a.html", "intent://scan#Intent;end", "about:blank").forEach {
            assertTrue(it, toBrowserUrl(it)!!.startsWith(SEARCH_URL_PREFIX))
        }
    }

    @Test
    fun `another browser's address bar text becomes its URL`() {
        assertEquals("https://id.wikipedia.org/wiki/Indonesia", addressBarUrl("id.wikipedia.org/wiki/Indonesia"))
        assertEquals("http://example.com/a", addressBarUrl(" http://example.com/a "))
        // Not a page address: search words, an empty bar, other schemes.
        assertNull(addressBarUrl("cara membuat kue"))
        assertNull(addressBarUrl(""))
        assertNull(addressBarUrl("chrome://newtab"))
        assertNull(addressBarUrl("javascript:alert(1)"))
    }

    @Test
    fun `blank input is ignored`() {
        assertNull(toBrowserUrl(""))
        assertNull(toBrowserUrl("   "))
    }

    @Test
    fun `google searches get SafeSearch`() {
        assertEquals(
            "https://www.google.com/search?q=kucing&safe=active",
            enforceSafeSearch("https://www.google.com/search?q=kucing"),
        )
        assertEquals(
            "https://www.google.co.id/search?q=kucing&hl=id&safe=active#top",
            enforceSafeSearch("https://www.google.co.id/search?q=kucing&safe=off&hl=id#top"),
        )
        assertNull(enforceSafeSearch("https://www.google.com/search?q=kucing&safe=active"))
        assertNull(enforceSafeSearch("https://www.google.com/maps?q=kucing"))
        assertNull(enforceSafeSearch("https://www.bing.com/search?q=kucing"))
        assertNull(enforceSafeSearch("https://notgoogle.com/search?q=kucing"))
    }

    @Test
    fun `address bar hides the scheme`() {
        assertEquals("kompas.com/berita", displayUrl("https://kompas.com/berita"))
        assertEquals("contoh.net/", displayUrl("http://contoh.net/"))
        assertEquals("", displayUrl(""))
    }

    @Test
    fun `throttle key ignores the fragment`() {
        assertEquals("https://a.com/p?x=1", throttleKey("https://a.com/p?x=1#bagian-2"))
    }

    // --- Throttling ------------------------------------------------------------------------

    @Test
    fun `recent cache keeps values for the window only`() {
        val cache = RecentCache<String>(Duration.ofSeconds(60))
        val t0 = Instant.parse("2026-11-08T10:00:00Z")
        cache.put("https://a.com", "aman", t0)
        assertEquals("aman", cache.get("https://a.com", t0.plusSeconds(59)))
        assertNull(cache.get("https://a.com", t0.plusSeconds(60)))
        assertNull(cache.get("https://b.com", t0))
    }

    @Test
    fun `tryAcquire allows one log per URL per window`() {
        val cache = RecentCache<Unit>(RECLASSIFY_WINDOW)
        val t0 = Instant.parse("2026-11-08T10:00:00Z")
        assertTrue(cache.tryAcquire("u", t0, Unit))
        assertFalse(cache.tryAcquire("u", t0.plusSeconds(30), Unit))
        assertTrue(cache.tryAcquire("u", t0.plusSeconds(61), Unit))
    }

    @Test
    fun `recent cache drops the oldest entry past its size`() {
        val cache = RecentCache<Int>(Duration.ofMinutes(5), maxSize = 2)
        val t0 = Instant.parse("2026-11-08T10:00:00Z")
        cache.put("a", 1, t0)
        cache.put("b", 2, t0)
        cache.put("c", 3, t0)
        assertNull(cache.get("a", t0))
        assertEquals(3, cache.get("c", t0))
    }

    // --- Image selection -------------------------------------------------------------------

    private fun img(id: String, w: Int = 400, h: Int = 300, src: String = "https://cdn.test/$id.jpg") =
        PageImage(id, src, w, h)

    @Test
    fun `small and vector images wait for the page verdict`() {
        val plan = planImages(
            listOf(
                img("icon", 32, 32),
                img("wide", 600, 63),
                img("avatar", 96, 96),
                img("logo", 800, 400, src = "https://a.test/logo.svg?v=2"),
                img("inline", 400, 400, src = "data:image/svg+xml;utf8,<svg/>"),
            ),
            statusOf = { null },
            checksUsed = 0,
        )
        assertEquals(listOf("icon", "wide", "avatar", "logo", "inline"), plan.revealWhenPageSafe)
        assertTrue(plan.check.isEmpty())
    }

    @Test
    fun `past the per-page ceiling, large images stay hidden`() {
        val max = MAX_IMAGE_CHECKS_PER_PAGE
        val images = (1..max + 2).map { img("i$it") }
        val plan = planImages(images, statusOf = { null }, checksUsed = 0)
        assertEquals((1..max).map { "i$it" }, plan.check.values.flatten())
        assertEquals(listOf("i${max + 1}", "i${max + 2}"), plan.keepHidden)

        val later = planImages(listOf(img("a"), img("b")), statusOf = { null }, checksUsed = max - 1)
        assertEquals(listOf("a"), later.check.values.flatten())
        assertEquals(listOf("b"), later.keepHidden)
    }

    @Test
    fun `a source judged harmful before is covered whatever its size, also when it failed to load`() {
        val bad = "https://cdn.test/bad.jpg"
        val plan = planImages(
            listOf(img("failed", 0, 0, src = bad), img("small", 50, 50, src = bad), img("other", 0, 0)),
            statusOf = { if (it == bad) ImageCheck.Blocked else null },
            checksUsed = 0,
        )
        assertEquals(listOf("failed", "small"), plan.cover)
        assertEquals(listOf("other"), plan.revealWhenPageSafe)
    }

    @Test
    fun `long data sources are remembered by a short fingerprint`() {
        val data = "data:image/jpeg;base64," + "A".repeat(5000)
        assertTrue(imageKey(data).length < 200)
        assertFalse(imageKey(data) == imageKey(data + "B"))
        assertEquals("https://cdn.test/a.jpg", imageKey("https://cdn.test/a.jpg"))
    }

    @Test
    fun `search and video thumbnails are checked`() {
        val plan = planImages(
            listOf(img("edge", 100, 64), img("thumb", 180, 120), img("video", 135, 76)),
            statusOf = { null },
            checksUsed = 0,
        )
        assertEquals(listOf("edge", "thumb", "video"), plan.check.values.flatten())
    }

    @Test
    fun `the same source is checked once for all its elements`() {
        val src = "https://cdn.test/same.jpg"
        val plan = planImages(listOf(img("a", src = src), img("b", src = src)), statusOf = { null }, checksUsed = 3)
        assertEquals(mapOf(src to listOf("a", "b")), plan.check)
        assertTrue(plan.keepHidden.isEmpty())
    }

    @Test
    fun `known sources reuse their result`() {
        val status = mapOf(
            "https://cdn.test/ok.jpg" to ImageCheck.Safe,
            "https://cdn.test/bad.jpg" to ImageCheck.Blocked,
            "https://cdn.test/busy.jpg" to ImageCheck.Checking,
        )
        val plan = planImages(
            listOf(img("ok"), img("bad"), img("busy")),
            statusOf = { status[it] },
            checksUsed = MAX_IMAGE_CHECKS_PER_PAGE,
        )
        assertEquals(listOf("ok"), plan.reveal)
        assertEquals(listOf("bad"), plan.cover)
        assertEquals(mapOf("https://cdn.test/busy.jpg" to listOf("busy")), plan.waiting)
        assertTrue(plan.keepHidden.isEmpty())
    }

    @Test
    fun `sources that can't be fetched stay hidden`() {
        val plan = planImages(listOf(img("blob", src = "blob:https://a.test/123")), statusOf = { null }, checksUsed = 0)
        assertEquals(listOf("blob"), plan.keepHidden)
        assertTrue(plan.check.isEmpty())
    }
}
