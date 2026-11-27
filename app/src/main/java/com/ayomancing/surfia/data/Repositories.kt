package com.ayomancing.surfia.data

import com.ayomancing.surfia.data.model.AppUsage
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
import kotlinx.coroutines.flow.SharedFlow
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
    /** Emails a link for choosing a new password. The link opens the app's Atur Ulang Kata Sandi screen. */
    suspend fun sendPasswordReset(email: String): Result<Unit>

    /** Checks the code of a password-reset link and returns the account's email it belongs to. */
    suspend fun verifyPasswordResetCode(oobCode: String): Result<String>

    /** Sets [newPassword] with the code of a password-reset link. Does not sign in. */
    suspend fun confirmPasswordReset(oobCode: String, newPassword: String): Result<Unit>

    suspend fun updateProfile(name: String, phone: String): Result<Unit>

    /**
     * Checks the signed-in parent's password without signing out (e.g. before Savior can be
     * switched off on a child's device, which is signed in with the parent's account).
     */
    suspend fun confirmPassword(password: String): Result<Unit>
    fun logout()

    /** Whether the signed-in account's email is verified; refreshes from the server. False when signed out. */
    suspend fun isEmailVerified(): Boolean

    /**
     * The last known answer of [isEmailVerified], without asking the server. Used to pick the
     * first screen when the app starts; false when signed out.
     */
    fun isEmailVerifiedCached(): Boolean

    /**
     * Emails Firebase's verification link to the signed-in account (free on the Spark plan) and
     * returns the address it went to. The user taps the link; [isEmailVerified] then turns true.
     */
    suspend fun sendEmailVerification(): Result<String>

    /**
     * Applies the code from a verification link opened in the app ([EmailActionLink]). Succeeds
     * also when the link was used already but the signed-in account is verified. Each success is
     * emitted on [emailVerifiedByLink].
     */
    suspend fun applyEmailVerification(oobCode: String): Result<Unit>

    /** Emits after [applyEmailVerification] succeeded, so an open Verifikasi screen can move on. */
    val emailVerifiedByLink: SharedFlow<Unit>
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

    /** The child's device says whether its accessibility service runs (Child.protectionOn), with the time. */
    suspend fun reportProtection(childId: String, running: Boolean): Result<Unit>

    /** Whitelist + blacklist, newest first. */
    fun rules(): Flow<List<BlockRule>>

    /**
     * Creates or replaces the rule for [domain] (normalized by the implementation) and [path]:
     * "" for the whole domain, or one page ([com.ayomancing.surfia.data.model.pagePath]).
     */
    suspend fun setRule(
        domain: String,
        blocked: Boolean,
        category: ContentCategory?,
        source: RuleSource,
        path: String = "",
        childId: String? = null,
    ): Result<Unit>
    suspend fun deleteRule(domain: String, path: String = "", childId: String? = null): Result<Unit>

    /**
     * Blocks the app [packageName] on the child's phone (or all children if [childId] is null)
     * ([com.ayomancing.surfia.data.model.RuleKind.App]), or unblocks it by deleting that rule.
     */
    suspend fun setAppBlocked(packageName: String, appName: String, blocked: Boolean, childId: String? = null): Result<Unit>

    /** Newest first. */
    fun incidents(): Flow<List<Incident>>
    fun incident(id: String): Flow<Incident?>

    /**
     * Saves an incident (id and decision are ignored: a new id, Pending) with the optional JPEG
     * evidence screenshot, then asks the backend to push it to the parent devices.
     */
    suspend fun reportIncident(incident: Incident, screenshot: ByteArray?): Result<String>

    /**
     * Parent decision. For a web page it also writes a rule for that page only (Blocked →
     * blacklist, Allowed → whitelist); content in an app gets no rule and keeps being checked
     * ([com.ayomancing.surfia.data.model.decisionTarget]).
     */
    suspend fun decide(incidentId: String, decision: Decision): Result<Unit>

    /** The evidence screenshot (JPEG bytes) of an incident, or null when there is none. */
    suspend fun screenshot(incidentId: String): ByteArray?

    /** Visits since [since], for one child or all ([childId] null), newest first. */
    fun visits(childId: String?, since: Instant): Flow<List<Visit>>
    suspend fun logVisit(visit: Visit): Result<Unit>

    /** App use from [since] (a day, inclusive), for one child or all ([childId] null), newest day first. */
    fun appUsage(childId: String?, since: LocalDate): Flow<List<AppUsage>>

    /**
     * The child's phone adds [seconds] in [packageName] to that app's total of [day] (and one
     * open when [opened]); [at] is the latest moment of use.
     */
    suspend fun addAppUsage(
        childId: String,
        packageName: String,
        appName: String,
        day: LocalDate,
        seconds: Long,
        opened: Boolean,
        at: Instant,
    ): Result<Unit>

    /** Stores this device's FCM token with its role, so the right devices get notified. */
    suspend fun registerDevice(token: String, role: DeviceRole): Result<Unit>
}

/** What this device remembers across restarts (SharedPreferences): its role and the intro. */
interface DeviceSession {
    val role: StateFlow<DeviceRole?>
    fun setRole(role: DeviceRole?)

    /** True once Welcome and Perizinan were passed; the app then opens at Login, not Welcome. */
    val onboardingDone: Boolean
    fun completeOnboarding()
}
