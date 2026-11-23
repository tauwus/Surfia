package com.ayomancing.surfia

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.net.toUri
import com.ayomancing.surfia.data.EmailActionLink
import com.ayomancing.surfia.data.EmailLinkRouter
import com.ayomancing.surfia.data.EmailLinkTarget
import com.ayomancing.surfia.data.PasswordResetRequests
import com.ayomancing.surfia.di.appContainer
import java.time.Instant

/**
 * Receives the links in Surfia's emails (https://<SURFIA_LINK_HOST>/auth/action, Android App
 * Links) without showing anything, and decides where they open ([EmailLinkRouter]):
 * - this phone is the one in the process → [MainActivity] handles the link in the app;
 * - any other phone → Surfia's web page in the browser ([EmailActionLink.webPage]), so a second
 *   phone, or the child's phone, isn't pulled into the app.
 * Decides from what this phone already knows (no network), then finishes at once.
 */
class EmailLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        route(intent)
        finish()
    }

    private fun route(intent: Intent?) {
        val data = intent?.dataString ?: return openMain(null)
        val link = EmailActionLink.parse(data, BuildConfig.SURFIA_LINK_HOST) ?: return openMain(null)
        val auth = appContainer.auth
        val target = EmailLinkRouter.target(
            link = link,
            signedInUnverified = auth.account.value != null && !auth.isEmailVerifiedCached(),
            resetRequestedAt = PasswordResetRequests(this).requestedAt,
            now = Instant.now(),
        )
        when (target) {
            EmailLinkTarget.App -> openMain(data.toUri())
            EmailLinkTarget.Browser -> openBrowser(link)
        }
    }

    /** The app, with the link for [MainActivity.handleEmailLink], or just the app. */
    private fun openMain(link: Uri?) {
        val main = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (link != null) main.setAction(Intent.ACTION_VIEW).setData(link)
        startActivity(main)
    }

    private fun openBrowser(link: EmailActionLink) {
        val page = Intent(Intent.ACTION_VIEW, link.webPage(BuildConfig.SURFIA_LINK_HOST).toUri())
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(page)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.verify_link_failed, Toast.LENGTH_LONG).show()
        }
    }
}
