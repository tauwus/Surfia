package com.ayomancing.surfia.navigation

import com.ayomancing.surfia.data.model.DeviceRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StartRouteTest {

    @Test
    fun `a first launch starts at Welcome, later ones at Login`() {
        assertEquals(listOf(Route.Welcome), startRoutes(signedIn = false, emailVerified = false, role = null, onboardingDone = false))
        assertEquals(listOf(Route.Login), startRoutes(signedIn = false, emailVerified = false, role = null, onboardingDone = true))
        // A role left over from an earlier account doesn't matter while signed out.
        assertEquals(listOf(Route.Login), startRoutes(signedIn = false, emailVerified = true, role = DeviceRole.Parent, onboardingDone = true))
    }

    @Test
    fun `an unverified account goes back to Verifikasi Email`() {
        assertEquals(
            listOf(Route.VerifikasiEmail),
            startRoutes(signedIn = true, emailVerified = false, role = DeviceRole.Parent, onboardingDone = true),
        )
    }

    @Test
    fun `a signed-in device opens where its role belongs`() {
        assertEquals(listOf(Route.Home), startRoutes(signedIn = true, emailVerified = true, role = DeviceRole.Parent, onboardingDone = true))
        assertEquals(
            listOf(Route.Savior("c1")),
            startRoutes(signedIn = true, emailVerified = true, role = DeviceRole.ChildDevice("c1"), onboardingDone = true),
        )
        assertEquals(listOf(Route.PilihPengguna), startRoutes(signedIn = true, emailVerified = true, role = null, onboardingDone = true))
    }

    @Test
    fun `only the intro and sign-in screens work without an account`() {
        val open = listOf(
            Route.Welcome, Route.Perizinan, Route.Login, Route.Register,
            Route.LupaKataSandi("a@b.c"), Route.AturUlangKataSandi("code"),
        )
        open.forEach { assertFalse("$it", it.requiresAccount) }
        listOf(Route.VerifikasiEmail, Route.PilihPengguna, Route.Home, Route.Profil, Route.Savior("c1"), Route.Browser("c1", "https://a.com"), Route.LakukanTindakan("i1"))
            .forEach { assertTrue("$it", it.requiresAccount) }
    }

    @Test
    fun `the three bottom-bar screens are tabs`() {
        assertTrue(Route.Home.isTab && Route.DataAnak.isTab && Route.Profil.isTab)
        assertFalse(Route.Notifikasi.isTab)
    }
}
