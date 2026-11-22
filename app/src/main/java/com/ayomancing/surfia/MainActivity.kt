package com.ayomancing.surfia

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import com.ayomancing.surfia.data.EmailActionLink
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.navigation.SurfiaNavHost
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import com.google.firebase.FirebaseApp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The app's only screen host. Also receives the links from Firebase Auth emails
 * (https://<SURFIA_LINK_HOST>/auth/action, Android App Links): a verification link is applied
 * here and the Verifikasi Email screen moves on by itself; a password-reset link opens Atur Ulang
 * Kata Sandi in the app. singleTask, so a tapped link reuses the
 * running app instead of starting a second one at Welcome.
 */
class MainActivity : ComponentActivity() {
    /** The code of a password-reset link waiting to be opened by SurfiaNavHost. */
    private val passwordResetCode = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SurfiaTheme {
                val resetCode by passwordResetCode.collectAsState()
                SurfiaNavHost(
                    passwordResetCode = resetCode,
                    onPasswordResetOpened = { passwordResetCode.value = null },
                )
            }
        }
        // Not again after a rotation or process restore: the link was handled already.
        if (savedInstanceState == null) handleEmailLink(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEmailLink(intent)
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
            openFirebaseActionPage(link)
            return
        }
        val auth = appContainer.auth
        lifecycleScope.launch {
            auth.applyEmailVerification(link.oobCode)
                .onSuccess { toast(R.string.verify_link_done) }
                .onFailure { toast(it.message ?: getString(R.string.verify_link_failed)) }
        }
    }

    /** Other actions (email change, recovery) are done on Firebase's own page, in the browser. */
    private fun openFirebaseActionPage(link: EmailActionLink) {
        val projectId = FirebaseApp.getApps(this).firstOrNull()?.options?.projectId
        if (projectId == null) {
            toast(R.string.verify_link_failed)
            return
        }
        val page = Intent(Intent.ACTION_VIEW, Uri.parse(link.firebaseActionPage(projectId)))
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
