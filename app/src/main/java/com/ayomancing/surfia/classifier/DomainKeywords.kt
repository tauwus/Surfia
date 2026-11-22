package com.ayomancing.surfia.classifier

import com.ayomancing.surfia.data.model.ContentCategory

/**
 * The instant, offline half of the domain check: words in a site's name that leave no doubt
 * (`pornhub.com`, `bokepindo.xyz`, `slotgacor88.net`). Any hit blocks the site before its page
 * is read.
 *
 * Unlike [KeywordClassifier] (scored, for page text), this is a plain substring match on the
 * name with dots and hyphens removed, because domain words run together ("bestpornvideos").
 * So only long or unmistakable terms are listed; short ones that hide inside ordinary words
 * are left out or narrowed: "sex" (essex, sussex), plain "judi" (judith, judika), plain "slot"
 * (slotcar), plain "gacor" (burung gacor, a bird hobby), "jav" (java).
 */
object DomainKeywords {

    private val terms: Map<ContentCategory, List<Regex>> = mapOf(
        ContentCategory.Pornografi to listOf(
            "porn", "xnxx", "xvideo", "xhamster", "redtube", "youjizz", "spankbang", "brazzers",
            "bokep", "ngentot", "ngewe", "memek", "kontol", "colmek", "hentai", "nhentai",
            "xxx", "sexvideo", "freesex", "sexcam", "videosex", "videoseks", "filmseks",
            "javhd", "javsub", "jav(?:69|xxx|tube)", "onlyfans",
            "camgirl", "chaturbate", "stripchat", "livejasmin",
            "tantegirang", "abgmesum", "videomesum", "bugil",
        ),
        ContentCategory.Judi to listOf(
            "slotgacor", "maxwin", "slot(?:online|resmi|demo|88|777|\\d)",
            "togel", "totomacau", "toto(?:4d|slot|gelap)", "sbobet", "judionline", "judibola",
            "judislot", "situsjudi", "agenjudi", "bandarjudi", "casino", "kasino",
            "pokeronline", "dominoqq", "bandarq", "pkvgames", "sportsbook", "1xbet", "parlay",
        ),
    ).mapValues { (_, patterns) -> patterns.map { Regex(it) } }

    /** The negative category the domain's name points to, or null when it says nothing. */
    fun match(domain: String): ContentCategory? {
        val name = domain.lowercase().substringBeforeLast('.').replace(".", "").replace("-", "")
        if (name.isEmpty()) return null
        return terms.entries.firstOrNull { (_, patterns) -> patterns.any { it.containsMatchIn(name) } }?.key
    }
}
