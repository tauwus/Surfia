package com.ayomancing.surfia.data.model

import java.time.Instant
import java.time.LocalDate

/*
 * Domain models shared by the data layer, the classifier, the child-side protection and the
 * parent screens. Firestore documents map 1:1 to these (see docs/ARCHITECTURE.md).
 * UI screens keep their own small display models; ViewModels convert.
 */

/** What the classifier decides a piece of content is. Ids are the strings stored in Firestore and sent to Jev. */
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
)

/** Who created a rule: the parent by hand / by deciding an incident, or the classifier automatically. */
enum class RuleSource(val id: String) {
    Parent("parent"),
    Auto("auto");

    companion object {
        fun fromId(id: String?): RuleSource = entries.firstOrNull { it.id == id } ?: Parent
    }
}

/**
 * Whitelist / blacklist entry for one domain (normalized: lowercase, no scheme, no "www.").
 * A parent rule always wins over the classifier.
 */
data class BlockRule(
    val domain: String,
    val blocked: Boolean,
    val category: ContentCategory?,
    val source: RuleSource,
    val updatedAt: Instant,
)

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
)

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
