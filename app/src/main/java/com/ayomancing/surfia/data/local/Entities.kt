package com.ayomancing.surfia.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Room tables: the local copy of the signed-in family's data (see CachedFamilyRepository).
 * Enums are stored as their ids, instants as epoch milliseconds and dates as epoch days, so no
 * type converters are needed. LocalMappers.kt converts to and from the domain models.
 */

@Entity(tableName = "children")
data class ChildEntity(
    @PrimaryKey val id: String,
    val name: String,
    val birthEpochDay: Long?,
    val gender: String,
    val saviorActive: Boolean,
    /** Order in the server's list (oldest child first). */
    val position: Int,
    val protectionOn: Boolean = false,
    /** Epoch millis, or null if the device never reported. */
    val protectionSeenAt: Long? = null,
)

@Entity(tableName = "rules")
data class RuleEntity(
    /** [com.ayomancing.surfia.data.model.ruleKey]: domain, or domain plus encoded page. */
    @PrimaryKey val key: String,
    val domain: String,
    val path: String,
    val blocked: Boolean,
    val category: String?,
    val source: String,
    val updatedAt: Long,
    /** "site" or "app" ([com.ayomancing.surfia.data.model.RuleKind]). */
    val kind: String = "site",
    val appName: String? = null,
    val childId: String? = null,
)

@Entity(tableName = "incidents", indices = [Index("createdAt")])
data class IncidentEntity(
    @PrimaryKey val id: String,
    val childId: String,
    val childName: String,
    val url: String,
    val domain: String,
    val category: String,
    val confidence: Float,
    val kind: String,
    val screenshotPath: String?,
    val sourceApp: String?,
    val createdAt: Long,
    val decision: String,
    val siteWide: Boolean = false,
    val sourceAppName: String? = null,
)

@Entity(tableName = "visits", indices = [Index("createdAt"), Index("childId", "createdAt")])
data class VisitEntity(
    @PrimaryKey val id: String,
    val childId: String,
    val url: String,
    val domain: String,
    val title: String,
    val category: String,
    val blocked: Boolean,
    val sourceApp: String?,
    val createdAt: Long,
)

@Entity(tableName = "app_usage", indices = [Index("dayEpoch"), Index("childId", "dayEpoch")])
data class AppUsageEntity(
    /** [com.ayomancing.surfia.data.model.appUsageId]. */
    @PrimaryKey val id: String,
    val childId: String,
    val dayEpoch: Long,
    val packageName: String,
    val appName: String,
    val seconds: Long,
    val opens: Int,
    val lastUsedAt: Long,
)

/** One row: whose data the tables hold. A different account signing in clears them. */
@Entity(tableName = "cache_owner")
data class CacheOwnerEntity(
    @PrimaryKey val id: Int = 0,
    val uid: String,
)
