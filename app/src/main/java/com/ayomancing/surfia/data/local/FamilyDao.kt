package com.ayomancing.surfia.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Reads and writes of the local family cache. Every list is a [Flow], so screens update as soon
 * as a sync or a local change lands. The `replace…` functions swap a whole table in one
 * transaction, which is how a server snapshot (including deletions) is applied.
 */
@Dao
interface FamilyDao {

    // ---- Children ------------------------------------------------------------------------------

    @Query("SELECT * FROM children ORDER BY position")
    fun children(): Flow<List<ChildEntity>>

    @Upsert
    suspend fun upsertChildren(children: List<ChildEntity>)

    @Query("DELETE FROM children")
    suspend fun clearChildren()

    @Transaction
    suspend fun replaceChildren(children: List<ChildEntity>) {
        clearChildren()
        upsertChildren(children)
    }

    // ---- Rules ---------------------------------------------------------------------------------

    @Query("SELECT * FROM rules ORDER BY updatedAt DESC")
    fun rules(): Flow<List<RuleEntity>>

    @Upsert
    suspend fun upsertRules(rules: List<RuleEntity>)

    @Query("DELETE FROM rules")
    suspend fun clearRules()

    @Transaction
    suspend fun replaceRules(rules: List<RuleEntity>) {
        clearRules()
        upsertRules(rules)
    }

    // ---- Incidents -----------------------------------------------------------------------------

    @Query("SELECT * FROM incidents ORDER BY createdAt DESC")
    fun incidents(): Flow<List<IncidentEntity>>

    @Query("SELECT * FROM incidents WHERE id = :id")
    fun incident(id: String): Flow<IncidentEntity?>

    @Upsert
    suspend fun upsertIncidents(incidents: List<IncidentEntity>)

    @Query("DELETE FROM incidents")
    suspend fun clearIncidents()

    @Transaction
    suspend fun replaceIncidents(incidents: List<IncidentEntity>) {
        clearIncidents()
        upsertIncidents(incidents)
    }

    // ---- Visits (append-only log: rows are added, never replaced as a whole) --------------------

    @Query(
        "SELECT * FROM visits WHERE createdAt >= :since AND (:childId IS NULL OR childId = :childId) " +
            "ORDER BY createdAt DESC",
    )
    fun visits(childId: String?, since: Long): Flow<List<VisitEntity>>

    @Upsert
    suspend fun upsertVisits(visits: List<VisitEntity>)

    @Query("DELETE FROM visits")
    suspend fun clearVisits()

    // ---- App usage (per child, day and app; synced while a screen reads it) ---------------------

    @Query(
        "SELECT * FROM app_usage WHERE dayEpoch >= :sinceDay AND (:childId IS NULL OR childId = :childId) " +
            "ORDER BY dayEpoch DESC, seconds DESC",
    )
    fun appUsage(childId: String?, sinceDay: Long): Flow<List<AppUsageEntity>>

    @Upsert
    suspend fun upsertAppUsage(rows: List<AppUsageEntity>)

    @Query("DELETE FROM app_usage")
    suspend fun clearAppUsage()

    // ---- Owner ---------------------------------------------------------------------------------

    @Query("SELECT uid FROM cache_owner WHERE id = 0")
    suspend fun ownerUid(): String?

    @Upsert
    suspend fun setOwner(owner: CacheOwnerEntity)

    /** Empties every table and records [uid] ("" = nobody) as the owner of what comes next. */
    @Transaction
    suspend fun resetFor(uid: String) {
        clearChildren()
        clearRules()
        clearIncidents()
        clearVisits()
        clearAppUsage()
        setOwner(CacheOwnerEntity(uid = uid))
    }
}
