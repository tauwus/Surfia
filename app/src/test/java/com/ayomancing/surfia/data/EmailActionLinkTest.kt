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
    fun keepsOtherModesForFirebasesPage() {
        val link = EmailActionLink.parse("https://api.surfia.my.id/auth/action?mode=recoverEmail&oobCode=x&apiKey=k", host)!!
        assertFalse(link.isVerifyEmail)
        assertFalse(link.isResetPassword)
        assertEquals(
            "https://surfia-app.firebaseapp.com/__/auth/action?mode=recoverEmail&oobCode=x&apiKey=k",
            link.firebaseActionPage("surfia-app"),
        )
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
