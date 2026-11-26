package com.ayomancing.surfia.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.ayomancing.surfia.BuildConfig
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.notifications.PushTokenRegistrar
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.screens.onboarding.PilihPenggunaScreen
import com.ayomancing.surfia.ui.screens.onboarding.UserRole
import com.ayomancing.surfia.ui.screens.onboarding.WelcomeScreen
import com.ayomancing.surfia.ui.screens.shared.TentangSurfiaScreen
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The whole app's navigation: one Navigation 3 back stack.
 *
 * - **Where it starts** depends on what the device remembers ([startRoutes]): a signed-in parent
 *   opens at Home, a child device at its Savior screen, a first launch at Welcome.
 * - **What is kept**: the back stack is saved (rotation, process death); each entry has its own
 *   saveable state and ViewModel, which live while the entry is on the stack.
 * - **Who does what**: this file only maps a [Route] to its stateful route composable
 *   (OnboardingRoutes.kt, ParentRoutes.kt) and turns what a route reports into back stack
 *   moves (Navigator.kt). Routes own ViewModels; screens in ui/screens are stateless.
 * - **Signing out** from anywhere (or losing the session) returns to Login and forgets the role.
 * - A password-reset link ([passwordResetCode], from MainActivity) opens Atur Ulang Kata Sandi
 *   on top of whatever is shown; after a new password the app always returns to Login.
 *
 * Flows:
 * - Welcome → Perizinan → Login (⇄ Register) → Verifikasi Email (once) → Pilih Pengguna.
 * - Login → Lupa Kata Sandi → (email) → Atur Ulang Kata Sandi → Login.
 * - Child: Pilih Anak → Savior. In other apps, Konten diblokir is shown by the accessibility
 *   service (child/monitor), not by this back stack.
 * - Parent: Home / Data Anak / Profil tabs. Home → Notifikasi → Lakukan Tindakan → Izin & Blokir;
 *   Data Anak → Laporan Aktifitas; Profil → Izin & Blokir or Notifikasi.
 */
@Composable
fun SurfiaNavHost(
    modifier: Modifier = Modifier,
    passwordResetCode: String? = null,
    onPasswordResetOpened: () -> Unit = {},
    browserUrl: String? = null,
    onBrowserOpened: () -> Unit = {},
    incidentId: String? = null,
    onIncidentOpened: () -> Unit = {},
) {
    val context = LocalContext.current
    val container = context.appContainer
    val start = remember {
        startRoutes(
            signedIn = container.auth.account.value != null,
            emailVerified = container.auth.isEmailVerifiedCached(),
            role = container.session.role.value,
            onboardingDone = container.session.onboardingDone,
        )
    }
    val backStack = rememberNavBackStack(*start.toTypedArray())

    val onTabSelect: (SurfiaTab) -> Unit = { backStack.selectTab(it.route) }
    val signedIn = { container.auth.account.value != null }
    val signOut: () -> Unit = {
        container.session.setRole(null)
        container.auth.logout()
        backStack.resetTo(Route.Login)
    }

    // The account can also go away without a tap on "Keluar" (e.g. the session was revoked).
    LaunchedEffect(backStack) {
        container.auth.account.collect { account ->
            if (account == null && backStack.any { (it as? Route)?.requiresAccount == true }) {
                container.session.setRole(null)
                backStack.resetTo(Route.Login)
            }
        }
    }

    // Keep the device's FCM token registered in Firestore for the active account + role.
    LaunchedEffect(container) {
        combine(
            container.auth.account.map { it?.uid }.distinctUntilChanged(),
            container.session.role,
        ) { uid, role -> uid to role }
            .distinctUntilChanged()
            .collectLatest { (uid, role) ->
                if (uid != null && role != null) {
                    PushTokenRegistrar.register(container)
                }
            }
    }

    // Demo mode has no Cloud Worker to push FCM: show local notifications for new incidents.
    LaunchedEffect(container) {
        container.auth.account.map { it?.uid }.distinctUntilChanged().collectLatest { uid ->
            if (uid != null) {
                PushTokenRegistrar.localIncidentAlerts(this, container, context)
            }
        }
    }

    // An incident notification was tapped (MainActivity): open Lakukan Tindakan.
    LaunchedEffect(incidentId) {
        val id = incidentId ?: return@LaunchedEffect
        if (container.auth.account.value != null &&
            (backStack.lastOrNull() as? Route.LakukanTindakan)?.requestId != id
        ) {
            backStack.navigate(Route.LakukanTindakan(id))
        }
        onIncidentOpened()
    }

    // A password-reset link was opened (MainActivity). Forget it once it is on the stack, so
    // a rotation doesn't open it again; the back stack itself is saved.
    LaunchedEffect(passwordResetCode) {
        val code = passwordResetCode ?: return@LaunchedEffect
        if ((backStack.lastOrNull() as? Route.AturUlangKataSandi)?.oobCode != code) {
            backStack.navigate(Route.AturUlangKataSandi(code))
        }
        onPasswordResetOpened()
    }

    // A page the child opened in another browser, sent here by the accessibility service: show
    // it in Surfia's browser. Only on a child device; replaces a browser already on top.
    LaunchedEffect(browserUrl) {
        val url = browserUrl ?: return@LaunchedEffect
        val childId = (container.session.role.value as? DeviceRole.ChildDevice)?.childId
        if (childId != null && container.auth.account.value != null) {
            val route = Route.Browser(childId, url)
            if (backStack.lastOrNull() is Route.Browser) backStack.removeAt(backStack.lastIndex)
            backStack.add(route)
        }
        onBrowserOpened()
    }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.pop() },
        // Saveable state and a ViewModelStore (with SavedStateHandle) per entry.
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        entryProvider = entryProvider {
            // Onboarding and account

            entry<Route.Welcome> {
                WelcomeScreen(onContinue = { backStack.navigate(Route.Perizinan) })
            }
            entry<Route.Perizinan> {
                PerizinanRoute(
                    onContinue = {
                        container.session.completeOnboarding()
                        backStack.resetTo(Route.Login)
                    },
                )
            }
            entry<Route.Login> {
                LoginRoute(
                    onLoggedIn = { verified ->
                        backStack.resetTo(if (verified) Route.PilihPengguna else Route.VerifikasiEmail)
                    },
                    onRegister = { backStack.navigate(Route.Register) },
                    onForgotPassword = { email -> backStack.navigate(Route.LupaKataSandi(email)) },
                )
            }
            entry<Route.LupaKataSandi> { route ->
                LupaKataSandiRoute(
                    initialEmail = route.email,
                    // Signed in (reached from an expired link while using the app): just go back.
                    onBackToLogin = { if (signedIn()) backStack.pop() else backStack.backToLogin() },
                )
            }
            entry<Route.AturUlangKataSandi> { route ->
                AturUlangKataSandiRoute(
                    oobCode = route.oobCode,
                    onRequestNewLink = {
                        val email = container.auth.account.value?.email.orEmpty()
                        if (signedIn()) {
                            backStack[backStack.lastIndex] = Route.LupaKataSandi(email)
                        } else {
                            backStack.resetTo(Route.Login, Route.LupaKataSandi())
                        }
                    },
                    // Always back to Login: the old password no longer works, so a session that
                    // was signed in on this device ends here too.
                    onPasswordChanged = { if (signedIn()) signOut() else backStack.resetTo(Route.Login) },
                    onClose = { if (signedIn()) backStack.pop() else backStack.resetTo(Route.Login) },
                )
            }
            entry<Route.Register> {
                RegisterRoute(
                    onRegistered = { backStack.resetTo(Route.VerifikasiEmail) },
                    onLogin = { backStack.backToLogin() },
                )
            }
            entry<Route.VerifikasiEmail> {
                VerifikasiEmailRoute(
                    onVerified = { backStack.resetTo(Route.PilihPengguna) },
                    onChangeAccount = signOut,
                )
            }
            entry<Route.PilihPengguna> {
                PilihPenggunaScreen(
                    onSelectRole = { role ->
                        when (role) {
                            UserRole.Parent -> {
                                container.session.setRole(DeviceRole.Parent)
                                backStack.resetTo(Route.Home)
                            }
                            UserRole.Child -> backStack.navigate(Route.PilihAnak)
                        }
                    },
                    onLogout = signOut,
                )
            }
            entry<Route.PilihAnak> {
                PilihAnakRoute(
                    onChildChosen = { childId ->
                        // From here on this is that child's device: the accessibility service
                        // (child/monitor) checks content for them while their Savior is on.
                        container.session.setRole(DeviceRole.ChildDevice(childId))
                        backStack.resetTo(Route.Savior(childId))
                    },
                )
            }

            // Child device

            entry<Route.Savior> { route ->
                SaviorRoute(
                    route.childId,
                    onOpenBrowser = { backStack.navigate(Route.Browser(route.childId)) },
                    onOpenSettings = { backStack.navigate(Route.Pengaturan(route.childId)) },
                )
            }
            entry<Route.Pengaturan> { route ->
                PengaturanRoute(
                    childId = route.childId,
                    onBack = { backStack.pop() },
                    onOpenRiwayat = { backStack.navigate(Route.Riwayat(route.childId)) },
                    onOpenTentang = { backStack.navigate(Route.TentangSurfia) },
                    // Only after the parent's password was checked.
                    onLoggedOut = signOut,
                )
            }
            entry<Route.Riwayat> { route ->
                RiwayatRoute(childId = route.childId, onBack = { backStack.pop() })
            }
            entry<Route.TentangSurfia> {
                TentangSurfiaScreen(appVersion = BuildConfig.VERSION_NAME, onBack = { backStack.pop() })
            }
            entry<Route.Browser> { route ->
                BrowserRoute(route.childId, route.url, onExit = { backStack.pop() })
            }
            entry<Route.ContentBlocked> {
                ContentBlockedScreen(onClose = { backStack.pop() })
            }

            // Parent tabs: they cross-fade instead of sliding, like tabs do.

            entry<Route.Home>(metadata = TabTransition) {
                HomeRoute(
                    onNotifications = { backStack.navigate(Route.Notifikasi) },
                    onTabSelect = onTabSelect,
                )
            }
            entry<Route.DataAnak>(metadata = TabTransition) {
                DataAnakRoute(
                    onOpenReport = { backStack.navigate(Route.LaporanAktivitas(it)) },
                    onTabSelect = onTabSelect,
                )
            }
            entry<Route.Profil>(metadata = TabTransition) {
                ProfilRoute(
                    onOpenIzinBlokir = { backStack.navigate(Route.IzinBlokir) },
                    onOpenNotifikasi = { backStack.navigate(Route.Notifikasi) },
                    onOpenTentang = { backStack.navigate(Route.TentangSurfia) },
                    onLogout = signOut,
                    onTabSelect = onTabSelect,
                )
            }

            // Parent: pushed screens

            entry<Route.Notifikasi> {
                NotifikasiRoute(
                    onBack = { backStack.pop() },
                    onOpen = { backStack.navigate(Route.LakukanTindakan(it)) },
                )
            }
            entry<Route.LakukanTindakan> { route ->
                LakukanTindakanRoute(
                    incidentId = route.requestId,
                    onDone = { backStack.pop() },
                    onOpenBlockedList = { backStack.navigate(Route.IzinBlokir) },
                )
            }
            entry<Route.LaporanAktivitas> { route ->
                LaporanRoute(childId = route.childId, onBack = { backStack.pop() })
            }
            entry<Route.IzinBlokir> {
                IzinBlokirRoute(onBack = { backStack.pop() })
            }
        },
    )
}

/** Tabs replace each other in place: a short cross-fade, also when going back to Home. */
private val TabTransition: Map<String, Any> =
    NavDisplay.transitionSpec { fadeIn() togetherWith fadeOut() } +
        NavDisplay.popTransitionSpec { fadeIn() togetherWith fadeOut() } +
        NavDisplay.predictivePopTransitionSpec { fadeIn() togetherWith fadeOut() }
