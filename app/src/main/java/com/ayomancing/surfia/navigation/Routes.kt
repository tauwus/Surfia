package com.ayomancing.surfia.navigation

import androidx.navigation3.runtime.NavKey
import com.ayomancing.surfia.ui.components.SurfiaTab
import kotlinx.serialization.Serializable

/**
 * Every screen of the app as a Navigation 3 key. They are @Serializable so the back stack
 * survives rotation and process death (rememberNavBackStack saves it).
 */
@Serializable
sealed interface Route : NavKey {

    // Onboarding and account
    @Serializable data object Welcome : Route
    @Serializable data object Perizinan : Route
    @Serializable data object Login : Route
    @Serializable data object Register : Route
    /** Lupa Kata Sandi, with the email typed on Login (may be empty). */
    @Serializable data class LupaKataSandi(val email: String = "") : Route
    /** Atur Ulang Kata Sandi, opened by the link in a password-reset email. */
    @Serializable data class AturUlangKataSandi(val oobCode: String) : Route
    @Serializable data object VerifikasiEmail : Route
    @Serializable data object PilihPengguna : Route
    @Serializable data object PilihAnak : Route

    // Child device
    @Serializable data class Savior(val childId: String) : Route
    /** Surfia's child browser, opened on [url] ("" for the start page). */
    @Serializable data class Browser(val childId: String, val url: String = "") : Route
    @Serializable data object ContentBlocked : Route
    /** The child device's settings, from the gear on the Savior screen while Savior is off. */
    @Serializable data class Pengaturan(val childId: String) : Route
    /** Every website visit of this child, grouped by day (read only). */
    @Serializable data class Riwayat(val childId: String) : Route

    // Both sides: the app's name and version (from Profil and from Pengaturan)
    @Serializable data object TentangSurfia : Route

    // Parent: the three bottom-bar tabs
    @Serializable data object Home : Route
    @Serializable data object DataAnak : Route
    @Serializable data object Profil : Route

    // Parent: pushed on top of a tab
    @Serializable data object Notifikasi : Route
    @Serializable data class LakukanTindakan(val requestId: String) : Route
    @Serializable data class LaporanAktivitas(val childId: String) : Route
    @Serializable data object IzinBlokir : Route
}

/**
 * Screens that only make sense with a signed-in account. When the account goes away (logout,
 * a revoked session) while one of them is on the stack, the app returns to Login.
 */
val Route.requiresAccount: Boolean
    get() = when (this) {
        Route.Welcome, Route.Perizinan, Route.Login, Route.Register,
        is Route.LupaKataSandi, is Route.AturUlangKataSandi -> false
        else -> true
    }

/** The three bottom-bar tabs. */
val Route.isTab: Boolean
    get() = this == Route.Home || this == Route.DataAnak || this == Route.Profil

/** The tab route behind each bottom-bar item. */
val SurfiaTab.route: Route
    get() = when (this) {
        SurfiaTab.Home -> Route.Home
        SurfiaTab.DataAnak -> Route.DataAnak
        SurfiaTab.Profil -> Route.Profil
    }
