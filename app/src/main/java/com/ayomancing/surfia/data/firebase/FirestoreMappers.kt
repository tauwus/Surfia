package com.ayomancing.surfia.data.firebase

import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.ContentKind
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.ParentAccount
import com.ayomancing.surfia.data.model.RuleKind
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import com.google.firebase.Timestamp
import java.time.Instant
import java.time.LocalDate
import java.util.Date

/*
 * Pure conversions between Firestore document maps and the domain models (schema in
 * docs/ARCHITECTURE.md). Server timestamps (createdAt / updatedAt / decidedAt written with
 * FieldValue.serverTimestamp()) are added by the repository, not here, so these stay testable.
 */

/** Firestore collection and field names. */
internal object Fs {
    const val FAMILIES = "families"
    const val CHILDREN = "children"
    const val RULES = "rules"
    const val PATH = "path"
    const val INCIDENTS = "incidents"
    const val VISITS = "visits"
    const val DEVICES = "devices"
    const val APP_USAGE = "appUsage"

    const val NAME = "name"
    const val EMAIL = "email"
    const val PHONE = "phone"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val BIRTH_DATE = "birthDate"
    const val GENDER = "gender"
    const val SAVIOR_ACTIVE = "saviorActive"
    const val PROTECTION_ON = "protectionOn"
    const val PROTECTION_SEEN_AT = "protectionSeenAt"
    const val DOMAIN = "domain"
    const val BLOCKED = "blocked"
    const val CATEGORY = "category"
    const val SOURCE = "source"
    const val CHILD_ID = "childId"
    const val CHILD_NAME = "childName"
    const val URL = "url"
    const val CONFIDENCE = "confidence"
    const val KIND = "kind"
    const val SCREENSHOT_PATH = "screenshotPath"
    const val INCIDENT_SCREENSHOTS = "incidentScreenshots"
    const val JPEG = "jpeg"
    const val SOURCE_APP = "sourceApp"
    const val SITE_WIDE = "siteWide"
    const val DECISION = "decision"
    const val DECIDED_AT = "decidedAt"
    const val TITLE = "title"
    const val ROLE = "role"
    const val RULE_KIND = "kind"
    const val APP_NAME = "appName"
    const val SOURCE_APP_NAME = "sourceAppName"
    const val PACKAGE_NAME = "packageName"
    const val DAY = "day"
    const val SECONDS = "seconds"
    const val OPENS = "opens"
    const val LAST_USED_AT = "lastUsedAt"
}

/** Where an incident's screenshot lives, relative to `families/{uid}` (stored in `screenshotPath`). */
internal fun screenshotDocPath(incidentId: String): String = "${Fs.INCIDENT_SCREENSHOTS}/$incidentId"

/** Storage content type for evidence bytes: JPEG unless they carry the PNG signature. */
internal fun imageContentType(bytes: ByteArray): String {
    val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
    return if (bytes.size >= 4 && bytes.copyOfRange(0, 4).contentEquals(png)) "image/png" else "image/jpeg"
}

// ---- Value helpers ----------------------------------------------------------------------------

/** Firestore Timestamp, java.util.Date or epoch millis to [Instant]; null for anything else. */
internal fun instantFrom(value: Any?): Instant? = when (value) {
    is Timestamp -> Instant.ofEpochSecond(value.seconds, value.nanoseconds.toLong())
    is Date -> value.toInstant()
    is Number -> Instant.ofEpochMilli(value.toLong())
    else -> null
}

internal fun Instant.toTimestamp(): Timestamp = Timestamp(epochSecond, nano)

/** Parses "yyyy-MM-dd"; null when missing or malformed. */
internal fun parseBirthDate(value: Any?): LocalDate? =
    (value as? String)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

private fun Map<String, Any?>.string(key: String): String = (this[key] as? String).orEmpty()
private fun Map<String, Any?>.stringOrNull(key: String): String? = (this[key] as? String)?.takeIf { it.isNotBlank() }
private fun Map<String, Any?>.bool(key: String): Boolean = this[key] as? Boolean ?: false

// ---- families/{uid} ---------------------------------------------------------------------------

internal fun familyFromMap(
    uid: String,
    data: Map<String, Any?>?,
    fallbackName: String?,
    fallbackEmail: String?,
): ParentAccount = ParentAccount(
    uid = uid,
    name = data?.stringOrNull(Fs.NAME) ?: fallbackName.orEmpty(),
    email = data?.stringOrNull(Fs.EMAIL) ?: fallbackEmail.orEmpty(),
    phone = data?.string(Fs.PHONE).orEmpty(),
)

internal fun familyToMap(name: String, email: String, phone: String): Map<String, Any?> = mapOf(
    Fs.NAME to name,
    Fs.EMAIL to email,
    Fs.PHONE to phone,
)

// ---- children ---------------------------------------------------------------------------------

internal fun childFromMap(id: String, data: Map<String, Any?>): Child = Child(
    id = id,
    name = data.string(Fs.NAME),
    birthDate = parseBirthDate(data[Fs.BIRTH_DATE]),
    gender = Gender.fromId(data[Fs.GENDER] as? String),
    saviorActive = data.bool(Fs.SAVIOR_ACTIVE),
    protectionOn = data.bool(Fs.PROTECTION_ON),
    protectionSeenAt = instantFrom(data[Fs.PROTECTION_SEEN_AT]),
)

internal fun childToMap(name: String, birthDate: LocalDate?, gender: Gender, saviorActive: Boolean): Map<String, Any?> =
    mapOf(
        Fs.NAME to name,
        Fs.BIRTH_DATE to birthDate?.toString(),
        Fs.GENDER to gender.id,
        Fs.SAVIOR_ACTIVE to saviorActive,
    )

// ---- rules ------------------------------------------------------------------------------------

internal fun ruleFromMap(id: String, data: Map<String, Any?>): BlockRule = BlockRule(
    domain = data.stringOrNull(Fs.DOMAIN) ?: id,
    blocked = data.bool(Fs.BLOCKED),
    category = (data[Fs.CATEGORY] as? String)?.let { ContentCategory.fromId(it) },
    source = RuleSource.fromId(data[Fs.SOURCE] as? String),
    updatedAt = instantFrom(data[Fs.UPDATED_AT]) ?: Instant.EPOCH,
    path = data.stringOrNull(Fs.PATH).orEmpty(),
    kind = RuleKind.fromId(data[Fs.RULE_KIND] as? String),
    appName = data.stringOrNull(Fs.APP_NAME),
    childId = data.stringOrNull(Fs.CHILD_ID),
)

/**
 * [domain] must already be normalized (a package name for an app rule); the document id is
 * [com.ayomancing.surfia.data.model.ruleKey] or [com.ayomancing.surfia.data.model.appRuleKey].
 */
internal fun ruleToMap(
    domain: String,
    blocked: Boolean,
    category: ContentCategory?,
    source: RuleSource,
    path: String = "",
    kind: RuleKind = RuleKind.Site,
    appName: String? = null,
    childId: String? = null,
): Map<String, Any?> =
    mapOf(
        Fs.DOMAIN to domain,
        Fs.PATH to path,
        Fs.BLOCKED to blocked,
        Fs.CATEGORY to category?.id,
        Fs.SOURCE to source.id,
        Fs.RULE_KIND to kind.id,
        Fs.APP_NAME to appName,
        Fs.CHILD_ID to childId,
    )

// ---- incidents --------------------------------------------------------------------------------

internal fun incidentFromMap(id: String, data: Map<String, Any?>): Incident = Incident(
    id = id,
    childId = data.string(Fs.CHILD_ID),
    childName = data.string(Fs.CHILD_NAME),
    url = data.string(Fs.URL),
    domain = data.string(Fs.DOMAIN),
    category = ContentCategory.fromId(data[Fs.CATEGORY] as? String),
    confidence = (data[Fs.CONFIDENCE] as? Number)?.toFloat() ?: 0f,
    kind = ContentKind.fromId(data[Fs.KIND] as? String),
    screenshotPath = data.stringOrNull(Fs.SCREENSHOT_PATH),
    sourceApp = data.stringOrNull(Fs.SOURCE_APP),
    createdAt = instantFrom(data[Fs.CREATED_AT]) ?: Instant.EPOCH,
    decision = Decision.fromId(data[Fs.DECISION] as? String),
    siteWide = data[Fs.SITE_WIDE] == true,
    sourceAppName = data.stringOrNull(Fs.SOURCE_APP_NAME),
)

/**
 * A new incident document: decision pending, no screenshot yet. The domain is normalized (taken
 * from the URL when blank). createdAt is added by the repository as a server timestamp.
 */
internal fun newIncidentToMap(incident: Incident): Map<String, Any?> = mapOf(
    Fs.CHILD_ID to incident.childId,
    Fs.CHILD_NAME to incident.childName,
    Fs.URL to incident.url,
    Fs.DOMAIN to normalizeDomain(incident.domain.ifBlank { incident.url }),
    Fs.CATEGORY to incident.category.id,
    Fs.CONFIDENCE to incident.confidence.coerceIn(0f, 1f).toDouble(),
    Fs.KIND to incident.kind.id,
    Fs.SCREENSHOT_PATH to null,
    Fs.SOURCE_APP to incident.sourceApp,
    Fs.DECISION to Decision.Pending.id,
    Fs.DECIDED_AT to null,
    Fs.SITE_WIDE to incident.siteWide,
    Fs.SOURCE_APP_NAME to incident.sourceAppName,
)

// ---- visits -----------------------------------------------------------------------------------

internal fun visitFromMap(id: String, data: Map<String, Any?>): Visit = Visit(
    id = id,
    childId = data.string(Fs.CHILD_ID),
    url = data.string(Fs.URL),
    domain = data.string(Fs.DOMAIN),
    title = data.string(Fs.TITLE),
    category = ContentCategory.fromId(data[Fs.CATEGORY] as? String),
    blocked = data.bool(Fs.BLOCKED),
    sourceApp = data.stringOrNull(Fs.SOURCE_APP),
    createdAt = instantFrom(data[Fs.CREATED_AT]) ?: Instant.EPOCH,
)

/** Visit document (id ignored). createdAt is the device time of the visit. */
internal fun visitToMap(visit: Visit): Map<String, Any?> = mapOf(
    Fs.CHILD_ID to visit.childId,
    Fs.URL to visit.url,
    Fs.DOMAIN to normalizeDomain(visit.domain.ifBlank { visit.url }),
    Fs.TITLE to visit.title,
    Fs.CATEGORY to visit.category.id,
    Fs.BLOCKED to visit.blocked,
    Fs.SOURCE_APP to visit.sourceApp,
    Fs.CREATED_AT to visit.createdAt.toTimestamp(),
)

// ---- appUsage ---------------------------------------------------------------------------------

internal fun appUsageFromMap(id: String, data: Map<String, Any?>): AppUsage? {
    val day = parseBirthDate(data[Fs.DAY]) ?: return null
    val packageName = data.stringOrNull(Fs.PACKAGE_NAME) ?: return null
    return AppUsage(
        childId = data.string(Fs.CHILD_ID),
        day = day,
        packageName = packageName,
        appName = data.stringOrNull(Fs.APP_NAME) ?: packageName,
        seconds = (data[Fs.SECONDS] as? Number)?.toLong()?.coerceAtLeast(0) ?: 0,
        opens = (data[Fs.OPENS] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0,
        lastUsedAt = instantFrom(data[Fs.LAST_USED_AT]) ?: Instant.EPOCH,
    )
}

// ---- devices ----------------------------------------------------------------------------------

/** Device document fields except updatedAt. */
internal fun deviceToMap(role: DeviceRole): Map<String, Any?> = when (role) {
    DeviceRole.Parent -> mapOf(Fs.ROLE to "parent", Fs.CHILD_ID to null)
    is DeviceRole.ChildDevice -> mapOf(Fs.ROLE to "child", Fs.CHILD_ID to role.childId)
}
