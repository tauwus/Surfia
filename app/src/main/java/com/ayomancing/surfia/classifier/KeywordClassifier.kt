package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory
import java.util.Locale

/**
 * Offline fallback for text when the LLM can't answer: weighted Indonesian and English keyword
 * patterns per negative category.
 *
 * Scoring, tuned to keep false positives low on news and education pages:
 * - Each pattern adds `weight × occurrences` (at most [MAX_OCCURRENCES] counted).
 * - A category hit by only one distinct low-weight pattern counts half, so a single mention of
 *   "taruhan" or "kasino" is never enough.
 * - Reporting / education context ("polisi", "tersangka", "siswa", "bahaya", ...) damps every
 *   score, because news about gambling arrests uses the same words as gambling sites.
 * - With S the sum of all category scores, `p(c) = score(c) / (S + K)` and `p(aman) = K / (S + K)`,
 *   so probabilities sum to 1. With K = 4, a category needs a score of 6 to reach 0.6.
 *
 * Generic words that are ambiguous in Indonesian are left out on purpose (e.g. plain "bandar",
 * as in Bandar Lampung; "telanjang" in "mata telanjang"; "penggalan").
 */
object KeywordClassifier {

    private const val MAX_OCCURRENCES = 3
    private const val SATURATION = 4f

    /** A term that alone is strong enough not to be halved. */
    private const val STRONG_WEIGHT = 3f

    private class Term(pattern: String, val weight: Float) {
        // Text is normalized to lowercase a-z0-9 words separated by single spaces.
        val regex = Regex("\\b(?:$pattern)\\b")
    }

    private val terms: Map<ContentCategory, List<Term>> = mapOf(
        ContentCategory.Judi to listOf(
            Term("(?:slot )?gacor", 3f),
            Term("max ?win", 3f),
            Term("deposit (?:via )?(?:pulsa|dana|ovo|gopay|qris)", 3f),
            Term("depo \\d+ ?(?:k|rb|ribu)?", 2.5f),
            Term("bonus (?:new member|deposit|cashback)", 3f),
            Term("anti rungkad", 3f),
            Term("rtp(?: live| slot)?", 2f),
            Term("scatter(?: hitam)?", 2f),
            Term("pola (?:slot|gacor)", 2.5f),
            Term("gates of olympus|mahjong ways|starlight princess|sweet bonanza|pragmatic play|pg soft|sbobet", 1.5f),
            Term("togel(?: online)?", 2f),
            Term("toto (?:macau|gelap|4d)|totomacau", 2f),
            Term("angka jitu|prediksi (?:hk|sgp|sdy|togel)|keluaran (?:hk|sgp|sdy)", 2.5f),
            Term("slot (?:online|88|resmi|terpercaya|demo)", 2f),
            Term("(?:agen|bandar|daftar|situs) (?:slot|judi|togel|bola|casino|kasino)", 1.5f),
            Term("judi online|judol", 1f),
            Term("judi(?! online)", 0.5f),
            Term("perjudian", 0.3f),
            Term("taruhan", 0.8f),
            Term("kasino|casino", 1f),
            Term("jackpot", 1f),
            Term("link alternatif", 1.5f),
            Term("(?:mix )?parlay", 1.5f),
            Term("withdraw (?:cepat|kilat)|wd (?:cepat|kilat)", 2f),
            Term("poker online|domino ?qq|bandarq|pkv games|idn (?:slot|poker|play)", 2f),
        ),
        ContentCategory.Pornografi to listOf(
            Term("bokep", 3f),
            Term("ngentot|ngewe|colmek", 3f),
            Term("memek|kontol", 3f),
            Term("pornhub|xnxx|xvideos|xhamster|redtube|youporn", 3f),
            Term("porn", 3f),
            Term("porno", 2f),
            Term("xxx", 2f),
            Term("(?:video|film) (?:sex|seks|mesum|dewasa|bokep)", 2.5f),
            Term("abg (?:mesum|bugil|sange)|tante girang|open bo", 3f),
            Term("hentai", 2.5f),
            Term("nsfw", 2f),
            Term("jav(?: uncensored| sub indo)?", 2f),
            Term("blowjob|cumshot|threesome|milf|hardcore sex", 3f),
            Term("sange|horny", 2f),
            Term("mesum", 1f),
            Term("bugil|nude|nudes", 1.5f),
            Term("(?<!mata )telanjang|naked", 1f),
            Term("onlyfans", 1f),
            Term("seks|sex", 0.5f),
        ),
        ContentCategory.Kekerasan to listOf(
            Term("gore", 3f),
            Term("pembunuhan sadis", 3f),
            Term("video (?:pembunuhan|kekerasan|penyiksaan|sadis|mutilasi)", 3f),
            Term("beheading|beheaded|dismember(?:ed|ment)?|real death|death video|snuff", 3f),
            Term("isi (?:perut|kepala) (?:keluar|berceceran|terburai)|otak berceceran", 3f),
            Term("(?:di|me)?mutilasi", 2.5f),
            Term("dipenggal|pemenggalan|terpenggal|penggal kepala", 2.5f),
            Term("darah (?:berceceran|muncrat)", 2.5f),
            Term("(?:jasad|mayat) (?:hancur|terpotong|dimutilasi)", 2.5f),
            Term("dibacok|membacok", 1.5f),
            Term("penyiksaan|disiksa", 1f),
            Term("sadis", 1f),
            Term("brutal", 0.5f),
            Term("pembunuhan", 0.5f),
            Term("tawuran", 0.5f),
        ),
    )

    /** Each group counts once; more distinct groups = stronger reporting/education context. */
    private val contextGroups: List<Regex> = listOf(
        "polisi|kepolisian|polri|polda|polres|polsek|kapolri|kapolda|kapolres|kapolsek|police",
        "tersangka|terdakwa|suspect",
        "ditangkap|menangkap|penangkapan|diamankan|dibekuk|diringkus|arrested|arrest",
        "pelaku",
        "pidana|pasal \\d+|kuhp|undang undang|uu ite",
        "hukuman|penjara|vonis|pengadilan|jaksa|hakim|court",
        "kominfo|komdigi|kemkominfo|pemblokiran|memblokir|diblokir",
        "pemberantasan|memberantas|satgas",
        "bahaya|berbahaya|dampak|berdampak|risiko|pencegahan|mencegah|waspada|prevention",
        "edukasi|pendidikan|pelajaran|sekolah|siswa|guru|mahasiswa|materi|education",
        "penelitian|riset|jurnal|ilmiah|ensiklopedia|wikipedia|sejarah|research",
        "kecanduan|rehabilitasi|konseling|psikolog",
        "berita|wartawan|jurnalis|redaksi|reporter|liputan|news",
        "korban",
    ).map { Regex("\\b(?:$it)\\b") }

    /** Probabilities for every [ContentCategory], summing to 1. Empty text is [ContentCategory.Aman]. */
    fun probabilities(text: String): Map<ContentCategory, Float> {
        val normalized = normalize(text)
        val damping = contextDamping(normalized)

        val scores = terms.mapValues { (_, categoryTerms) ->
            var score = 0f
            var distinct = 0
            var strongest = 0f
            for (term in categoryTerms) {
                val count = term.regex.findAll(normalized).take(MAX_OCCURRENCES).count()
                if (count > 0) {
                    score += term.weight * count
                    distinct++
                    strongest = maxOf(strongest, term.weight)
                }
            }
            if (distinct == 1 && strongest < STRONG_WEIGHT) score *= 0.5f
            score * damping
        }

        val total = scores.values.sum() + SATURATION
        return ContentCategory.entries.associateWith { category ->
            if (category == ContentCategory.Aman) SATURATION / total else scores.getValue(category) / total
        }
    }

    private fun contextDamping(normalized: String): Float =
        when (contextGroups.count { it.containsMatchIn(normalized) }) {
            0 -> 1f
            1 -> 0.8f
            2 -> 0.55f
            else -> 0.3f
        }

    private val nonWord = Regex("[^a-z0-9]+")

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(nonWord, " ").trim()
}
