package com.ayomancing.surfia.data.firebase

import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Date

class FirestoreMappersTest {

    private val instant = Instant.parse("2026-10-01T08:30:15.123456789Z")

    @Test
    fun instantFrom_handlesTimestampDateAndMillis() {
        assertEquals(instant, instantFrom(instant.toTimestamp()))
        assertEquals(Instant.ofEpochMilli(1_000), instantFrom(Date(1_000)))
        assertEquals(Instant.ofEpochMilli(2_000), instantFrom(2_000L))
        assertNull(instantFrom(null))
        assertNull(instantFrom("2026-10-01"))
    }

    @Test
    fun toTimestamp_keepsSecondsAndNanos() {
        val ts = instant.toTimestamp()
        assertEquals(instant.epochSecond, ts.seconds)
        assertEquals(instant.nano, ts.nanoseconds)
    }

    @Test
    fun family_usesDocumentThenFallbacks() {
        val fromDoc = familyFromMap("u1", mapOf("name" to "Naruto", "email" to "n@x.com", "phone" to "0812"), "Auth Name", "a@x.com")
        assertEquals("Naruto", fromDoc.name)
        assertEquals("n@x.com", fromDoc.email)
        assertEquals("0812", fromDoc.phone)

        val noDoc = familyFromMap("u1", null, "Auth Name", "a@x.com")
        assertEquals("u1", noDoc.uid)
        assertEquals("Auth Name", noDoc.name)
        assertEquals("a@x.com", noDoc.email)
        assertEquals("", noDoc.phone)

        val blankName = familyFromMap("u1", mapOf("name" to " "), null, null)
        assertEquals("", blankName.name)
    }

    @Test
    fun child_roundTrips() {
        val map = childToMap("Budi", LocalDate.of(2020, 3, 12), Gender.Male, saviorActive = true)
        assertEquals("2020-03-12", map["birthDate"])
        assertEquals("male", map["gender"])
        assertEquals(
            Child("c1", "Budi", LocalDate.of(2020, 3, 12), Gender.Male, saviorActive = true),
            childFromMap("c1", map),
        )
    }

    @Test
    fun child_toleratesMissingAndBadFields() {
        val child = childFromMap("c2", mapOf("name" to "Sari", "birthDate" to "03-07-2019", "gender" to "female"))
        assertNull(child.birthDate)
        assertEquals(Gender.Female, child.gender)
        assertFalse(child.saviorActive)
        assertNull(childToMap("Sari", null, Gender.Female, false)["birthDate"])
    }

    @Test
    fun rule_roundTripsAndDefaults() {
        val map = ruleToMap("situs-judi.example", blocked = true, ContentCategory.Judi, RuleSource.Auto) +
            ("updatedAt" to instant.toTimestamp())
        val rule = ruleFromMap("situs-judi.example", map)
        assertEquals("situs-judi.example", rule.domain)
        assertTrue(rule.blocked)
        assertEquals(ContentCategory.Judi, rule.category)
        assertEquals(RuleSource.Auto, rule.source)
        assertEquals(instant, rule.updatedAt)

        val sparse = ruleFromMap("wikipedia.org", mapOf("blocked" to false))
        assertEquals("wikipedia.org", sparse.domain)
        assertNull(sparse.category)
        assertEquals(RuleSource.Parent, sparse.source)
        assertEquals(Instant.EPOCH, sparse.updatedAt)
        // Rules written before app rules existed have no kind: they are site rules.
        assertEquals(com.ayomancing.surfia.data.model.RuleKind.Site, sparse.kind)
    }

    @Test
    fun appRule_keepsThePackageCase() {
        val pkg = "com.miHoYo.GenshinImpact"
        val map = ruleToMap(pkg, true, null, RuleSource.Parent, kind = com.ayomancing.surfia.data.model.RuleKind.App, appName = "Genshin Impact")
        val rule = ruleFromMap(com.ayomancing.surfia.data.model.appRuleKey(pkg), map)
        assertEquals(pkg, rule.domain)
        assertTrue(rule.isApp)
        assertEquals("Genshin Impact", rule.label)
        assertEquals("app:$pkg", rule.key)
    }

    @Test
    fun appUsage_readsTheDayAndCounts() {
        val usage = appUsageFromMap(
            "budi_2026-11-20_com.ss.android.ugc.trill",
            mapOf(
                "childId" to "budi", "day" to "2026-11-20", "packageName" to "com.ss.android.ugc.trill",
                "appName" to "TikTok", "seconds" to 125L, "opens" to 2L, "lastUsedAt" to instant.toTimestamp(),
            ),
        )!!
        assertEquals(LocalDate.of(2026, 11, 20), usage.day)
        assertEquals(125L, usage.seconds)
        assertEquals(2, usage.opens)
        assertEquals("budi_2026-11-20_com.ss.android.ugc.trill", usage.id)
        assertNull(appUsageFromMap("x", mapOf("childId" to "budi")))
    }

    @Test
    fun alwaysAllowedApps() {
        assertTrue(com.ayomancing.surfia.data.model.isAlwaysAllowedApp("com.android.settings"))
        assertTrue(com.ayomancing.surfia.data.model.isAlwaysAllowedApp("com.samsung.android.emergencymode.service"))
        assertFalse(com.ayomancing.surfia.data.model.isAlwaysAllowedApp("com.ss.android.ugc.trill"))
    }

    @Test
    fun newIncident_isPendingWithNormalizedDomain() {
        val incident = Incident(
            id = "ignored",
            childId = "budi",
            childName = "Budi",
            url = "https://www.Situs-Judi.example/daftar",
            domain = "",
            category = ContentCategory.Judi,
            confidence = 1.4f,
            kind = ContentKind.Image,
            screenshotPath = "ignored",
            sourceApp = "com.android.chrome",
            createdAt = instant,
            decision = Decision.Blocked,
        )
        val map = newIncidentToMap(incident)
        assertEquals("situs-judi.example", map["domain"])
        assertEquals("pending", map["decision"])
        assertNull(map["screenshotPath"])
        assertNull(map["decidedAt"])
        assertEquals(1.0, map["confidence"])
        assertEquals("image", map["kind"])
        assertFalse(map.containsKey("createdAt"))
    }

    @Test
    fun incident_fromMap() {
        val incident = incidentFromMap(
            "i1",
            mapOf(
                "childId" to "sari",
                "childName" to "Sari",
                "url" to "https://konten-dewasa.example/a",
                "domain" to "konten-dewasa.example",
                "category" to "pornografi",
                "confidence" to 0.88,
                "kind" to "video",
                "screenshotPath" to "families/u/incidents/i1.jpg",
                "sourceApp" to null,
                "createdAt" to instant.toTimestamp(),
                "decision" to "allowed",
            ),
        )
        assertEquals("i1", incident.id)
        assertEquals(ContentCategory.Pornografi, incident.category)
        assertEquals(0.88f, incident.confidence, 1e-6f)
        assertEquals(ContentKind.Video, incident.kind)
        assertEquals("families/u/incidents/i1.jpg", incident.screenshotPath)
        assertNull(incident.sourceApp)
        assertEquals(instant, incident.createdAt)
        assertEquals(Decision.Allowed, incident.decision)

        val unknown = incidentFromMap("i2", mapOf("category" to "lainnya", "decision" to "?"))
        assertEquals(ContentCategory.Aman, unknown.category)
        assertEquals(Decision.Pending, unknown.decision)
    }

    @Test
    fun visit_roundTrips() {
        val visit = Visit(
            id = "v1",
            childId = "budi",
            url = "https://www.wikipedia.org/wiki/Tata_Surya",
            domain = "www.Wikipedia.org",
            title = "Tata Surya",
            category = ContentCategory.Aman,
            blocked = false,
            sourceApp = null,
            createdAt = instant,
        )
        val map = visitToMap(visit)
        assertTrue(map["createdAt"] is Timestamp)
        assertEquals(visit.copy(domain = "wikipedia.org"), visitFromMap("v1", map))
    }

    @Test
    fun device_mapsRole() {
        assertEquals(mapOf("role" to "parent", "childId" to null), deviceToMap(DeviceRole.Parent))
        assertEquals(mapOf("role" to "child", "childId" to "budi"), deviceToMap(DeviceRole.ChildDevice("budi")))
    }

    @Test
    fun screenshotPath_followsSchema() {
        assertEquals("incidentScreenshots/i9", screenshotDocPath("i9"))
    }

    @Test
    fun imageContentType_detectsPng() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D)
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        assertEquals("image/png", imageContentType(png))
        assertEquals("image/jpeg", imageContentType(jpeg))
        assertEquals("image/jpeg", imageContentType(ByteArray(0)))
    }
}
