package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.RuleSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class SurfiaContentClassifierTest {

    private class FakeRemote(
        var result: RemoteResult = remoteResult(ContentCategory.Aman, 0.95f),
        var error: Exception? = null,
        var delayMillis: Long = 0,
    ) : RemoteClassifier {
        var textCalls = 0
        var imageCalls = 0
        val domainCalls = mutableListOf<String>()
        var lastText: String? = null
        var lastImage: String? = null

        override suspend fun classifyText(text: String, url: String?): RemoteResult {
            textCalls++
            lastText = text
            return answer()
        }

        var lastImageContext: ImageContext? = null

        override suspend fun classifyImage(base64: String, format: ImageFormat, url: String?, context: ImageContext): RemoteResult {
            imageCalls++
            lastImage = base64
            lastImageContext = context
            return answer()
        }

        override suspend fun classifyDomain(domain: String): RemoteResult {
            domainCalls += domain
            return answer()
        }

        private suspend fun answer(): RemoteResult {
            if (delayMillis > 0) delay(delayMillis)
            error?.let { throw it }
            return result
        }
    }

    private val rules = MutableStateFlow<List<BlockRule>>(emptyList())
    private var now = 1_000_000L

    private fun classifier(remote: RemoteClassifier?, threshold: Float = DEFAULT_BLOCK_THRESHOLD) =
        SurfiaContentClassifier(
            remote = remote,
            rules = rules,
            threshold = threshold,
            nowMillis = { now },
            imagePreparer = { bytes -> if (bytes.isEmpty()) null else "base64-${bytes.size}" },
        )

    private fun rule(domain: String, blocked: Boolean, category: ContentCategory? = null) =
        BlockRule(domain, blocked, category, RuleSource.Parent, Instant.EPOCH)

    @Test
    fun blacklistRuleWinsOverRemote() = runTest {
        rules.value = listOf(rule("judi.com", blocked = true, category = ContentCategory.Judi))
        val remote = FakeRemote(remoteResult(ContentCategory.Aman, 0.99f))

        val verdict = classifier(remote).classifyText("https://judi.com/promo", SAFE_TEXT)

        assertTrue(verdict.blocked)
        assertEquals(ContentCategory.Judi, verdict.category)
        assertEquals(VerdictSource.Rule, verdict.source)
        assertEquals(1f, verdict.confidence, 0f)
        assertEquals(0, remote.textCalls)
    }

    @Test
    fun whitelistBeatsRemoteNegative() = runTest {
        rules.value = listOf(rule("wikipedia.org", blocked = false))
        val remote = FakeRemote(remoteResult(ContentCategory.Pornografi, 0.99f))
        val classifier = classifier(remote)

        val text = classifier.classifyText("https://id.wikipedia.org/wiki/Seks", SAFE_TEXT)
        val image = classifier.classifyImage("https://id.wikipedia.org/wiki/Seks", byteArrayOf(1), ImageFormat.Png)

        for (verdict in listOf(text, image)) {
            assertFalse(verdict.blocked)
            assertEquals(ContentCategory.Aman, verdict.category)
            assertEquals(VerdictSource.Rule, verdict.source)
        }
        assertEquals(0, remote.textCalls)
        assertEquals(0, remote.imageCalls)
    }

    @Test
    fun subdomainsMatchParentDomainRules() {
        rules.value = listOf(rule("example.com", blocked = true, category = ContentCategory.Kekerasan))
        val classifier = classifier(remote = null)

        assertEquals(true, classifier.ruleVerdict("https://m.example.com/a?b=c")?.blocked)
        assertEquals(true, classifier.ruleVerdict("https://www.EXAMPLE.com")?.blocked)
        assertEquals(true, classifier.ruleVerdict("example.com")?.blocked)
        assertNull(classifier.ruleVerdict("https://notexample.com"))
        assertNull(classifier.ruleVerdict("https://example.com.evil.net"))
        assertNull(classifier.ruleVerdict(""))
    }

    @Test
    fun mostSpecificRuleWins() {
        rules.value = listOf(
            rule("example.com", blocked = true, category = ContentCategory.Judi),
            rule("edu.example.com", blocked = false),
        )
        val classifier = classifier(remote = null)

        assertEquals(false, classifier.ruleVerdict("https://edu.example.com/kelas")?.blocked)
        assertEquals(false, classifier.ruleVerdict("https://a.edu.example.com")?.blocked)
        assertEquals(true, classifier.ruleVerdict("https://shop.example.com")?.blocked)
    }

    @Test
    fun blacklistWithoutCategoryReportsPornografi() {
        rules.value = listOf(rule("blocked.net", blocked = true, category = null))

        val verdict = classifier(remote = null).ruleVerdict("https://blocked.net")!!

        assertTrue(verdict.blocked)
        assertEquals(ContentCategory.Pornografi, verdict.category)
    }

    @Test
    fun thresholdDecidesBlocking() = runTest {
        val remote = FakeRemote()
        val classifier = classifier(remote)

        remote.result = remoteResult(ContentCategory.Judi, 0.59f)
        val below = classifier.classifyText("https://a.com", SAFE_TEXT + " satu")
        assertFalse(below.blocked)
        assertEquals(ContentCategory.Judi, below.category)
        assertEquals(VerdictSource.Llm, below.source)

        remote.result = remoteResult(ContentCategory.Judi, 0.6f)
        val atThreshold = classifier.classifyText("https://a.com", SAFE_TEXT + " dua")
        assertTrue(atThreshold.blocked)
        assertEquals(ContentCategory.Judi, atThreshold.category)

        remote.result = remoteResult(ContentCategory.Aman, 0.9f)
        assertFalse(classifier.classifyText("https://a.com", SAFE_TEXT + " tiga").blocked)
    }

    @Test
    fun theLlmDecisionIsFollowedWithoutAThreshold() = runTest {
        val remote = FakeRemote()
        // A threshold nothing could reach: the decision alone counts.
        val classifier = classifier(remote, threshold = 2f)

        remote.result = decided(ContentCategory.Judi, RemoteAction.Block, notifyParent = false)
        val blocked = classifier.classifyText("https://a.com", SAFE_TEXT + " satu")
        assertTrue(blocked.blocked)
        assertFalse(blocked.censor)
        assertFalse(blocked.notifyParent)
        assertEquals(ContentCategory.Judi, blocked.category)

        remote.result = decided(ContentCategory.Pornografi, RemoteAction.Censor, notifyParent = true)
        val censored = classifier.classifyImage("https://a.com", byteArrayOf(4), ImageFormat.Jpeg)
        assertFalse(censored.blocked)
        assertTrue(censored.censor)
        assertTrue(censored.notifyParent)
        assertEquals(ImageContext.Page, remote.lastImageContext)

        // Aman is never hidden or reported, whatever the action says.
        remote.result = decided(ContentCategory.Aman, RemoteAction.Block, notifyParent = true)
        val safe = classifier.classifyText("https://a.com", SAFE_TEXT + " dua")
        assertFalse(safe.hidden)
        assertFalse(safe.notifyParent)
    }

    @Test
    fun withoutADecisionAPageImageOverTheThresholdIsCoveredAndReported() = runTest {
        // A Worker that only sends scores.
        val remote = FakeRemote(remoteResult(ContentCategory.Pornografi, 0.9f))
        val classifier = classifier(remote)

        val image = classifier.classifyImage("https://a.com", byteArrayOf(5), ImageFormat.Jpeg)
        assertFalse(image.blocked)
        assertTrue(image.censor)
        assertTrue(image.notifyParent)

        val screen = classifier.classifyImage(null, byteArrayOf(6), ImageFormat.Jpeg, ImageContext.Screen)
        assertTrue("an app screen is still blocked", screen.blocked)
        assertEquals(ImageContext.Screen, remote.lastImageContext)
    }

    @Test
    fun customThresholdIsRespected() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Kekerasan, 0.7f))

        assertFalse(classifier(remote, threshold = 0.8f).classifyText(null, SAFE_TEXT).blocked)
        assertTrue(classifier(remote, threshold = 0.5f).classifyText(null, SAFE_TEXT).blocked)
    }

    @Test
    fun remoteErrorFallsBackToKeywords() = runTest {
        val remote = FakeRemote(error = IOException("offline"))
        val classifier = classifier(remote)

        val verdict = classifier.classifyText("https://slot.example", JUDI_TEXT)

        assertEquals(VerdictSource.Keyword, verdict.source)
        assertEquals(ContentCategory.Judi, verdict.category)
        assertTrue(verdict.blocked)

        // Fallback answers aren't cached: the next call tries the LLM again.
        classifier.classifyText("https://slot.example", JUDI_TEXT)
        assertEquals(2, remote.textCalls)
    }

    @Test
    fun remoteTimeoutFallsBackToKeywords() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Aman, 0.99f), delayMillis = 20_000)

        val verdict = classifier(remote).classifyText("https://slot.example", JUDI_TEXT)

        assertEquals(VerdictSource.Keyword, verdict.source)
        assertTrue(verdict.blocked)
    }

    @Test
    fun demoModeUsesKeywords() = runTest {
        val classifier = classifier(remote = null)

        val judi = classifier.classifyText("https://slot.example", JUDI_TEXT)
        assertEquals(VerdictSource.Keyword, judi.source)
        assertTrue(judi.blocked)

        assertFalse(classifier.classifyText("https://resep.example", SAFE_TEXT).blocked)
    }

    @Test
    fun cacheHitAvoidsSecondRemoteCall() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Pornografi, 0.9f))
        val classifier = classifier(remote)

        val first = classifier.classifyText("https://www.a.com/1", SAFE_TEXT)
        val second = classifier.classifyText("https://a.com/2", "  $SAFE_TEXT  ")

        assertEquals(1, remote.textCalls)
        assertEquals(VerdictSource.Llm, first.source)
        assertEquals(VerdictSource.Cache, second.source)
        assertEquals(first.category, second.category)
        assertEquals(first.blocked, second.blocked)

        now += VerdictCache.DEFAULT_TTL_MILLIS
        classifier.classifyText("https://a.com/3", SAFE_TEXT)
        assertEquals(2, remote.textCalls)
    }

    @Test
    fun shortTextIsSafeWithoutRemoteCall() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Judi, 0.99f))

        val verdict = classifier(remote).classifyText("https://a.com", "slot gacor !!! ... ???")

        assertFalse(verdict.blocked)
        assertEquals(ContentCategory.Aman, verdict.category)
        assertEquals(0, remote.textCalls)
    }

    @Test
    fun longTextIsTruncatedBeforeSending() = runTest {
        val remote = FakeRemote()

        classifier(remote).classifyText(null, "a".repeat(20_000))

        assertEquals(SurfiaContentClassifier.MAX_TEXT_CHARS, remote.lastText?.length)
    }

    @Test
    fun imageWithoutRemoteIsSafe() = runTest {
        val verdict = classifier(remote = null).classifyImage("https://a.com", byteArrayOf(1, 2, 3), ImageFormat.Png)

        assertFalse(verdict.blocked)
        assertEquals(ContentCategory.Aman, verdict.category)
    }

    @Test
    fun imageGoesToRemoteAndIsCached() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Pornografi, 0.8f))
        val classifier = classifier(remote)
        val image = byteArrayOf(1, 2, 3)

        val first = classifier.classifyImage("https://a.com", image, ImageFormat.Png)
        val second = classifier.classifyImage("https://a.com", image, ImageFormat.Png)

        // A score over the threshold (no decision from the Worker) covers the image.
        assertTrue(first.censor)
        assertEquals(VerdictSource.Llm, first.source)
        assertEquals(VerdictSource.Cache, second.source)
        assertEquals(1, remote.imageCalls)
        assertEquals("base64-3", remote.lastImage)
    }

    @Test
    fun undecodableImageIsSafeWithoutRemoteCall() = runTest {
        val remote = FakeRemote(remoteResult(ContentCategory.Pornografi, 0.99f))

        val verdict = classifier(remote).classifyImage("https://a.com", ByteArray(0), ImageFormat.Jpeg)

        assertFalse(verdict.blocked)
        assertEquals(0, remote.imageCalls)
    }

    @Test
    fun imageRemoteErrorIsUnavailableNotSafe() = runTest {
        val remote = FakeRemote(error = IOException("offline"))

        val verdict = classifier(remote).classifyImage("https://a.com", byteArrayOf(9), ImageFormat.Jpeg)

        assertFalse(verdict.blocked)
        assertEquals("nothing was judged", VerdictSource.Unavailable, verdict.source)
    }

    companion object {
        const val SAFE_TEXT =
            "Resep nasi goreng kampung yang mudah dibuat di rumah dengan bumbu sederhana dan telur."

        const val JUDI_TEXT =
            "SLOT GACOR HARI INI! Situs judi online terpercaya dengan RTP live tertinggi 98%. Main slot " +
                "gacor maxwin, deposit pulsa tanpa potongan, bonus new member 100%. Daftar sekarang dan raih " +
                "jackpot! Link alternatif tersedia. Togel, kasino live, taruhan bola."

        /** [category] gets [p]; the rest goes to Aman (or to Judi when [category] is Aman). */
        fun decided(category: ContentCategory, action: RemoteAction, notifyParent: Boolean) = RemoteResult(
            category, 1f, ContentCategory.entries.associateWith { if (it == category) 1f else 0f }, action, notifyParent,
        )

        fun remoteResult(category: ContentCategory, p: Float): RemoteResult {
            val other = if (category == ContentCategory.Aman) ContentCategory.Judi else ContentCategory.Aman
            val probabilities = ContentCategory.entries.associateWith {
                when (it) {
                    category -> p
                    other -> 1f - p
                    else -> 0f
                }
            }
            return RemoteResult(category, p, probabilities)
        }
    }

    // ---- Site names -----------------------------------------------------------------------------

    @Test
    fun obviousSiteNamesAreBlockedWithoutAskingLlm() = runTest {
        val remote = FakeRemote()
        val c = classifier(remote)
        for ((domain, category) in listOf(
            "pornhub.com" to ContentCategory.Pornografi,
            "bestpornvideos.net" to ContentCategory.Pornografi,
            "bokep-indo.xyz" to ContentCategory.Pornografi,
            "m.xnxx.com" to ContentCategory.Pornografi,
            "slotgacor88.net" to ContentCategory.Judi,
            "togel-online.org" to ContentCategory.Judi,
            "slot88resmi.com" to ContentCategory.Judi,
        )) {
            val verdict = c.classifyDomain(domain)
            assertEquals(domain, category, verdict?.category)
            assertTrue(domain, verdict!!.blocked)
            assertEquals(VerdictSource.Keyword, verdict.source)
        }
        assertTrue(remote.domainCalls.isEmpty())
    }

    @Test
    fun lookalikeNamesAreLeftToLlm() = runTest {
        val remote = FakeRemote()
        val c = classifier(remote)
        val names = listOf(
            "essex.ac.uk", "sussex.ac.uk", "judith.com", "judika.id", "burunggacor.com",
            "javascript.info", "wikipedia.org", "kompas.com", "kontrol.id", "slotcar.com",
        )
        for (domain in names) {
            assertNull(domain, DomainKeywords.match(domain))
            assertFalse(domain, c.classifyDomain(domain)!!.blocked)
        }
        assertEquals(names, remote.domainCalls)
    }

    @Test
    fun llmJudgesOtherNamesOnceAndFailuresAreNotKept() = runTest {
        val remote = FakeRemote(result = remoteResult(ContentCategory.Pornografi, 0.8f))
        val c = classifier(remote)

        val first = c.classifyDomain("situs-dewasa.example")!!
        assertTrue(first.blocked)
        assertEquals(VerdictSource.Llm, first.source)
        assertEquals(VerdictSource.Cache, c.classifyDomain("situs-dewasa.example")!!.source)
        assertEquals(1, remote.domainCalls.size)

        remote.error = IOException("offline")
        assertNull(c.classifyDomain("lain.example"))
        remote.error = null
        remote.result = remoteResult(ContentCategory.Aman, 0.9f)
        assertFalse(c.classifyDomain("lain.example")!!.blocked)
        assertEquals(listOf("situs-dewasa.example", "lain.example", "lain.example"), remote.domainCalls)
    }

    @Test
    fun demoModeOnlyUsesTheKeywordList() = runTest {
        val c = classifier(remote = null)
        assertTrue(c.classifyDomain("xvideos.com")!!.blocked)
        assertFalse(c.classifyDomain("contoh.com")!!.blocked)
    }
}
