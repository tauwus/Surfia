package com.ayomancing.surfia.notifications

import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Incident
import java.time.Instant

/**
 * Picks, from successive snapshots of the incident list, the pending incidents created at or
 * after [start] that were not picked before. Each incident is returned at most once.
 * Not thread-safe; use it from one collector.
 */
internal class NewIncidentFilter(private val start: Instant) {
    private val seen = HashSet<String>()

    fun take(incidents: List<Incident>): List<Incident> = incidents.filter { incident ->
        incident.decision == Decision.Pending &&
            !incident.createdAt.isBefore(start) &&
            seen.add(incident.id)
    }
}
