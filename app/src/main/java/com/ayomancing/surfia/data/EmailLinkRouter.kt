package com.ayomancing.surfia.data

import android.content.Context
import androidx.core.content.edit
import java.time.Duration
import java.time.Instant

/** Where a link from a Surfia email is opened on this phone. */
enum class EmailLinkTarget {
    /** This phone is the one in the process: the app handles the link. */
    App,

    /** Any other phone: Surfia's web page in the browser, so the app doesn't take over. */
    Browser,
}

/**
 * Android App Links open every Surfia email link in the app when it is installed, also on a phone
 * that has nothing to do with it (the link opened on a second phone, or the child's phone). The
 * app keeps the link only when this phone is the one in the process:
 * - **verifyEmail**: someone is signed in here with an email that isn't verified yet (they are on
 *   Verifikasi Email, which then continues by itself);
 * - **resetPassword**: the reset was asked for on this phone within the link's life (1 hour);
 * - anything else goes to the browser.
 *
 * The browser gets the same link on `/auth/web` ([EmailActionLink.webPage]), which App Links
 * don't claim, so it doesn't come back here.
 */
object EmailLinkRouter {
    /** Firebase's password-reset codes expire after an hour. */
    val RESET_LINK_LIFE: Duration = Duration.ofHours(1)

    fun target(
        link: EmailActionLink,
        signedInUnverified: Boolean,
        resetRequestedAt: Instant?,
        now: Instant,
    ): EmailLinkTarget = when {
        link.isVerifyEmail && signedInUnverified -> EmailLinkTarget.App
        link.isResetPassword && resetRequestedAt != null &&
            !resetRequestedAt.isAfter(now) &&
            Duration.between(resetRequestedAt, now) <= RESET_LINK_LIFE -> EmailLinkTarget.App
        else -> EmailLinkTarget.Browser
    }
}

/** When a password-reset email was last asked for on this phone (SharedPreferences). */
class PasswordResetRequests(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    val requestedAt: Instant?
        get() = prefs.getLong(KEY_REQUESTED_AT, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)

    fun markRequested(now: Instant = Instant.now()) {
        prefs.edit { putLong(KEY_REQUESTED_AT, now.toEpochMilli()) }
    }

    /** After the new password is saved here: later links for this account go to the browser. */
    fun clear() {
        prefs.edit { remove(KEY_REQUESTED_AT) }
    }

    private companion object {
        const val PREFS = "surfia_email_links"
        const val KEY_REQUESTED_AT = "reset_requested_at"
    }
}
