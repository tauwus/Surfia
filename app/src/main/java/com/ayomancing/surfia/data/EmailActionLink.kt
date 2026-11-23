package com.ayomancing.surfia.data

import java.net.URI
import java.net.URLDecoder

/**
 * A link from a Surfia email, `https://<host>/auth/action?mode=…&oobCode=…&apiKey=…&lang=…`. The
 * Worker sends these emails on Surfia's own host, so Android App Links open them in the app
 * ([com.ayomancing.surfia.EmailLinkActivity]), which keeps a link only when this phone is the one in
 * the process ([EmailLinkRouter]) and otherwise opens [webPage] in the browser.
 *
 * "verifyEmail" and "resetPassword" can be handled in the app; the Worker's page handles them in a
 * browser, and forwards the other modes (email change, recovery) to Firebase's own page.
 */
data class EmailActionLink(
    val mode: String,
    val oobCode: String,
    /** The original query, forwarded unchanged to Firebase's action page. */
    val query: String,
) {
    val isVerifyEmail: Boolean get() = mode == MODE_VERIFY_EMAIL
    val isResetPassword: Boolean get() = mode == MODE_RESET_PASSWORD

    /**
     * Surfia's web page for this link, on a path App Links don't open in the app, so the browser
     * shows it instead of sending it back here.
     */
    fun webPage(host: String): String = "https://$host$WEB_PATH?$query"

    companion object {
        const val PATH = "/auth/action"
        const val WEB_PATH = "/auth/web"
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
