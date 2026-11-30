package com.ayomancing.surfia.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.ayomancing.surfia.data.demo.DemoAuthRepository
import com.ayomancing.surfia.ui.screens.onboarding.ResetPasswordStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountFlowViewModelsTest {

    private val dispatcher = StandardTestDispatcher()
    private val auth = DemoAuthRepository()

    /** android.util.Patterns is not available in JVM tests. */
    private val isEmail: (String) -> Boolean = { '@' in it && '.' in it.substringAfter('@') }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.forgot(saved: SavedStateHandle = SavedStateHandle(), email: String = "") =
        ForgotPasswordViewModel(auth, saved, email, isEmail)

    @Test
    fun `lupa kata sandi starts with the email typed on login and sends the link`() = runTest(dispatcher) {
        val vm = forgot(email = "naruto@gmail.com")
        assertEquals("naruto@gmail.com", vm.state.value.email)

        vm.send()
        runCurrent()
        assertTrue("spinner while sending", vm.state.value.sending)
        advanceTimeBy(1_000)
        runCurrent()

        assertFalse(vm.state.value.sending)
        assertEquals("naruto@gmail.com", vm.state.value.sentTo)
        assertTrue(vm.state.value.resendInSeconds > 0)
        advanceUntilIdle()
        assertEquals(0, vm.state.value.resendInSeconds)
    }

    @Test
    fun `an invalid email is not sent`() = runTest(dispatcher) {
        val vm = forgot(email = "bukan-email")
        vm.send()
        assertEquals("Masukkan alamat email yang valid.", vm.messages.first())
        assertNull(vm.state.value.sentTo)
        assertFalse(vm.state.value.sending)
    }

    @Test
    fun `the sent state survives process death and ganti email goes back to the form`() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val vm = forgot(saved, "naruto@gmail.com")
        vm.send()
        advanceUntilIdle()

        val restored = forgot(saved)
        assertEquals("naruto@gmail.com", restored.state.value.email)
        assertEquals("naruto@gmail.com", restored.state.value.sentTo)

        restored.editEmail()
        assertNull(restored.state.value.sentTo)
        assertNull(forgot(saved).state.value.sentTo)
    }

    @Test
    fun `a reset link shows the form and saves the new password`() = runTest(dispatcher) {
        val vm = ResetPasswordViewModel(auth, "kode")
        assertEquals(ResetPasswordStep.Checking, vm.state.value.step)
        advanceUntilIdle()
        val form = vm.state.value.step as ResetPasswordStep.Form

        vm.onPasswordChange("barunih1")
        vm.onConfirmChange("barunih2")
        vm.save()
        assertEquals("Konfirmasi kata sandi tidak sama.", vm.messages.first())

        vm.onConfirmChange("barunih1")
        vm.save()
        runCurrent()
        assertTrue(vm.state.value.saving)
        advanceUntilIdle()
        assertEquals(ResetPasswordStep.Done(form.email), vm.state.value.step)
        assertEquals("", vm.state.value.password)
        // Resetting does not sign anyone in.
        assertNull(auth.account.value)
    }

    @Test
    fun `a used or expired reset link says so`() = runTest(dispatcher) {
        val vm = ResetPasswordViewModel(auth, "")
        advanceUntilIdle()
        assertTrue(vm.state.value.step is ResetPasswordStep.Invalid)
    }

    @Test
    fun `verifikasi email moves on by itself while the screen is shown`() = runTest(dispatcher) {
        auth.register("Budi", "budi@contoh.com", "rahasia1")
        val vm = EmailVerificationViewModel(auth, pollIntervalMs = 1_000)
        runCurrent()
        assertTrue("spinner while the first link is sent", vm.state.value.sending)
        assertFalse(vm.state.value.verified)

        // The demo account counts as verified once its link was "sent"; the next check sees it.
        vm.startWatching()
        advanceTimeBy(3_000)
        runCurrent()
        assertTrue(vm.state.value.verified)
        vm.stopWatching()
    }

    @Test
    fun `verifikasi email does not ask the server while in the background`() = runTest(dispatcher) {
        var checks = 0
        val counting = object : com.ayomancing.surfia.data.AuthRepository by auth {
            override suspend fun isEmailVerified(): Boolean {
                checks++
                return false
            }
        }
        auth.register("Budi", "budi@contoh.com", "rahasia1")
        val vm = EmailVerificationViewModel(counting, pollIntervalMs = 1_000)
        runCurrent()
        val afterStart = checks

        vm.startWatching()
        advanceTimeBy(3_500)
        val whileShown = checks - afterStart
        assertTrue("checked $whileShown times", whileShown >= 3)

        vm.stopWatching()
        val stopped = checks
        advanceTimeBy(10_000)
        assertEquals(stopped, checks)
    }
}
