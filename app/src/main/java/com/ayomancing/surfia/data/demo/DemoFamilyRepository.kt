package com.ayomancing.surfia.data.demo

import com.ayomancing.surfia.data.model.isAlwaysAllowedApp
import com.ayomancing.surfia.data.AuthRepository
import com.ayomancing.surfia.data.FamilyRepository
import com.ayomancing.surfia.data.firebase.AuthMessages
import com.ayomancing.surfia.data.model.AppUsage
import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.RuleKind
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.appRuleKey
import com.ayomancing.surfia.data.model.appUsageId
import com.ayomancing.surfia.data.model.decisionTarget
import com.ayomancing.surfia.data.model.ruleKey
import com.ayomancing.surfia.data.model.sourceLabel
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory [FamilyRepository] seeded with [DemoSampleData], for running without Firebase. Data
 * lives as long as the process. Flows are empty while [auth] is signed out.
 */
class DemoFamilyRepository(
    private val auth: AuthRepository,
    now: Instant = Instant.now(),
    zone: ZoneId = ZoneId.systemDefault(),
    private val clock: () -> Instant = Instant::now,
) : FamilyRepository {

    private val children = MutableStateFlow(DemoSampleData.children())
    private val rules = MutableStateFlow(DemoSampleData.rules(now))
    private val incidents = MutableStateFlow(DemoSampleData.incidents(now))
    private val visits = MutableStateFlow(DemoSampleData.visits(now, zone))
    private val appUsage = MutableStateFlow(DemoSampleData.appUsage(now, zone))
    private val devices = ConcurrentHashMap<String, DeviceRole>()

    /** Evidence screenshots by incident id, served by [screenshot]. */
    private val screenshots = ConcurrentHashMap<String, ByteArray>()

    private fun <T> whenSignedIn(source: Flow<List<T>>): Flow<List<T>> =
        combine(auth.account, source) { account, items -> if (account == null) emptyList() else items }

    // ---- Children ------------------------------------------------------------------------------

    override fun children(): Flow<List<Child>> = whenSignedIn(children)

    override suspend fun addChild(name: String, birthDate: LocalDate?, gender: Gender): Result<Child> = write {
        val child = Child(newId("child"), name.trim(), birthDate, gender, saviorActive = false)
        children.update { it + child }
        child
    }

    override suspend fun updateChild(child: Child): Result<Unit> = write {
        requireNotNull(children.value.find { it.id == child.id }) { "Child ${child.id} not found" }
        children.update { list -> list.map { if (it.id == child.id) child.copy(name = child.name.trim()) else it } }
    }

    override suspend fun setSaviorActive(childId: String, active: Boolean): Result<Unit> = write {
        requireNotNull(children.value.find { it.id == childId }) { "Child $childId not found" }
        children.update { list -> list.map { if (it.id == childId) it.copy(saviorActive = active) else it } }
    }

    override suspend fun reportProtection(childId: String, running: Boolean): Result<Unit> = write {
        requireNotNull(children.value.find { it.id == childId }) { "Child $childId not found" }
        children.update { list ->
            list.map { if (it.id == childId) it.copy(protectionOn = running, protectionSeenAt = clock()) else it }
        }
    }

    // ---- Rules ---------------------------------------------------------------------------------

    override fun rules(): Flow<List<BlockRule>> = whenSignedIn(rules)

    override suspend fun setRule(
        domain: String,
        blocked: Boolean,
        category: ContentCategory?,
        source: RuleSource,
        path: String,
        childId: String?,
    ): Result<Unit> =
        write { putRule(requireDomain(domain), blocked, category, source, path, childId) }

    override suspend fun deleteRule(domain: String, path: String, childId: String?): Result<Unit> = write {
        val key = requireDomain(domain)
        rules.update { list -> list.filterNot { it.key == ruleKey(key, path, childId) } }
    }

    override suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean, childId: String?): Result<Unit> = write {
        require(packageName.isNotBlank()) { "Empty package name" }
        require(!blocked || !isAlwaysAllowedApp(packageName)) { "$appName tidak bisa diblokir." }
        val key = appRuleKey(packageName, childId)
        rules.update { list ->
            val others = list.filterNot { it.key == key }
            if (!blocked) {
                others
            } else {
                listOf(BlockRule(packageName, true, null, RuleSource.Parent, clock(), kind = RuleKind.App, appName = appName, childId = childId)) + others
            }
        }
    }

    private fun putRule(domain: String, blocked: Boolean, category: ContentCategory?, source: RuleSource, path: String = "", childId: String? = null) {
        val rule = BlockRule(domain, blocked, category, source, clock(), path, childId = childId)
        rules.update { list -> listOf(rule) + list.filterNot { it.key == rule.key } }
    }

    // ---- Incidents -----------------------------------------------------------------------------

    override fun incidents(): Flow<List<Incident>> = whenSignedIn(incidents)

    override fun incident(id: String): Flow<Incident?> =
        combine(auth.account, incidents) { account, list -> if (account == null) null else list.find { it.id == id } }

    override suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String> = write {
        val id = newId("incident")
        val bytes = screenshot?.takeIf { it.isNotEmpty() }
        if (bytes != null) screenshots[id] = bytes.copyOf()
        val saved = incident.copy(
            id = id,
            domain = normalizeDomain(incident.domain.ifBlank { incident.url }),
            confidence = incident.confidence.coerceIn(0f, 1f),
            screenshotPath = if (bytes != null) "demo/incidents/$id.jpg" else null,
            createdAt = clock(),
            decision = Decision.Pending,
        )
        incidents.update { list -> (listOf(saved) + list).sortedByDescending { it.createdAt } }
        id
    }

    override suspend fun decide(incidentId: String, decision: Decision): Result<Unit> = write {
        val incident = requireNotNull(incidents.value.find { it.id == incidentId }) { "Incident $incidentId not found" }
        incidents.update { list -> list.map { if (it.id == incidentId) it.copy(decision = decision) else it } }
        val target = incident.decisionTarget()
        val childId = incident.childId.takeIf { it.isNotBlank() }
        if (decision != Decision.Pending && target != null) {
            putRule(target.first, blocked = decision == Decision.Blocked, category = incident.category, source = RuleSource.Parent, path = target.second, childId = childId)
        } else if (decision == Decision.Blocked && target == null) {
            val pkg = (incident.sourceApp ?: incident.domain.takeIf { '.' in it })?.takeIf { !isAlwaysAllowedApp(it) }
            if (pkg != null) {
                val key = appRuleKey(pkg, childId)
                rules.update { list ->
                    val others = list.filterNot { it.key == key }
                    listOf(BlockRule(pkg, true, null, RuleSource.Parent, clock(), kind = RuleKind.App, appName = incident.sourceLabel, childId = childId)) + others
                }
            }
        }
    }

    override suspend fun screenshot(incidentId: String): ByteArray? = screenshots[incidentId]?.copyOf()

    // ---- Visits --------------------------------------------------------------------------------

    override fun visits(childId: String?, since: Instant): Flow<List<Visit>> =
        combine(auth.account, visits) { account, list ->
            if (account == null) {
                emptyList()
            } else {
                list.filter { !it.createdAt.isBefore(since) && (childId == null || it.childId == childId) }
            }
        }

    override suspend fun logVisit(visit: Visit): Result<Unit> = write {
        val saved = visit.copy(id = newId("visit"), domain = normalizeDomain(visit.domain.ifBlank { visit.url }))
        visits.update { list -> (listOf(saved) + list).sortedByDescending { it.createdAt } }
    }

    // ---- App usage -----------------------------------------------------------------------------

    override fun appUsage(childId: String?, since: LocalDate): Flow<List<AppUsage>> =
        combine(auth.account, appUsage) { account, list ->
            if (account == null) {
                emptyList()
            } else {
                list.filter { !it.day.isBefore(since) && (childId == null || it.childId == childId) }
                    .sortedWith(compareByDescending<AppUsage> { it.day }.thenByDescending { it.seconds })
            }
        }

    override suspend fun addAppUsage(
        childId: String,
        packageName: String,
        appName: String,
        day: LocalDate,
        seconds: Long,
        opened: Boolean,
        at: Instant,
    ): Result<Unit> = write {
        val id = appUsageId(childId, day, packageName)
        appUsage.update { list ->
            val old = list.find { it.id == id }
            val updated = AppUsage(
                childId = childId,
                day = day,
                packageName = packageName,
                appName = appName,
                seconds = (old?.seconds ?: 0) + seconds.coerceAtLeast(0),
                opens = (old?.opens ?: 0) + if (opened) 1 else 0,
                lastUsedAt = at,
            )
            listOf(updated) + list.filterNot { it.id == id }
        }
    }

    // ---- Devices -------------------------------------------------------------------------------

    override suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit> = write {
        require(token.isNotBlank()) { "Empty FCM token" }
        devices[token] = role
    }

    // ---- Helpers -------------------------------------------------------------------------------

    private inline fun <T> write(block: () -> T): Result<T> {
        if (auth.account.value == null) return Result.failure(IllegalStateException(AuthMessages.NOT_SIGNED_IN))
        return try {
            Result.success(block())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun requireDomain(domain: String): String =
        normalizeDomain(domain).also { require(it.isNotEmpty()) { "Invalid domain: $domain" } }

    private fun newId(prefix: String) = "demo-$prefix-${UUID.randomUUID()}"
}
