package com.ayomancing.surfia.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class EmailLinkRouterTest {

    private val host = "surfia.my.id"
    private val now = Instant.parse("2026-11-23T10:00:00Z")
    private val verify = EmailActionLink.parse("https://$host/auth/action?mode=verifyEmail&oobCode=v", host)!!
    private val reset = EmailActionLink.parse("https://$host/auth/action?mode=resetPassword&oobCode=r", host)!!
    private val recover = EmailActionLink.parse("https://$host/auth/action?mode=recoverEmail&oobCode=x", host)!!

    private fun target(link: EmailActionLink, signedInUnverified: Boolean = false, resetAt: Instant? = null) =
        EmailLinkRouter.target(link, signedInUnverified, resetAt, now)

    @Test
    fun `verification stays in the app only on the phone waiting for it`() {
        assertEquals(EmailLinkTarget.App, target(verify, signedInUnverified = true))
        // Another phone: signed out, or signed in with a verified account (e.g. the child's phone).
        assertEquals(EmailLinkTarget.Browser, target(verify, signedInUnverified = false))
    }

    @Test
    fun `reset stays in the app only on the phone that asked for it, within an hour`() {
        assertEquals(EmailLinkTarget.App, target(reset, resetAt = now.minusSeconds(59 * 60)))
        assertEquals(EmailLinkTarget.Browser, target(reset, resetAt = now.minusSeconds(61 * 60)))
        assertEquals(EmailLinkTarget.Browser, target(reset, resetAt = null))
        // A phone that is merely signed in didn't ask.
        assertEquals(EmailLinkTarget.Browser, target(reset, signedInUnverified = true))
        // A clock set back doesn't count as a request.
        assertEquals(EmailLinkTarget.Browser, target(reset, resetAt = now.plusSeconds(600)))
    }

    @Test
    fun `other modes always go to the web page`() {
        assertEquals(EmailLinkTarget.Browser, target(recover, signedInUnverified = true, resetAt = now))
    }
}
