package com.ayomancing.surfia.data.local

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [FamilyDao] for unit tests; the `replace…` and `resetFor` defaults run as written. */
class FakeFamilyDao : FamilyDao {
    val childRows = MutableStateFlow<List<ChildEntity>>(emptyList())
    val ruleRows = MutableStateFlow<List<RuleEntity>>(emptyList())
    val incidentRows = MutableStateFlow<List<IncidentEntity>>(emptyList())
    val visitRows = MutableStateFlow<List<VisitEntity>>(emptyList())
    val appUsageRows = MutableStateFlow<List<AppUsageEntity>>(emptyList())
    var owner: String? = null

    override fun children(): Flow<List<ChildEntity>> = childRows.map { rows -> rows.sortedBy { it.position } }
    override suspend fun upsertChildren(children: List<ChildEntity>) {
        childRows.value = childRows.value.filterNot { old -> children.any { it.id == old.id } } + children
    }
    override suspend fun clearChildren() {
        childRows.value = emptyList()
    }

    override fun rules(): Flow<List<RuleEntity>> = ruleRows.map { rows -> rows.sortedByDescending { it.updatedAt } }
    override suspend fun upsertRules(rules: List<RuleEntity>) {
        ruleRows.value = ruleRows.value.filterNot { old -> rules.any { it.key == old.key } } + rules
    }
    override suspend fun clearRules() {
        ruleRows.value = emptyList()
    }

    override fun incidents(): Flow<List<IncidentEntity>> = incidentRows.map { rows -> rows.sortedByDescending { it.createdAt } }
    override fun incident(id: String): Flow<IncidentEntity?> = incidentRows.map { rows -> rows.firstOrNull { it.id == id } }
    override suspend fun upsertIncidents(incidents: List<IncidentEntity>) {
        incidentRows.value = incidentRows.value.filterNot { old -> incidents.any { it.id == old.id } } + incidents
    }
    override suspend fun clearIncidents() {
        incidentRows.value = emptyList()
    }

    override fun visits(childId: String?, since: Long): Flow<List<VisitEntity>> = visitRows.map { rows ->
        rows.filter { it.createdAt >= since && (childId == null || it.childId == childId) }.sortedByDescending { it.createdAt }
    }
    override suspend fun upsertVisits(visits: List<VisitEntity>) {
        visitRows.value = visitRows.value.filterNot { old -> visits.any { it.id == old.id } } + visits
    }
    override suspend fun clearVisits() {
        visitRows.value = emptyList()
    }

    override fun appUsage(childId: String?, sinceDay: Long): Flow<List<AppUsageEntity>> = appUsageRows.map { rows ->
        rows.filter { it.dayEpoch >= sinceDay && (childId == null || it.childId == childId) }
            .sortedWith(compareByDescending<AppUsageEntity> { it.dayEpoch }.thenByDescending { it.seconds })
    }
    override suspend fun upsertAppUsage(rows: List<AppUsageEntity>) {
        appUsageRows.value = appUsageRows.value.filterNot { old -> rows.any { it.id == old.id } } + rows
    }
    override suspend fun clearAppUsage() {
        appUsageRows.value = emptyList()
    }

    override suspend fun ownerUid(): String? = owner
    override suspend fun setOwner(owner: CacheOwnerEntity) {
        this.owner = owner.uid
    }
}
