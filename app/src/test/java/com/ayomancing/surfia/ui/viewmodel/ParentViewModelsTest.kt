package com.ayomancing.surfia.ui.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.ayomancing.surfia.data.demo.DemoAuthRepository
import com.ayomancing.surfia.data.demo.DemoFamilyRepository
import com.ayomancing.surfia.data.demo.DemoSampleData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ParentViewModelsTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val now = Instant.parse("2026-11-15T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val auth = DemoAuthRepository()
    private val family = DemoFamilyRepository(auth, now, ZoneOffset.UTC, clock = { now })

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `home shows the family's real data and filters by child`() = runTest(dispatcher) {
        auth.login("naruto@gmail.com", "rahasia")
        val vm = HomeViewModel(SavedStateHandle(), auth, family, clock)
        backgroundScope.launch { vm.state.collect { } }
        advanceUntilIdle()

        val all = vm.state.value
        assertEquals(DemoSampleData.parent.name.substringBefore(' '), all.parentName)
        assertEquals(DemoSampleData.children().map { it.name }, all.children)
        assertNull(all.selectedChild)
        assertTrue(all.activities.isNotEmpty())
        // With every child shown: one row per child and site, each with the child's name.
        assertEquals(all.activities.size, all.activities.distinctBy { it.childName to it.domain }.size)
        assertTrue(all.activities.all { it.childName != null })
        val allCount = all.summary.positiveCount + all.summary.negativeCount

        val firstChild = all.children.first()
        vm.selectChild(firstChild)
        advanceUntilIdle()
        val one = vm.state.value
        assertEquals(firstChild, one.selectedChild)
        assertTrue(one.summary.positiveCount + one.summary.negativeCount < allCount)
        // One child: one row per site, no name badge.
        assertEquals(one.activities.size, one.activities.distinctBy { it.domain }.size)
        assertTrue(one.activities.all { it.childName == null })
    }

    @Test
    fun `locking a site on home creates the family rule after confirmation`() = runTest(dispatcher) {
        auth.login("naruto@gmail.com", "rahasia")
        val vm = HomeViewModel(SavedStateHandle(), auth, family, clock)
        backgroundScope.launch { vm.state.collect { } }
        advanceUntilIdle()
        val row = vm.state.value.activities.first { !it.isBlocked }

        vm.askLock(row)
        advanceUntilIdle()
        assertEquals(row.id, vm.state.value.lockConfirmation?.id)

        vm.confirmLock(row)
        advanceUntilIdle()
        assertNull(vm.state.value.lockConfirmation)
        assertTrue(vm.state.value.activities.first { it.id == row.id }.isBlocked)
        assertNotNull(family.rules().first().firstOrNull { it.blocked && row.domain.endsWith(it.domain) })
    }

    @Test
    fun `what the parent chose on home is restored from saved state`() = runTest(dispatcher) {
        auth.login("naruto@gmail.com", "rahasia")
        val saved = SavedStateHandle()
        val first = HomeViewModel(saved, auth, family, clock)
        backgroundScope.launch { first.state.collect { } }
        advanceUntilIdle()
        val child = first.state.value.children.last()
        first.selectChild(child)
        first.selectPeriod(2)
        advanceUntilIdle()

        // Process death: a new ViewModel gets the same saved state.
        val restored = HomeViewModel(saved, auth, family, clock)
        backgroundScope.launch { restored.state.collect { } }
        advanceUntilIdle()
        assertEquals(child, restored.state.value.selectedChild)
        assertEquals(2, restored.state.value.periodIndex)
    }

    @Test
    fun `the report follows the chosen period`() = runTest(dispatcher) {
        auth.login("naruto@gmail.com", "rahasia")
        val childId = DemoSampleData.children().first().id
        val vm = LaporanViewModel(SavedStateHandle(), family, childId, clock)
        backgroundScope.launch { vm.state.collect { } }
        advanceUntilIdle()

        val all = vm.state.value
        assertEquals(all.visited + all.blocked, all.total)
        assertEquals(7, all.daily.size)
        assertTrue(all.total > 0)

        vm.selectPeriod(1) // Harian
        advanceUntilIdle()
        val daily = vm.state.value
        assertEquals(1, daily.periodIndex)
        assertTrue(daily.total <= all.total)
    }

    @Test
    fun `the login form keeps the email but never the password`() {
        val saved = SavedStateHandle()
        val vm = LoginViewModel(auth, saved)
        vm.onFormChange(vm.form.value.copy(email = "naruto@gmail.com", password = "rahasia", rememberMe = true))

        val restored = LoginViewModel(auth, saved)
        assertEquals("naruto@gmail.com", restored.form.value.email)
        assertTrue(restored.form.value.rememberMe)
        assertEquals("", restored.form.value.password)
        assertTrue(saved.keys().none { key -> saved.get<Any?>(key) == "rahasia" })
    }
}
