package com.ayomancing.surfia.navigation

import com.ayomancing.surfia.data.model.DeviceRole

/**
 * The back stack the app opens with, from what the device remembers. Without this every launch
 * would start at Welcome, even for a parent who is signed in.
 *
 * - Not signed in: Welcome the first time, Login once the intro (Welcome, Perizinan) was passed.
 * - Signed in, email not verified yet: Verifikasi Email (it moves on by itself once verified).
 * - Signed in and verified: the role chosen earlier decides: the parent's Home, the child's
 *   Savior screen, or Pilih Pengguna when no role was chosen yet.
 *
 * Only used for a fresh start; after a rotation or process death the saved back stack wins.
 */
fun startRoutes(
    signedIn: Boolean,
    emailVerified: Boolean,
    role: DeviceRole?,
    onboardingDone: Boolean,
): List<Route> = when {
    !signedIn -> listOf(if (onboardingDone) Route.Login else Route.Welcome)
    !emailVerified -> listOf(Route.VerifikasiEmail)
    role == DeviceRole.Parent -> listOf(Route.Home)
    role is DeviceRole.ChildDevice -> listOf(Route.Savior(role.childId))
    else -> listOf(Route.PilihPengguna)
}
