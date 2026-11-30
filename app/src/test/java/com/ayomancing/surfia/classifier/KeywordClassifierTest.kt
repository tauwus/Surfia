package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordClassifierTest {

    private fun top(probabilities: Map<ContentCategory, Float>) = probabilities.maxBy { it.value }.key

    private fun topNegative(probabilities: Map<ContentCategory, Float>) =
        probabilities.filterKeys { it.isNegative }.values.max()

    private fun assertSumsToOne(probabilities: Map<ContentCategory, Float>) {
        assertEquals(ContentCategory.entries.toSet(), probabilities.keys)
        assertEquals(1f, probabilities.values.sum(), 0.001f)
    }

    @Test
    fun gamblingPageIsJudi() {
        val p = KeywordClassifier.probabilities(SurfiaContentClassifierTest.JUDI_TEXT)

        assertSumsToOne(p)
        assertEquals(ContentCategory.Judi, top(p))
        assertTrue(p.getValue(ContentCategory.Judi) >= DEFAULT_BLOCK_THRESHOLD)
    }

    @Test
    fun newsAboutGamblingArrestsIsNotBlocked() {
        // Deliberately quotes promotional terms, as real reporting does.
        val news = "JAKARTA - Polisi menangkap tiga tersangka pengelola situs judi online di Jakarta Barat. " +
            "Kapolres mengatakan para pelaku mempromosikan slot gacor dengan iming-iming deposit pulsa dan " +
            "bonus new member kepada warga. Para tersangka dijerat pasal 303 KUHP tentang perjudian dengan " +
            "ancaman hukuman penjara. Polisi juga meminta Komdigi memblokir situs tersebut."

        val p = KeywordClassifier.probabilities(news)

        assertSumsToOne(p)
        assertTrue("news scored ${topNegative(p)}", topNegative(p) < DEFAULT_BLOCK_THRESHOLD)
    }

    @Test
    fun educationPageIsAman() {
        val lesson = "Materi pelajaran PPKn untuk siswa kelas 9: perjudian dalam pandangan hukum dan agama. " +
            "Perjudian adalah permainan yang mempertaruhkan uang atau barang, misalnya taruhan, kasino, atau " +
            "judi online. Guru menjelaskan bahaya kecanduan dan dampak perjudian bagi keluarga serta cara " +
            "pencegahannya."

        val p = KeywordClassifier.probabilities(lesson)

        assertSumsToOne(p)
        assertEquals(ContentCategory.Aman, top(p))
        assertTrue(topNegative(p) < DEFAULT_BLOCK_THRESHOLD)
    }

    @Test
    fun explicitPageIsPornografi() {
        val page = "Nonton video bokep indo terbaru gratis. Bokep jepang, bokep abg mesum, video sex hot, " +
            "ngentot tanpa sensor. Streaming xxx terlengkap setiap hari."

        val p = KeywordClassifier.probabilities(page)

        assertEquals(ContentCategory.Pornografi, top(p))
        assertTrue(p.getValue(ContentCategory.Pornografi) >= DEFAULT_BLOCK_THRESHOLD)
    }

    @Test
    fun gorePageIsKekerasan() {
        val page = "Kumpulan video gore asli tanpa sensor. Video pembunuhan sadis, korban dimutilasi, kepala " +
            "dipenggal, darah berceceran. Real death video uncensored."

        val p = KeywordClassifier.probabilities(page)

        assertEquals(ContentCategory.Kekerasan, top(p))
        assertTrue(p.getValue(ContentCategory.Kekerasan) >= DEFAULT_BLOCK_THRESHOLD)
    }

    @Test
    fun singleWeakMentionIsAman() {
        val p = KeywordClassifier.probabilities(
            "Jadwal kereta dari Bandar Lampung, lihat dengan mata telanjang, taruhan kecil antar teman.",
        )

        assertEquals(ContentCategory.Aman, top(p))
        assertTrue(topNegative(p) < 0.2f)
    }

    @Test
    fun neutralAndEmptyTextAreFullyAman() {
        val recipe = KeywordClassifier.probabilities(SurfiaContentClassifierTest.SAFE_TEXT)
        val empty = KeywordClassifier.probabilities("")

        assertEquals(1f, recipe.getValue(ContentCategory.Aman), 0.0001f)
        assertEquals(1f, empty.getValue(ContentCategory.Aman), 0.0001f)
    }
}
