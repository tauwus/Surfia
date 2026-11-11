package com.ayomancing.surfia.data.demo

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoEmailVerificationTest {

    @Test
    fun newAccountIsVerifiedAfterTheLinkIsSent() = runTest {
        val auth = DemoAuthRepository()
        auth.register("Budi Ayah", "ayah@contoh.com", "rahasia1")
        assertFalse(auth.isEmailVerified())

        assertEquals("ayah@contoh.com", auth.sendEmailVerification().getOrThrow())
        assertTrue(auth.isEmailVerified())
    }

    @Test
    fun sampleLoginIsAlreadyVerified() = runTest {
        val auth = DemoAuthRepository()
        auth.login("naruto@gmail.com", "rahasia1")
        assertTrue(auth.isEmailVerified())
    }

    @Test
    fun signedOutCannotAskForTheLink() = runTest {
        val auth = DemoAuthRepository()
        assertFalse(auth.isEmailVerified())
        assertTrue(auth.sendEmailVerification().isFailure)
    }
}
