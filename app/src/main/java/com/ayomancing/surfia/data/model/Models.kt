package com.ayomancing.surfia.data.model

import java.time.Instant
import java.time.LocalDate

/*
 * Domain models shared by the data layer, the classifier, the child-side protection and the
 * parent screens. Firestore documents map 1:1 to these (see docs/ARCHITECTURE.md).
 * UI screens keep their own small display models; ViewModels convert.
 */

/** What the classifier decides a piece of content is. Ids are the strings stored in Firestore and sent to the LLM. */
enum class ContentCategory(val id: String, val label: String) {
    Aman("aman", "Aman"),
    Pornografi("pornografi", "Pornografi"),
    Judi("judi", "Perjudian"),
    Kekerasan("kekerasan", "Kekerasan");

    val isNegative: Boolean get() = this != Aman

    companion object {
        fun fromId(id: String?): ContentCategory = entries.firstOrNull { it.id == id } ?: Aman
    }
}

/** The parent account (one per family). Child devices sign in with the same account. */
data class ParentAccount(
    val uid: String,
    val name: String,
    val email: String,
    val phone: String = "",
)

enum class Gender(val id: String, val label: String) {
    Male("male", "Laki-laki"),
    Female("female", "Perempuan");

    companion object {
        fun fromId(id: String?): Gender = entries.firstOrNull { it.id == id } ?: Male
    }
}

data class Child(
    val id: String,
    val name: String,
    val birthDate: LocalDate?,
    val gender: Gender,
    /** Savior (protection) switched on on this child's device. */
    val saviorActive: Boolean,
    /**
     * What the child's device last said about its accessibility service, the part that really
     * checks content: running or not, and when ([protectionSeenAt], null if it never reported).
     * saviorActive alone is only the switch; see [protectionStatus].
     */
    val protectionOn: Boolean = false,
    val protectionSeenAt: Instant? = null,
)

/** What the parent is told about a child's protection. */
enum class ProtectionStatus {
    /** Savior on and the device recently said its service runs. */
    Active,

    /** Savior switched off. */
    Off,

    /** Savior on, but the device says its accessibility service is off: nothing is checked. */
    ServiceOff,

    /** Savior on, but the device hasn't reported recently (off, offline, app removed or stopped). */
    NotConnected,
}

/** A device reports every [PROTECTION_REPORT_INTERVAL]; after [PROTECTION_STALE_AFTER] without one it counts as not connected. */
val PROTECTION_REPORT_INTERVAL: java.time.Duration = java.time.Duration.ofMinutes(15)
val PROTECTION_STALE_AFTER: java.time.Duration = java.time.Duration.ofMinutes(40)

fun Child.protectionStatus(now: Instant): ProtectionStatus {
    if (!saviorActive) return ProtectionStatus.Off
    val seen = protectionSeenAt ?: return ProtectionStatus.NotConnected
    if (!protectionOn) return ProtectionStatus.ServiceOff
    return if (seen.plus(PROTECTION_STALE_AFTER).isBefore(now)) ProtectionStatus.NotConnected else ProtectionStatus.Active
}

/** Who created a rule: the parent by hand / by deciding an incident, or the classifier automatically. */
enum class RuleSource(val id: String) {
    Parent("parent"),
    Auto("auto");

    companion object {
        fun fromId(id: String?): RuleSource = entries.firstOrNull { it.id == id } ?: Parent
    }
}

/** What a rule covers: a website (domain, optionally one page) or an app on the child's phone. */
enum class RuleKind(val id: String) {
    Site("site"),
    App("app");

    companion object {
        fun fromId(id: String?): RuleKind = entries.firstOrNull { it.id == id } ?: Site
    }
}

/**
 * Whitelist / blacklist entry for one domain (normalized: lowercase, no scheme, no "www."), or,
 * with [kind] [RuleKind.App], a blocked app: [domain] is then its package name and [appName]
 * what the parent sees (the parent's phone can't look the child's apps up). Apps are only ever
 * blocked by a rule, never whitelisted: unblocking deletes the rule, and the app keeps being checked.
 * A parent rule always wins over the classifier.
 */
data class BlockRule(
    val domain: String,
    val blocked: Boolean,
    val category: ContentCategory?,
    val source: RuleSource,
    val updatedAt: Instant,
    /**
     * "" for the whole domain (a site the parent typed in Izin & Blokir). Otherwise one page
     * ([pagePath]): a decision on an incident covers only the page it happened on, so allowing
     * one article doesn't whitelist a whole site and blocking one doesn't block all of it.
     */
    val path: String = "",
    val kind: RuleKind = RuleKind.Site,
    val appName: String? = null,
    /** Child this rule applies to, or null for all children in the family. */
    val childId: String? = null,
) {
    val key: String get() = if (kind == RuleKind.App) appRuleKey(domain, childId) else ruleKey(domain, path, childId)

    val isApp: Boolean get() = kind == RuleKind.App

    /** What the parent sees: "contoh.com", "contoh.com/halaman", or the app's name. */
    val label: String get() = when {
        isApp -> appName?.takeIf { it.isNotBlank() } ?: domain
        path.isEmpty() || path == "/" -> domain
        else -> domain + path
    }
}

/**
 * Where a parent's decision on this incident applies: the page it happened on (domain and
 * [pagePath]), or null for content in an app. An app is never whitelisted or blocked as a
 * whole by one decision; its screen keeps being checked.
 */
fun Incident.decisionTarget(): Pair<String, String>? {
    if (url.isBlank()) return null
    val domain = normalizeDomain(url)
    // Judged by its name: the decision covers the whole site.
    if (siteWide) return if (domain.isEmpty()) null else domain to ""
    val path = pagePath(url)
    return if (domain.isEmpty() || path.isEmpty()) null else domain to path
}

/** The parent's answer to an incident. No answer (Pending) counts as blocked on the child device. */
enum class Decision(val id: String) {
    Pending("pending"),
    Blocked("blocked"),
    Allowed("allowed");

    companion object {
        fun fromId(id: String?): Decision = entries.firstOrNull { it.id == id } ?: Pending
    }
}

enum class ContentKind(val id: String) {
    Text("text"),
    Image("image"),
    Video("video");

    companion object {
        fun fromId(id: String?): ContentKind = entries.firstOrNull { it.id == id } ?: Text
    }
}

/** Something negative was blocked on a child device; the parent is notified and decides. */
data class Incident(
    val id: String,
    val childId: String,
    val childName: String,
    val url: String,
    val domain: String,
    val category: ContentCategory,
    val confidence: Float,
    val kind: ContentKind,
    /** Firebase Storage path of the evidence screenshot, or null when none was taken. */
    val screenshotPath: String?,
    /** App the content was seen in (package name), or null for Surfia's own browser. */
    val sourceApp: String?,
    val createdAt: Instant,
    val decision: Decision,
    /**
     * True when the whole site was judged negative from its domain name (before its page was
     * read): the parent's decision then covers the site, not only the page that was open.
     */
    val siteWide: Boolean = false,
    /** The app's name as the child's phone shows it, for content seen in an app; null otherwise. */
    val sourceAppName: String? = null,
)

/** What the parent sees as the source of an incident: the app's name, or the site. */
val Incident.sourceLabel: String
    get() = sourceAppName?.takeIf { it.isNotBlank() }
        ?: sourceApp?.takeIf { url.isBlank() }?.let(::knownAppName)
        ?: domain.ifBlank { url }

/**
 * Time a child spent in one app on one day (Fungsi 3 for apps). The child's phone adds to it
 * while the app is in front; [opens] counts the times it was opened for more than a moment.
 */
data class AppUsage(
    val childId: String,
    val day: LocalDate,
    val packageName: String,
    val appName: String,
    val seconds: Long,
    val opens: Int,
    val lastUsedAt: Instant,
) {
    val id: String get() = appUsageId(childId, day, packageName)
}

/** Document id of one child's use of one app on one day. */
fun appUsageId(childId: String, day: LocalDate, packageName: String): String = "${childId}_${day}_$packageName"

/** One page/content view on a child device, the raw log behind the reports (Fungsi 3). */
data class Visit(
    val id: String,
    val childId: String,
    val url: String,
    val domain: String,
    val title: String,
    val category: ContentCategory,
    val blocked: Boolean,
    val sourceApp: String?,
    val createdAt: Instant,
)

/** Which side of the app this device runs (chosen on Pilih Pengguna / Pilih Anak). */
sealed interface DeviceRole {
    data object Parent : DeviceRole
    data class ChildDevice(val childId: String) : DeviceRole
}
