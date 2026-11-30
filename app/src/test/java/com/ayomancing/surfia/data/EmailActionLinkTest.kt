package com.ayomancing.surfia.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailActionLinkTest {

    private val host = "api.surfia.my.id"

    @Test
    fun parsesAVerificationLink() {
        val link = EmailActionLink.parse("https://api.surfia.my.id/auth/action?mode=verifyEmail&oobCode=a%2Bb&apiKey=k&lang=id", host)!!
        assertTrue(link.isVerifyEmail)
        assertEquals("a+b", link.oobCode)
    }

    @Test
    fun recognisesAPasswordResetLink() {
        val link = EmailActionLink.parse("https://API.surfia.my.id/auth/action?mode=resetPassword&oobCode=x&apiKey=k", host)!!
        assertTrue(link.isResetPassword)
        assertFalse(link.isVerifyEmail)
        assertEquals("x", link.oobCode)
    }

    @Test
    fun webPageKeepsTheQueryOnAPathTheAppDoesNotClaim() {
        val link = EmailActionLink.parse("https://api.surfia.my.id/auth/action?mode=recoverEmail&oobCode=x&apiKey=k", host)!!
        assertFalse(link.isVerifyEmail)
        assertFalse(link.isResetPassword)
        assertEquals("https://api.surfia.my.id/auth/web?mode=recoverEmail&oobCode=x&apiKey=k", link.webPage(host))
        // The web page must not parse as an app link, or the browser hand-off would come back.
        assertNull(EmailActionLink.parse(link.webPage(host), host))
    }

    @Test
    fun rejectsOtherHostsPathsSchemesAndMissingCodes() {
        assertNull(EmailActionLink.parse("https://evil.example/auth/action?mode=verifyEmail&oobCode=x", host))
        assertNull(EmailActionLink.parse("https://api.surfia.my.id/other?mode=verifyEmail&oobCode=x", host))
        assertNull(EmailActionLink.parse("http://api.surfia.my.id/auth/action?mode=verifyEmail&oobCode=x", host))
        assertNull(EmailActionLink.parse("https://api.surfia.my.id/auth/action?mode=verifyEmail", host))
        assertNull(EmailActionLink.parse("https://api.surfia.my.id/auth/action", host))
        assertNull(EmailActionLink.parse("not a url", host))
        assertNull(EmailActionLink.parse(null, host))
    }
}
