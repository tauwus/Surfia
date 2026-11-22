package com.ayomancing.surfia.data

import java.net.URI
import java.net.URLDecoder

/**
 * A link from a Firebase Auth email, `https://<host>/auth/action?mode=…&oobCode=…&apiKey=…&lang=…`.
 * The host is Surfia's own (Templates → "Customize action URL" in the Firebase console), so Android
 * App Links open it in the app ([com.ayomancing.surfia.MainActivity]).
 *
 * The same action URL serves every Firebase email: "verifyEmail" and "resetPassword" are handled
 * in the app; the others (email change, recovery) are opened on Firebase's own action page.
 */
data class EmailActionLink(
    val mode: String,
    val oobCode: String,
    /** The original query, forwarded unchanged to Firebase's action page. */
    val query: String,
) {
    val isVerifyEmail: Boolean get() = mode == MODE_VERIFY_EMAIL
    val isResetPassword: Boolean get() = mode == MODE_RESET_PASSWORD

    /** Firebase's own page for this link, e.g. for a password reset. */
    fun firebaseActionPage(projectId: String): String =
        "https://$projectId.firebaseapp.com/__/auth/action?$query"

    companion object {
        const val PATH = "/auth/action"
        const val MODE_VERIFY_EMAIL = "verifyEmail"
        const val MODE_RESET_PASSWORD = "resetPassword"

        /** Null unless [url] is an https link on [host] at [PATH] with a mode and a code. */
        fun parse(url: String?, host: String): EmailActionLink? {
            val uri = runCatching { URI(url ?: return null) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            if (!uri.host.equals(host, ignoreCase = true) || uri.path != PATH) return null
            val query = uri.rawQuery ?: return null
            val params = query.split('&').mapNotNull { pair ->
                val name = pair.substringBefore('=')
                if (name.isEmpty()) null else decode(name) to decode(pair.substringAfter('=', ""))
            }.toMap()
            val mode = params["mode"]?.takeIf { it.isNotBlank() } ?: return null
            val code = params["oobCode"]?.takeIf { it.isNotBlank() } ?: return null
            return EmailActionLink(mode, code, query)
        }

        private fun decode(value: String): String = URLDecoder.decode(value, "UTF-8") // The Charset overload is API 33+.
    }
}
