package com.ayomancing.surfia.data.local

import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/**
 * Offline-first [FamilyRepository]: the app reads Room, and the server ([remote]) syncs into it.
 *
 * - **Reads** (children, rules, incidents, visits) come from the local database, so screens
 *   show the last known data at once, also without a connection, and survive a restart.
 * - **Sync**: while an account is signed in, [remote]'s live lists for children, rules and
 *   incidents are copied into Room (each snapshot replaces its table, so deletions follow).
 *   Visits are a large log, so a range is synced only while a screen is reading it.
 * - **Writes** go to [remote]; its live lists then bring the change back into Room. Nothing is
 *   written to Room directly, so the cache never disagrees with the server for long.
 * - The cache belongs to one account: signing out, or signing in as someone else, empties it.
 *
 * [scope] must outlive the screens (the app process); the sync runs in it.
 */
class CachedFamilyRepository(
    private val remote: FamilyRepository,
    private val dao: FamilyDao,
    auth: AuthRepository,
    scope: CoroutineScope,
) : FamilyRepository {

    init {
        scope.launch {
            auth.account.map { it?.uid }.distinctUntilChanged().collectLatest { uid ->
                if (dao.ownerUid() != uid.orEmpty()) dao.resetFor(uid.orEmpty())
                if (uid == null) return@collectLatest
                // Cancelled together when the account changes (collectLatest).
                coroutineScope {
                    launch { remote.children().collect { list -> dao.replaceChildren(list.mapIndexed { i, c -> c.toEntity(i) }) } }
                    launch { remote.rules().collect { list -> dao.replaceRules(list.map(BlockRule::toEntity)) } }
                    launch { remote.incidents().collect { list -> dao.replaceIncidents(list.map(Incident::toEntity)) } }
                }
            }
        }
    }

    // ---- Reads: Room ---------------------------------------------------------------------------

    override fun children(): Flow<List<Child>> = dao.children().map { rows -> rows.map(ChildEntity::toChild) }

    override fun rules(): Flow<List<BlockRule>> = dao.rules().map { rows -> rows.map(RuleEntity::toRule) }

    override fun incidents(): Flow<List<Incident>> = dao.incidents().map { rows -> rows.map(IncidentEntity::toIncident) }

    override fun incident(id: String): Flow<Incident?> = dao.incident(id).map { it?.toIncident() }

    /** Local rows of the range, kept fresh from the server for as long as the flow is collected. */
    override fun visits(childId: String?, since: Instant): Flow<List<Visit>> = channelFlow {
        launch { remote.visits(childId, since).collect { list -> dao.upsertVisits(list.map(Visit::toEntity)) } }
        dao.visits(childId, since.toEpochMilli()).collect { rows -> send(rows.map(VisitEntity::toVisit)) }
    }

    /** Like [visits]: the range is kept fresh from the server while the flow is collected. */
    override fun appUsage(childId: String?, since: LocalDate): Flow<List<AppUsage>> = channelFlow {
        launch { remote.appUsage(childId, since).collect { list -> dao.upsertAppUsage(list.map(AppUsage::toEntity)) } }
        dao.appUsage(childId, since.toEpochDay()).collect { rows -> send(rows.map(AppUsageEntity::toAppUsage)) }
    }

    // ---- Writes: the server; the sync above mirrors the result ----------------------------------

    override suspend fun addChild(name: String, birthDate: LocalDate?, gender: Gender): Result<Child> =
        remote.addChild(name, birthDate, gender)

    override suspend fun updateChild(child: Child): Result<Unit> = remote.updateChild(child)

    override suspend fun setSaviorActive(childId: String, active: Boolean): Result<Unit> =
        remote.setSaviorActive(childId, active)

    override suspend fun reportProtection(childId: String, running: Boolean): Result<Unit> =
        remote.reportProtection(childId, running)

    override suspend fun setRule(
        domain: String,
        blocked: Boolean,
        category: ContentCategory?,
        source: RuleSource,
        path: String,
        childId: String?,
    ): Result<Unit> = remote.setRule(domain, blocked, category, source, path, childId)

    override suspend fun deleteRule(domain: String, path: String, childId: String?): Result<Unit> =
        remote.deleteRule(domain, path, childId)

    override suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean, childId: String?): Result<Unit> =
        remote.setAppBlocked(packageName, appName, blocked, childId)

    override suspend fun addAppUsage(
        childId: String,
        packageName: String,
        appName: String,
        day: LocalDate,
        seconds: Long,
        opened: Boolean,
        at: Instant,
    ): Result<Unit> = remote.addAppUsage(childId, packageName, appName, day, seconds, opened, at)

    override suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String> =
        remote.reportIncident(incident, screenshot)

    override suspend fun decide(incidentId: String, decision: Decision): Result<Unit> = remote.decide(incidentId, decision)

    override suspend fun screenshot(incidentId: String): ByteArray? = remote.screenshot(incidentId)

    override suspend fun logVisit(visit: Visit): Result<Unit> = remote.logVisit(visit)

    override suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit> = remote.registerDevice(token, role)
}
