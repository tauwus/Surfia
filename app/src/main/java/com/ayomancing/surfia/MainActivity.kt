package com.ayomancing.surfia

import android.content.ActivityNotFoundException
import android.content.Intent
import com.ayomancing.surfia.child.browser.isWebUrl
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import android.graphics.Color
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.ayomancing.surfia.data.EmailActionLink
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.navigation.SurfiaNavHost
import com.ayomancing.surfia.notifications.SurfiaIntents
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The app's only screen host. Also receives the links from Surfia's emails that
 * [EmailLinkActivity] keeps in the app (this phone is the one in the process): a verification
 * link is applied here and the Verifikasi Email screen moves on by itself; a password-reset link
 * opens Atur Ulang Kata Sandi in the app. singleTask, so a tapped link reuses the
 * running app instead of starting a second one at Welcome.
 */
class MainActivity : ComponentActivity() {
    /** The code of a password-reset link waiting to be opened by SurfiaNavHost. */
    private val passwordResetCode = MutableStateFlow<String?>(null)
    private val browserUrl = MutableStateFlow<String?>(null)
    private val openIncidentId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Surfia's theme is light only: dark bar icons, also when the phone is in dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            SurfiaTheme {
                val resetCode by passwordResetCode.collectAsState()
                val openUrl by browserUrl.collectAsState()
                val incidentId by openIncidentId.collectAsState()
                SurfiaNavHost(
                    passwordResetCode = resetCode,
                    onPasswordResetOpened = { passwordResetCode.value = null },
                    browserUrl = openUrl,
                    onBrowserOpened = { browserUrl.value = null },
                    incidentId = incidentId,
                    onIncidentOpened = { openIncidentId.value = null },
                )
            }
        }
        // Not again after a rotation or process restore: the link was handled already.
        if (savedInstanceState == null) {
            handleEmailLink(intent)
            handleBrowserRequest(intent)
            handleIncidentIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEmailLink(intent)
        handleBrowserRequest(intent)
        handleIncidentIntent(intent)
    }

    /** [SurfiaIntents.openIncident]: parent tapped an incident notification. */
    private fun handleIncidentIntent(intent: Intent?) {
        val id = SurfiaIntents.incidentIdOf(intent) ?: return
        intent?.removeExtra(SurfiaIntents.EXTRA_INCIDENT_ID)
        openIncidentId.value = id
    }

    /** [openInBrowser]: a web page to show in Surfia's browser (http(s) only). */
    private fun handleBrowserRequest(intent: Intent?) {
        val url = intent?.getStringExtra(EXTRA_BROWSER_URL) ?: return
        intent.removeExtra(EXTRA_BROWSER_URL)
        if (isWebUrl(url)) browserUrl.value = url
    }

    companion object {
        /** A web page the accessibility service moved here from another browser. */
        const val EXTRA_BROWSER_URL = "com.ayomancing.surfia.BROWSER_URL"

        /** Opens [url] in Surfia's browser, on top of whatever Surfia shows. */
        fun openInBrowser(context: android.content.Context, url: String): Intent =
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_BROWSER_URL, url)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    private fun handleEmailLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val link = EmailActionLink.parse(intent.dataString, BuildConfig.SURFIA_LINK_HOST) ?: return
        if (link.isResetPassword) {
            // Atur Ulang Kata Sandi, in the app (SurfiaNavHost opens it).
            passwordResetCode.value = link.oobCode
            return
        }
        if (!link.isVerifyEmail) {
            openWebPage(link)
            return
        }
        val auth = appContainer.auth
        lifecycleScope.launch {
            auth.applyEmailVerification(link.oobCode)
                .onSuccess { toast(R.string.verify_link_done) }
                .onFailure { toast(it.message ?: getString(R.string.verify_link_failed)) }
        }
    }

    /** Other actions (email change, recovery): Surfia's web page, which hands them to Firebase. */
    private fun openWebPage(link: EmailActionLink) {
        val page = Intent(Intent.ACTION_VIEW, Uri.parse(link.webPage(BuildConfig.SURFIA_LINK_HOST)))
            .addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            startActivity(page)
        } catch (_: ActivityNotFoundException) {
            toast(R.string.verify_link_failed)
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
