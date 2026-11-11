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
    @Serializable data object VerifikasiEmail : Route
    @Serializable data object PilihPengguna : Route
    @Serializable data object PilihAnak : Route

    // Child device
    @Serializable data class Savior(val childId: String) : Route
    @Serializable data object ContentBlocked : Route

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

/** The tab route behind each bottom-bar item. */
val SurfiaTab.route: Route
    get() = when (this) {
        SurfiaTab.Home -> Route.Home
        SurfiaTab.DataAnak -> Route.DataAnak
        SurfiaTab.Profil -> Route.Profil
    }
