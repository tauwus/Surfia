package com.ayomancing.surfia.navigation

import com.ayomancing.surfia.data.model.sourceLabel
import kotlinx.coroutines.delay
import java.time.Instant
import androidx.compose.runtime.produceState
import com.ayomancing.surfia.data.model.decisionTarget
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ayomancing.surfia.BuildConfig
import com.ayomancing.surfia.R
import com.ayomancing.surfia.data.model.Decision
import com.ayomancing.surfia.data.model.Gender
import com.ayomancing.surfia.di.appContainer
import com.ayomancing.surfia.permissions.areNotificationsAllowed
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.screens.child.LakukanTindakanScreen
import com.ayomancing.surfia.ui.screens.child.DecisionScope
import com.ayomancing.surfia.ui.screens.parent.AddWebsiteDialog
import com.ayomancing.surfia.ui.screens.parent.ChildFormDialog
import com.ayomancing.surfia.ui.screens.parent.DataAnakScreen
import com.ayomancing.surfia.ui.screens.parent.EditProfileDialog
import com.ayomancing.surfia.ui.screens.parent.HomeScreen
import com.ayomancing.surfia.ui.screens.parent.IzinBlokirScreen
import com.ayomancing.surfia.ui.screens.parent.LaporanAktivitasScreen
import com.ayomancing.surfia.ui.screens.parent.NotifikasiScreen
import com.ayomancing.surfia.ui.screens.parent.ParentProfile
import com.ayomancing.surfia.ui.screens.parent.ProfilScreen
import com.ayomancing.surfia.ui.screens.parent.ProfilSetting
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import com.ayomancing.surfia.ui.viewmodel.ChildrenViewModel
import com.ayomancing.surfia.ui.viewmodel.HomeViewModel
import com.ayomancing.surfia.ui.viewmodel.IzinBlokirViewModel
import com.ayomancing.surfia.ui.viewmodel.LakukanTindakanViewModel
import com.ayomancing.surfia.ui.viewmodel.LaporanViewModel
import com.ayomancing.surfia.ui.viewmodel.NotifikasiViewModel
import com.ayomancing.surfia.ui.viewmodel.ProfilViewModel
import com.ayomancing.surfia.ui.viewmodel.ageText
import com.ayomancing.surfia.ui.viewmodel.toProfile

/*
 * Stateful routes of the parent side. Same split as OnboardingRoutes.kt: the route owns the
 * ViewModel (data from Room through FamilyRepository, choices in SavedStateHandle), the screen
 * in ui/screens/parent stays stateless, and moving between screens is reported upwards.
 */

@Composable
fun HomeRoute(onNotifications: () -> Unit, onTabSelect: (SurfiaTab) -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { HomeViewModel(createSavedStateHandle(), container.auth, container.family) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    HomeScreen(
        parentName = state.parentName,
        dateText = state.dateText,
        children = state.children,
        selectedChild = state.selectedChild,
        onChildSelect = vm::selectChild,
        summary = state.summary,
        periodIndex = state.periodIndex,
        onPeriodSelect = vm::selectPeriod,
        activities = state.activities,
        onActivityLockClick = vm::askLock,
        lockConfirmation = state.lockConfirmation,
        onLockConfirm = vm::confirmLock,
        onLockDismiss = vm::dismissLock,
        onNotificationsClick = onNotifications,
        onTabSelect = onTabSelect,
    )
}

@Composable
fun DataAnakRoute(onOpenReport: (childId: String) -> Unit, onTabSelect: (SurfiaTab) -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { ChildrenViewModel(container.family) }
    ShowMessages(vm)
    val children by vm.children.collectAsStateWithLifecycle()
    // Which dialog is open is UI state of this screen only, so it is saved with rememberSaveable.
    var adding by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val today = vm.today()
    // The protection status goes stale with time alone (no new report), so re-check every minute.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(60_000)
            value = Instant.now()
        }
    }

    DataAnakScreen(
        children = remember(children, today, now) { children.map { it.toProfile(today, now) } },
        onEditChild = { editingId = it.id },
        onOpenReport = { onOpenReport(it.id) },
        onAddChild = { adding = true },
        onTabSelect = onTabSelect,
    )

    val editing = children.firstOrNull { it.id == editingId }
    if (adding || editing != null) {
        val close = {
            adding = false
            editingId = null
        }
        ChildFormDialog(
            isEdit = editing != null,
            initialName = editing?.name.orEmpty(),
            initialBirthDate = editing?.birthDate,
            initialGender = editing?.gender ?: Gender.Male,
            onSave = { name, birthDate, gender -> vm.save(editing, name, birthDate, gender, onDone = close) },
            onDismiss = close,
        )
    }
}

@Composable
fun ProfilRoute(
    onOpenIzinBlokir: () -> Unit,
    onOpenNotifikasi: () -> Unit,
    onOpenTentang: () -> Unit,
    onLogout: () -> Unit,
    onTabSelect: (SurfiaTab) -> Unit,
) {
    val context = LocalContext.current
    val container = context.appContainer
    val vm = viewModel { ProfilViewModel(container.auth, container.family) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    val comingSoon = rememberComingSoon()
    var editing by rememberSaveable { mutableStateOf(false) }

    // The real switch lives in Android's settings; read it again whenever the screen returns.
    var notificationsOn by remember { mutableStateOf(areNotificationsAllowed(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsOn = areNotificationsAllowed(context)
        onPauseOrDispose { }
    }

    val account = state.account
    ProfilScreen(
        profile = ParentProfile(
            name = account?.name.orEmpty(),
            email = account?.email.orEmpty(),
            phone = account?.phone?.ifBlank { "-" } ?: "-",
            childCount = state.childCount,
        ),
        onEditProfile = { editing = true },
        onSettingClick = { setting ->
            when (setting) {
                ProfilSetting.IzinBlokir -> onOpenIzinBlokir()
                ProfilSetting.Notifikasi -> onOpenNotifikasi()
                ProfilSetting.UbahKataSandi -> vm.sendPasswordReset()
                ProfilSetting.PusatBantuan -> comingSoon()
                ProfilSetting.TentangSurfia -> onOpenTentang()
            }
        },
        onLogout = onLogout,
        onTabSelect = onTabSelect,
        notificationsEnabled = notificationsOn,
        appVersion = BuildConfig.VERSION_NAME,
    )

    if (editing && account != null) {
        EditProfileDialog(
            initialName = account.name,
            initialPhone = account.phone,
            onSave = { name, phone -> vm.save(name, phone) { editing = false } },
            onDismiss = { editing = false },
        )
    }
}

@Composable
fun NotifikasiRoute(onBack: () -> Unit, onOpen: (incidentId: String) -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { NotifikasiViewModel(container.family) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    NotifikasiScreen(
        requests = state.requests,
        history = state.history,
        onBlock = { vm.decide(it.id, Decision.Blocked) },
        onAllow = { vm.decide(it.id, Decision.Allowed) },
        onBack = onBack,
        onOpen = { onOpen(it.id) },
    )
}

@Composable
fun LakukanTindakanRoute(incidentId: String, onDone: () -> Unit, onOpenBlockedList: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = incidentId) { LakukanTindakanViewModel(container.family, incidentId) }
    ShowMessages(vm)
    val incident by vm.incident.collectAsStateWithLifecycle()
    val evidence by vm.evidence.collectAsStateWithLifecycle()
    val appBlocked by vm.appBlocked.collectAsStateWithLifecycle()

    val current = incident
    if (current == null) {
        // Still loading from the local database (or the incident is gone): an empty page; Back works.
        Box(Modifier.fillMaxSize().background(SurfiaTheme.colors.screenBackground))
        return
    }
    LakukanTindakanScreen(
        childName = current.childName,
        // The page itself ("contoh.com/halaman"), so the parent knows what the decision covers.
        domain = current.decisionTarget()?.let { (domain, path) -> if (path == "/") domain else domain + path }
            ?: current.sourceLabel,
        scope = when {
            current.decisionTarget() == null -> DecisionScope.App
            current.siteWide -> DecisionScope.Site
            else -> DecisionScope.Page
        },
        onBlockAccess = { vm.decide(Decision.Blocked, onDone) },
        onAllowAccess = { vm.decide(Decision.Allowed, onDone) },
        onOpenBlockedList = onOpenBlockedList,
        categoryLabel = current.category.label,
        evidence = evidence,
        onBlockApp = if (current.decisionTarget() == null && current.sourceApp != null && !appBlocked) {
            { vm.blockApp(onDone) }
        } else {
            null
        },
    )
}

@Composable
fun LaporanRoute(childId: String, onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel(key = childId) { LaporanViewModel(createSavedStateHandle(), container.family, childId) }
    ShowMessages(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    LaporanAktivitasScreen(
        periodIndex = state.periodIndex,
        onPeriodSelect = vm::selectPeriod,
        visited = state.visited,
        blocked = state.blocked,
        total = state.total,
        daily = state.daily,
        categories = state.categories,
        onBack = onBack,
        apps = state.apps,
        onAppBlockedChange = vm::setAppBlocked,
    )
}

@Composable
fun IzinBlokirRoute(onBack: () -> Unit) {
    val container = LocalContext.current.appContainer
    val vm = viewModel { IzinBlokirViewModel(container.family, createSavedStateHandle()) }
    ShowMessages(vm)
    val rules by vm.rules.collectAsStateWithLifecycle()
    val children by vm.children.collectAsStateWithLifecycle()
    val selectedChildId by vm.selectedChildId.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val tab by vm.tabIndex.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(false) }
    val today = remember { java.time.LocalDate.now() }
    val selectedChild = children.firstOrNull { it.id == selectedChildId }
    val allLabel = stringResource(R.string.nav_all_children)
    val scopeOptions = remember(children, allLabel) {
        listOf(null to allLabel) + children.map { it.id to it.name }
    }

    IzinBlokirScreen(
        scopeTitle = selectedChild?.name ?: allLabel,
        scopeDetail = if (selectedChild != null) {
            "${selectedChild.gender.label} · ${ageText(selectedChild.birthDate, today)}"
        } else {
            children.joinToString(" · ") { "${it.name} (${ageText(it.birthDate, today)})" }
        },
        appliesTo = selectedChild?.name ?: children.joinToString(" dan ") { it.name },
        query = query,
        onQueryChange = vm::onQueryChange,
        tabIndex = tab,
        onTabSelect = vm::selectTab,
        rules = rules,
        onToggleRule = vm::toggle,
        onAddRule = { adding = true },
        onScopeClick = {},
        scopeOptions = scopeOptions,
        onSelectScope = vm::selectChild,
        onBack = onBack,
    )

    if (adding) {
        AddWebsiteDialog(
            onAdd = { address, blocked -> vm.add(address, blocked) { adding = false } },
            onDismiss = { adding = false },
        )
    }
}
