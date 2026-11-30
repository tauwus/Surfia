package com.ayomancing.surfia.data.firebase

import com.ayomancing.surfia.data.model.isAlwaysAllowedApp
import android.util.Log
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
import com.ayomancing.surfia.data.model.RuleKind
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.appRuleKey
import com.ayomancing.surfia.data.model.appUsageId
import com.ayomancing.surfia.data.model.decisionTarget
import com.ayomancing.surfia.data.model.ruleKey
import com.ayomancing.surfia.data.model.sourceLabel
import com.ayomancing.surfia.data.model.Visit
import com.ayomancing.surfia.data.model.normalizeDomain
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.ayomancing.surfia.data.remote.SurfiaApi
import com.google.firebase.firestore.Blob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate

/**
 * The family's data in Firestore under `families/{uid}` (schema in docs/ARCHITECTURE.md),
 * including incident screenshots (small JPEGs in `incidentScreenshots/{id}`, since Storage needs
 * the paid plan). Every flow follows [auth]: empty while signed out, and it
 * re-subscribes when the account changes. Write functions return [Result] and never throw.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreFamilyRepository(
    private val auth: AuthRepository,
    private val firestore: FirebaseFirestore,
    /** The Surfia Worker, which pushes new incidents to the parent devices; null = no push. */
    private val api: SurfiaApi?,
    /** Shrinks screenshots under Firestore's 1 MiB document limit. */
    private val shrinkScreenshot: (ByteArray) -> ByteArray? = ScreenshotShrinker::shrink,
) : FamilyRepository {

    private val uids: Flow<String?> = auth.account.map { it?.uid }.distinctUntilChanged()

    private fun family(uid: String): DocumentReference = firestore.collection(Fs.FAMILIES).document(uid)
    private fun children(uid: String): CollectionReference = family(uid).collection(Fs.CHILDREN)
    private fun rules(uid: String): CollectionReference = family(uid).collection(Fs.RULES)
    private fun incidents(uid: String): CollectionReference = family(uid).collection(Fs.INCIDENTS)
    private fun visits(uid: String): CollectionReference = family(uid).collection(Fs.VISITS)
    private fun devices(uid: String): CollectionReference = family(uid).collection(Fs.DEVICES)
    private fun screenshots(uid: String): CollectionReference = family(uid).collection(Fs.INCIDENT_SCREENSHOTS)
    private fun appUsage(uid: String): CollectionReference = family(uid).collection(Fs.APP_USAGE)

    // ---- Children ------------------------------------------------------------------------------

    override fun children(): Flow<List<Child>> = listFlow(
        query = { uid -> children(uid).orderBy(Fs.CREATED_AT) },
        mapper = { id, data -> childFromMap(id, data) },
    )

    override suspend fun addChild(name: String, birthDate: LocalDate?, gender: Gender): Result<Child> = write { uid ->
        val ref = children(uid).document()
        ref.set(childToMap(name.trim(), birthDate, gender, saviorActive = false) + (Fs.CREATED_AT to FieldValue.serverTimestamp()))
            .await()
        Child(id = ref.id, name = name.trim(), birthDate = birthDate, gender = gender, saviorActive = false)
    }

    override suspend fun updateChild(child: Child): Result<Unit> = write { uid ->
        children(uid).document(child.id)
            .set(childToMap(child.name.trim(), child.birthDate, child.gender, child.saviorActive), SetOptions.merge())
            .await()
        Unit
    }

    override suspend fun setSaviorActive(childId: String, active: Boolean): Result<Unit> = write { uid ->
        children(uid).document(childId).update(Fs.SAVIOR_ACTIVE, active).await()
        Unit
    }

    override suspend fun reportProtection(childId: String, running: Boolean): Result<Unit> = write { uid ->
        children(uid).document(childId)
            .update(mapOf(Fs.PROTECTION_ON to running, Fs.PROTECTION_SEEN_AT to FieldValue.serverTimestamp()))
            .await()
        Unit
    }

    // ---- Rules ---------------------------------------------------------------------------------

    override fun rules(): Flow<List<BlockRule>> = listFlow(
        query = { uid -> rules(uid).orderBy(Fs.UPDATED_AT, Query.Direction.DESCENDING) },
        mapper = { id, data -> ruleFromMap(id, data) },
    )

    override suspend fun setRule(
        domain: String,
        blocked: Boolean,
        category: ContentCategory?,
        source: RuleSource,
        path: String,
        childId: String?,
    ): Result<Unit> =
        write { uid ->
            val host = requireDomain(domain)
            rules(uid).document(ruleKey(host, path, childId))
                .set(ruleToMap(host, blocked, category, source, path, childId = childId) + updatedNow())
                .await()
            Unit
        }

    override suspend fun deleteRule(domain: String, path: String, childId: String?): Result<Unit> = write { uid ->
        rules(uid).document(ruleKey(requireDomain(domain), path, childId)).delete().await()
        Unit
    }

    override suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean, childId: String?): Result<Unit> = write { uid ->
        require(packageName.isNotBlank()) { "Empty package name" }
        require(!blocked || !isAlwaysAllowedApp(packageName)) { "$appName tidak bisa diblokir." }
        val doc = rules(uid).document(appRuleKey(packageName, childId))
        if (blocked) {
            val rule = ruleToMap(packageName, true, null, RuleSource.Parent, kind = RuleKind.App, appName = appName, childId = childId)
            doc.set(rule + updatedNow()).await()
        } else {
            doc.delete().await()
        }
        Unit
    }

    // ---- Incidents -----------------------------------------------------------------------------

    override fun incidents(): Flow<List<Incident>> = listFlow(
        query = { uid -> incidents(uid).orderBy(Fs.CREATED_AT, Query.Direction.DESCENDING).limit(INCIDENT_LIMIT) },
        mapper = { id, data -> incidentFromMap(id, data) },
    )

    override fun incident(id: String): Flow<Incident?> = uids.flatMapLatest { uid ->
        if (uid == null) {
            flowOf(null)
        } else {
            incidents(uid).document(id).listen().map { snapshot ->
                snapshot.estimatedData()?.let { incidentFromMap(snapshot.id, it) }
            }
        }
    }.flowOn(Dispatchers.Default)

    override suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String> = write { uid ->
        val ref = incidents(uid).document()
        ref.set(newIncidentToMap(incident) + (Fs.CREATED_AT to FieldValue.serverTimestamp())).await()
        val small = screenshot?.takeIf { it.isNotEmpty() }?.let(shrinkScreenshot)
        if (small != null) {
            try {
                screenshots(uid).document(ref.id)
                    .set(mapOf(Fs.JPEG to Blob.fromBytes(small), Fs.CREATED_AT to FieldValue.serverTimestamp()))
                    .await()
                ref.update(Fs.SCREENSHOT_PATH, screenshotDocPath(ref.id)).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The incident itself is saved; only the evidence is missing.
                Log.w(TAG, "Screenshot save failed for incident ${ref.id}", e)
            }
        }
        // After the screenshot, so the parent opens the push with the evidence already there.
        // Best effort: the incident stays in Notifikasi even when the push fails.
        try {
            api?.post("/v1/incidents/${ref.id}/notify")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Push request failed for incident ${ref.id}", e)
        }
        ref.id
    }

    override suspend fun decide(incidentId: String, decision: Decision): Result<Unit> = write { uid ->
        val incidentRef = incidents(uid).document(incidentId)
        val data = incidentRef.get().await().estimatedData() ?: error("Incident $incidentId not found")
        val incident = incidentFromMap(incidentId, data)
        val batch = firestore.batch()
        batch.update(
            incidentRef,
            mapOf(Fs.DECISION to decision.id, Fs.DECIDED_AT to FieldValue.serverTimestamp()),
        )
        val target = incident.decisionTarget()
        val childId = incident.childId.takeIf { it.isNotBlank() }
        if (decision != Decision.Pending && target != null) {
            val (domain, path) = target
            val rule = ruleToMap(
                domain = domain,
                blocked = decision == Decision.Blocked,
                category = incident.category,
                source = RuleSource.Parent,
                path = path,
                childId = childId,
            )
            batch.set(rules(uid).document(ruleKey(domain, path, childId)), rule + updatedNow())
        } else if (decision == Decision.Blocked && target == null) {
            val pkg = (incident.sourceApp ?: incident.domain.takeIf { '.' in it })?.takeIf { !isAlwaysAllowedApp(it) }
            if (pkg != null) {
                val rule = ruleToMap(
                    domain = pkg,
                    blocked = true,
                    category = null,
                    source = RuleSource.Parent,
                    kind = RuleKind.App,
                    appName = incident.sourceLabel,
                    childId = childId,
                )
                batch.set(rules(uid).document(appRuleKey(pkg, childId)), rule + updatedNow())
            }
        }
        batch.commit().await()
        Unit
    }

    override suspend fun screenshot(incidentId: String): ByteArray? {
        val uid = auth.account.value?.uid ?: return null
        return try {
            screenshots(uid).document(incidentId).get().await().getBlob(Fs.JPEG)?.toBytes()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No screenshot for $incidentId", e)
            null
        }
    }

    // ---- Visits --------------------------------------------------------------------------------

    override fun visits(childId: String?, since: Instant): Flow<List<Visit>> = listFlow(
        query = { uid ->
            // childId + createdAt needs a composite index (childId ASC, createdAt DESC).
            var query: Query = visits(uid).whereGreaterThanOrEqualTo(Fs.CREATED_AT, since.toTimestamp())
            if (childId != null) query = query.whereEqualTo(Fs.CHILD_ID, childId)
            query.orderBy(Fs.CREATED_AT, Query.Direction.DESCENDING).limit(VISIT_LIMIT)
        },
        mapper = { id, data -> visitFromMap(id, data) },
    )

    override suspend fun logVisit(visit: Visit): Result<Unit> = write { uid ->
        visits(uid).add(visitToMap(visit)).await()
        Unit
    }

    // ---- App usage -----------------------------------------------------------------------------

    /**
     * Queried by day only (an automatic single-field index) and filtered by child here, so no
     * composite index is needed; a family has a few dozen app-days a week.
     */
    override fun appUsage(childId: String?, since: LocalDate): Flow<List<AppUsage>> = listFlow(
        query = { uid ->
            appUsage(uid).whereGreaterThanOrEqualTo(Fs.DAY, since.toString())
                .orderBy(Fs.DAY, Query.Direction.DESCENDING)
                .limit(APP_USAGE_LIMIT)
        },
        mapper = { id, data -> appUsageFromMap(id, data) },
    ).map { list -> list.filterNotNull().filter { childId == null || it.childId == childId } }

    override suspend fun addAppUsage(
        childId: String,
        packageName: String,
        appName: String,
        day: LocalDate,
        seconds: Long,
        opened: Boolean,
        at: Instant,
    ): Result<Unit> = write { uid ->
        // Increments, so writes from the same day add up (also when queued offline).
        val fields = mapOf(
            Fs.CHILD_ID to childId,
            Fs.DAY to day.toString(),
            Fs.PACKAGE_NAME to packageName,
            Fs.APP_NAME to appName,
            Fs.SECONDS to FieldValue.increment(seconds.coerceAtLeast(0)),
            Fs.OPENS to FieldValue.increment(if (opened) 1L else 0L),
            Fs.LAST_USED_AT to at.toTimestamp(),
        )
        appUsage(uid).document(appUsageId(childId, day, packageName)).set(fields, SetOptions.merge()).await()
        Unit
    }

    // ---- Devices -------------------------------------------------------------------------------

    override suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit> = write { uid ->
        require(token.isNotBlank()) { "Empty FCM token" }
        devices(uid).document(token).set(deviceToMap(role) + updatedNow()).await()
        Unit
    }

    // ---- Helpers -------------------------------------------------------------------------------

    /** Live list of [query]'s documents for the signed-in family; empty while signed out. */
    private fun <T> listFlow(
        query: (uid: String) -> Query,
        mapper: (id: String, data: Map<String, Any?>) -> T,
    ): Flow<List<T>> = uids.flatMapLatest { uid ->
        if (uid == null) {
            flowOf(emptyList<T>())
        } else {
            query(uid).listen().map { snapshot ->
                snapshot.documents.mapNotNull { doc -> doc.estimatedData()?.let { mapper(doc.id, it) } }
            }
        }
    }.flowOn(Dispatchers.Default)

    /** Runs [block] with the signed-in uid; any failure (or no account) becomes a failed [Result]. */
    private suspend fun <T> write(block: suspend (uid: String) -> T): Result<T> {
        val uid = auth.account.value?.uid ?: return Result.failure(IllegalStateException(AuthMessages.NOT_SIGNED_IN))
        return try {
            Result.success(block(uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Firestore write failed", e)
            Result.failure(e)
        }
    }

    private fun requireDomain(domain: String): String =
        normalizeDomain(domain).also { require(it.isNotEmpty()) { "Invalid domain: $domain" } }

    private fun updatedNow(): Pair<String, Any> = Fs.UPDATED_AT to FieldValue.serverTimestamp()

    private companion object {
        const val TAG = "FirestoreFamilyRepo"
        const val INCIDENT_LIMIT = 300L
        const val VISIT_LIMIT = 2000L
        const val APP_USAGE_LIMIT = 2000L
    }
}

/** Pending server timestamps read as the local estimate instead of null. */
private fun DocumentSnapshot.estimatedData(): Map<String, Any?>? =
    getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

private fun Query.listen(): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        if (error != null) {
            // E.g. permission denied right after sign-out; keep the last value.
            Log.w("FirestoreFamilyRepo", "Query listener failed", error)
            return@addSnapshotListener
        }
        if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}

private fun DocumentReference.listen(): Flow<DocumentSnapshot> = callbackFlow {
    val registration = addSnapshotListener { snapshot, error ->
        if (error != null) {
            Log.w("FirestoreFamilyRepo", "Document listener failed", error)
            return@addSnapshotListener
        }
        if (snapshot != null) trySend(snapshot)
    }
    awaitClose { registration.remove() }
}
