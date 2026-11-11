package com.ayomancing.surfia.navigation

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.ayomancing.surfia.ui.viewmodel.RegisterViewModel
import com.ayomancing.surfia.ui.viewmodel.EmailVerificationViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ayomancing.surfia.ui.viewmodel.MessageViewModel
import com.ayomancing.surfia.ui.viewmodel.LoginViewModel
import com.ayomancing.surfia.ui.screens.onboarding.VerifikasiEmailScreen
import com.ayomancing.surfia.di.appContainer
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.ayomancing.surfia.R
import com.ayomancing.surfia.data.AppContainer
import com.ayomancing.surfia.data.SurfiaRepository
import com.ayomancing.surfia.data.model.DeviceRole
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.ui.screens.parent.ChildFormDialog
import com.ayomancing.surfia.ui.viewmodel.ChildrenViewModel
import com.ayomancing.surfia.ui.viewmodel.SaviorViewModel
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.screens.child.LakukanTindakanScreen
import com.ayomancing.surfia.ui.screens.child.SaviorScreen
import com.ayomancing.surfia.ui.screens.onboarding.ChildOption
import com.ayomancing.surfia.ui.screens.onboarding.LoginScreen
import com.ayomancing.surfia.ui.screens.onboarding.PerizinanScreen
import com.ayomancing.surfia.permissions.AccessibilityGuide
import com.ayomancing.surfia.permissions.rememberSurfiaPermissions
import com.ayomancing.surfia.ui.screens.onboarding.AccessibilityGuideDialog
import com.ayomancing.surfia.ui.screens.onboarding.PilihAnakScreen
import com.ayomancing.surfia.ui.screens.onboarding.PilihPenggunaScreen
import com.ayomancing.surfia.ui.screens.onboarding.RegisterScreen
import com.ayomancing.surfia.ui.screens.onboarding.UserRole
import com.ayomancing.surfia.ui.screens.onboarding.WelcomeScreen
import com.ayomancing.surfia.ui.screens.parent.AccessDecision
import com.ayomancing.surfia.ui.screens.parent.DataAnakScreen
import com.ayomancing.surfia.ui.screens.parent.HomeScreen
import com.ayomancing.surfia.ui.screens.parent.IzinBlokirScreen
import com.ayomancing.surfia.ui.screens.parent.IzinBlokirTabAll
import com.ayomancing.surfia.ui.screens.parent.LaporanAktivitasScreen
import com.ayomancing.surfia.ui.screens.parent.NotifikasiScreen
import com.ayomancing.surfia.ui.screens.parent.ProfilScreen
import com.ayomancing.surfia.ui.screens.parent.ProfilSetting
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The whole app's navigation: one Navigation 3 back stack, starting at Welcome.
 *
 * Flows:
 * - Welcome → Perizinan → Login (⇄ Register) → Verifikasi Email (Firebase link, once) → Pilih Pengguna.
 * - Child: Pilih Anak → Savior, both on the family data (`container.family`); choosing a child
 *   stores this device's role. In other browsers, Konten diblokir is shown by the accessibility
 *   service (child/monitor), not by this back stack.
 * - Parent: Home / Data Anak / Profil tabs. Home → Notifikasi → Lakukan Tindakan → Izin & Blokir;
 *   Data Anak → Laporan Aktifitas; Profil → Izin & Blokir or Notifikasi. Logout → Login.
 *
 * Screens stay stateless; this file feeds them from [SurfiaRepository] and turns their callbacks
 * into back stack moves. Buttons whose screen isn't designed yet show a "belum tersedia" toast.
 */
@Composable
fun SurfiaNavHost(
    modifier: Modifier = Modifier,
    repository: SurfiaRepository = AppContainer.repository,
) {
    val backStack = rememberNavBackStack(Route.Welcome)
    val context = LocalContext.current
    val container = context.appContainer
    val comingSoon: () -> Unit = remember(context) {
        { Toast.makeText(context, R.string.nav_coming_soon, Toast.LENGTH_SHORT).show() }
    }
    val onTabSelect: (SurfiaTab) -> Unit = { backStack.selectTab(it.route) }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = { backStack.pop() },
        // Saveable state and a ViewModelStore per entry: a screen's ViewModel lives while it is on the stack.
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        entryProvider = entryProvider {
            // Onboarding and account

            entry<Route.Welcome> {
                WelcomeScreen(onContinue = { backStack.navigate(Route.Perizinan) })
            }
            entry<Route.Perizinan> {
                val permissions = rememberSurfiaPermissions()
                PerizinanScreen(
                    permissions = permissions.items,
                    onPermissionClick = permissions.onClick,
                    onContinue = { backStack.resetTo(Route.Login) },
                    highlightedIndex = permissions.highlightedIndex,
                )
                permissions.accessibilityGuide?.let { guide ->
                    AccessibilityGuideDialog(
                        available = guide == AccessibilityGuide.Steps,
                        onOpenSettings = permissions.onOpenAccessibilitySettings,
                        onDismiss = permissions.onDismissGuide,
                    )
                }
            }
            entry<Route.Login> {
                val vm = viewModel { LoginViewModel(container.auth) }
                ShowMessages(vm)
                val form by vm.form.collectAsStateWithLifecycle()
                LoginScreen(
                    form = form,
                    onFormChange = vm::onFormChange,
                    onLogin = {
                        vm.login { verified ->
                            backStack.resetTo(if (verified) Route.PilihPengguna else Route.VerifikasiEmail)
                        }
                    },
                    onForgotPassword = vm::forgotPassword,
                    onRegister = { backStack.navigate(Route.Register) },
                )
            }
            entry<Route.Register> {
                val vm = viewModel { RegisterViewModel(container.auth) }
                ShowMessages(vm)
                val form by vm.form.collectAsStateWithLifecycle()
                RegisterScreen(
                    form = form,
                    onFormChange = vm::onFormChange,
                    onRegister = { vm.register { backStack.resetTo(Route.VerifikasiEmail) } },
                    onLogin = { backStack.backToLogin() },
                    onTermsClick = comingSoon,
                )
            }
            entry<Route.VerifikasiEmail> {
                val vm = viewModel { EmailVerificationViewModel(container.auth) }
                ShowMessages(vm)
                val state by vm.state.collectAsStateWithLifecycle()
                LaunchedEffect(state.verified) {
                    if (state.verified) backStack.resetTo(Route.PilihPengguna)
                }
                // Coming back from the mail app: check whether the link was tapped.
                LifecycleResumeEffect(vm) {
                    vm.checkQuietly()
                    onPauseOrDispose { }
                }
                VerifikasiEmailScreen(
                    email = state.email,
                    onCheck = vm::check,
                    resendInSeconds = state.resendInSeconds,
                    onResend = vm::resend,
                    onChangeAccount = {
                        container.auth.logout()
                        backStack.resetTo(Route.Login)
                    },
                    busy = state.busy,
                    hint = if (container.isDemo) stringResource(R.string.verify_demo_hint) else null,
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
                    onLogout = {
                        container.auth.logout()
                        backStack.resetTo(Route.Login)
                    },
                )
            }
            entry<Route.PilihAnak> {
                val vm = viewModel { ChildrenViewModel(container.family) }
                ShowMessages(vm)
                val children by vm.children.collectAsStateWithLifecycle()
                var adding by rememberSaveable { mutableStateOf(false) }
                PilihAnakScreen(
                    children = children.map { ChildOption(it.id, it.name) },
                    onSelectChild = { id ->
                        // From here on this is that child's device: the accessibility service
                        // (child/monitor) checks pages for them while their Savior is on.
                        container.session.setRole(DeviceRole.ChildDevice(id))
                        backStack.resetTo(Route.Savior(id))
                    },
                    onAddChild = { adding = true },
                )
                if (adding) {
                    ChildFormDialog(
                        isEdit = false,
                        initialName = "",
                        initialBirthDate = null,
                        initialGender = Gender.Male,
                        onSave = { name, birthDate, gender -> vm.save(null, name, birthDate, gender) { adding = false } },
                        onDismiss = { adding = false },
                    )
                }
            }

            // Child device

            entry<Route.Savior> { route ->
                val vm = viewModel { SaviorViewModel(container.family, route.childId) }
                ShowMessages(vm)
                val child by vm.child.collectAsStateWithLifecycle()
                val active = child?.saviorActive == true
                SaviorScreen(isActive = active, onToggle = { vm.setActive(!active) })
            }
            entry<Route.ContentBlocked> {
                ContentBlockedScreen(onClose = { backStack.pop() })
            }

            // Parent tabs

            entry<Route.Home> {
                var selectedChildId by rememberSaveable { mutableStateOf<String?>(null) }
                var period by rememberSaveable { mutableIntStateOf(0) }
                var confirmingId by rememberSaveable { mutableStateOf<String?>(null) }
                val activities = repository.activitiesOf(selectedChildId)
                HomeScreen(
                    parentName = repository.parent.name.substringBefore(' '),
                    dateText = todayText(),
                    children = repository.children.map { it.name },
                    selectedChild = repository.child(selectedChildId.orEmpty())?.name,
                    onChildSelect = { name -> selectedChildId = repository.children.firstOrNull { it.name == name }?.id },
                    summary = repository.summaryOf(activities),
                    periodIndex = period,
                    onPeriodSelect = { period = it },
                    activities = activities,
                    onActivityLockClick = { confirmingId = it.id },
                    lockConfirmation = activities.firstOrNull { it.id == confirmingId },
                    onLockConfirm = {
                        repository.toggleActivityLock(it.id)
                        confirmingId = null
                    },
                    onLockDismiss = { confirmingId = null },
                    onNotificationsClick = { backStack.navigate(Route.Notifikasi) },
                    onTabSelect = onTabSelect,
                )
            }
            entry<Route.DataAnak> {
                DataAnakScreen(
                    children = repository.children,
                    onEditChild = { comingSoon() },
                    onOpenReport = { backStack.navigate(Route.LaporanAktivitas(it.id)) },
                    onAddChild = comingSoon,
                    onTabSelect = onTabSelect,
                )
            }
            entry<Route.Profil> {
                ProfilScreen(
                    profile = repository.parent,
                    onEditProfile = comingSoon,
                    onSettingClick = { setting ->
                        when (setting) {
                            ProfilSetting.IzinBlokir -> backStack.navigate(Route.IzinBlokir)
                            ProfilSetting.Notifikasi -> backStack.navigate(Route.Notifikasi)
                            ProfilSetting.UbahKataSandi, ProfilSetting.PusatBantuan -> comingSoon()
                        }
                    },
                    onLogout = {
                        container.auth.logout()
                        backStack.resetTo(Route.Login)
                    },
                    onTabSelect = onTabSelect,
                )
            }

            // Parent: pushed screens

            entry<Route.Notifikasi> {
                NotifikasiScreen(
                    requests = repository.requests,
                    history = repository.history,
                    onBlock = { repository.decide(it.id, AccessDecision.Blocked) },
                    onAllow = { repository.decide(it.id, AccessDecision.Allowed) },
                    onBack = { backStack.pop() },
                    onOpen = { backStack.navigate(Route.LakukanTindakan(it.id)) },
                )
            }
            entry<Route.LakukanTindakan> { route ->
                val request = repository.request(route.requestId)
                if (request == null) {
                    LaunchedEffect(Unit) { backStack.pop() }
                } else {
                    LakukanTindakanScreen(
                        childName = request.childName,
                        domain = request.site,
                        onBlockAccess = {
                            repository.decide(request.id, AccessDecision.Blocked)
                            backStack.pop()
                        },
                        onAllowAccess = {
                            repository.decide(request.id, AccessDecision.Allowed)
                            backStack.pop()
                        },
                        onOpenBlockedList = { backStack.navigate(Route.IzinBlokir) },
                    )
                }
            }
            entry<Route.LaporanAktivitas> { route ->
                var period by rememberSaveable { mutableIntStateOf(0) }
                val report = repository.reportFor(route.childId, period)
                LaporanAktivitasScreen(
                    periodIndex = period,
                    onPeriodSelect = { period = it },
                    visited = report.visited,
                    blocked = report.blocked,
                    total = report.total,
                    daily = report.daily,
                    categories = report.categories,
                    onBack = { backStack.pop() },
                )
            }
            entry<Route.IzinBlokir> {
                var query by rememberSaveable { mutableStateOf("") }
                var tab by rememberSaveable { mutableIntStateOf(IzinBlokirTabAll) }
                val children = repository.children
                IzinBlokirScreen(
                    scopeTitle = stringResource(R.string.nav_all_children),
                    scopeDetail = children.joinToString(" · ") { "${it.name} (${it.ageText})" },
                    appliesTo = children.joinToString(" dan ") { it.name },
                    query = query,
                    onQueryChange = { query = it },
                    tabIndex = tab,
                    onTabSelect = { tab = it },
                    rules = repository.rules,
                    onToggleRule = { repository.toggleRule(it.id) },
                    onAddRule = comingSoon,
                    onScopeClick = comingSoon,
                    onBack = { backStack.pop() },
                )
            }
        },
    )
}

private val IndonesianDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id-ID"))

/** "Minggu, 8 November 2026". */
private fun todayText(): String = LocalDate.now().format(IndonesianDate)

/** Shows a ViewModel's one-off messages as toasts while its screen is shown. */
@Composable
private fun ShowMessages(vm: MessageViewModel) {
    val context = LocalContext.current
    LaunchedEffect(vm) {
        vm.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
}
