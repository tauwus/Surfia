package com.ayomancing.surfia.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayomancing.surfia.BuildConfig
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.ui.screens.child.ParentPasswordDialog
import com.ayomancing.surfia.ui.screens.child.PengaturanScreen
import com.ayomancing.surfia.ui.screens.child.RiwayatScreen
import com.ayomancing.surfia.ui.viewmodel.PengaturanViewModel
import com.ayomancing.surfia.ui.viewmodel.RiwayatViewModel

/*
 * Stateful routes of the child device's settings (opened from the gear on the Savior screen).
 * Same split as OnboardingRoutes.kt: the route owns the ViewModel, the screen stays stateless.
 */

/**
 * Pengaturan of [childId]. "Keluar" first asks for the parent's password (as switching Savior
 * off does); only when it is right does [onLoggedOut] sign this phone out.
 */
@Composable
fun PengaturanRoute(
    childId: String,
    onBack: () -> Unit,
    onOpenRiwayat: () -> Unit,
    onOpenTentang: () -> Unit,
    onLoggedOut: () -> Unit,
) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = "pengaturan-$childId") { PengaturanViewModel(container.family, childId, container.auth) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var askingPassword by rememberSaveable { mutableStateOf(false) }

    PengaturanScreen(
        childName = state.name,
        childAge = state.age,
        appVersion = BuildConfig.VERSION_NAME,
        onBack = onBack,
        onOpenRiwayat = onOpenRiwayat,
        onOpenTentang = onOpenTentang,
        onLogout = { askingPassword = true },
    )
    if (askingPassword) {
        ParentPasswordDialog(
            busy = busy,
            onConfirm = { password ->
                vm.confirmLogout(password) {
                    askingPassword = false
                    onLoggedOut()
                }
            },
            onDismiss = { if (!busy) askingPassword = false },
        )
    }
}

/** Riwayat of [childId]: read only, with a search field. */
@Composable
fun RiwayatRoute(childId: String, onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = "riwayat-$childId") {
        RiwayatViewModel(createSavedStateHandle(), container.family, childId)
    }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    RiwayatScreen(
        query = state.query,
        onQueryChange = vm::setQuery,
        days = state.days,
        hasHistory = state.hasHistory,
        onBack = onBack,
    )
}
