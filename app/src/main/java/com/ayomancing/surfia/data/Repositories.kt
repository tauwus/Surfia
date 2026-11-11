package com.ayomancing.surfia.data

import com.ayomancing.surfia.data.model.BlockRule
import com.ayomancing.surfia.data.model.Child
import com.ayomancing.surfia.data.model.ContentCategory
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.data.model.Incident
import com.ayomancing.surfia.data.model.ParentAccount
import com.ayomancing.surfia.data.model.RuleSource
import com.ayomancing.surfia.data.model.Visit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate

/*
 * Data-layer contracts. Firebase implementations live in data/firebase, in-memory demo ones in
 * data/demo (used when app/google-services.json is missing). Everything suspends or streams;
 * nothing blocks the main thread.
 */

/** Sign-in with email and password (Firebase Auth). */
interface AuthRepository {
    /** The signed-in parent account, or null. Emits on sign-in/out. */
    val account: StateFlow<ParentAccount?>

    suspend fun register(name: String, email: String, password: String): Result<ParentAccount>
    suspend fun login(email: String, password: String): Result<ParentAccount>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun updateProfile(name: String, phone: String): Result<Unit>
    fun logout()

    /** Whether the signed-in account's email is verified; refreshes from the server. False when signed out. */
    suspend fun isEmailVerified(): Boolean

    /**
     * Emails Firebase's verification link to the signed-in account (free on the Spark plan) and
     * returns the address it went to. The user taps the link; [isEmailVerified] then turns true.
     */
    suspend fun sendEmailVerification(): Result<String>
}

/**
 * Everything stored for the signed-in family. All flows are empty when signed out and follow
 * the account when it changes.
 */
interface FamilyRepository {
    fun children(): Flow<List<Child>>
    suspend fun addChild(name: String, birthDate: LocalDate?, gender: Gender): Result<Child>
    suspend fun updateChild(child: Child): Result<Unit>
    suspend fun setSaviorActive(childId: String, active: Boolean): Result<Unit>

    /** Whitelist + blacklist, newest first. */
    fun rules(): Flow<List<BlockRule>>

    /** Creates or replaces the rule for [domain] (normalized by the implementation). */
    suspend fun setRule(domain: String, blocked: Boolean, category: ContentCategory?, source: RuleSource): Result<Unit>
    suspend fun deleteRule(domain: String): Result<Unit>

    /** Newest first. */
    fun incidents(): Flow<List<Incident>>
    fun incident(id: String): Flow<Incident?>

    /**
     * Saves an incident (id and decision are ignored: a new id, Pending) with the optional JPEG
     * evidence screenshot, then asks the backend to push it to the parent devices.
     */
    suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String>

    /** Parent decision: also writes the domain rule (Blocked → blacklist, Allowed → whitelist). */
    suspend fun decide(incidentId: String, decision: Decision): Result<Unit>

    /** The evidence screenshot (JPEG bytes) of an incident, or null when there is none. */
    suspend fun screenshot(incidentId: String): ByteArray?

    /** Visits since [since], for one child or all ([childId] null), newest first. */
    fun visits(childId: String?, since: Instant): Flow<List<Visit>>
    suspend fun logVisit(visit: Visit): Result<Unit>

    /** Stores this device's FCM token with its role, so the right devices get notified. */
    suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit>
}

/** This device's chosen role, kept across restarts (SharedPreferences). */
interface DeviceSession {
    val role: StateFlow<DeviceRole?>
    fun setRole(role: DeviceRole?)
}
