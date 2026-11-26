package com.ayomancing.surfia.ui.dev

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import com.ayomancing.surfia.ui.components.AuthFormPreview
import com.ayomancing.surfia.ui.components.ParentChromePreview
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.ayomancing.surfia.ui.screens.child.BlockedImageCover
import com.ayomancing.surfia.ui.screens.child.ContentBlockedScreen
import com.ayomancing.surfia.ui.screens.child.PengaturanScreen
import com.ayomancing.surfia.ui.screens.child.RiwayatDay
import com.ayomancing.surfia.ui.screens.child.RiwayatScreen
import com.ayomancing.surfia.ui.screens.shared.TentangSurfiaScreen
import com.ayomancing.surfia.ui.screens.child.LakukanTindakanScreen
import com.ayomancing.surfia.ui.screens.child.SaviorScreen
import com.ayomancing.surfia.ui.screens.onboarding.ChildOption
import com.ayomancing.surfia.ui.screens.onboarding.PilihAnakScreen
import com.ayomancing.surfia.ui.screens.onboarding.PilihPenggunaScreen
import com.ayomancing.surfia.ui.screens.onboarding.LoginForm
import com.ayomancing.surfia.ui.screens.onboarding.LoginScreen
import com.ayomancing.surfia.ui.screens.onboarding.PerizinanScreen
import com.ayomancing.surfia.ui.screens.onboarding.PermissionItem
import com.ayomancing.surfia.ui.screens.onboarding.RegisterForm
import com.ayomancing.surfia.ui.screens.onboarding.RegisterScreen
import com.ayomancing.surfia.ui.screens.onboarding.WelcomeScreen
import com.ayomancing.surfia.ui.screens.parent.AccessDecision
import com.ayomancing.surfia.ui.screens.parent.AccessRequest
import com.ayomancing.surfia.ui.screens.parent.ActivityItem
import com.ayomancing.surfia.ui.screens.parent.CategoryShare
import com.ayomancing.surfia.ui.screens.parent.CategorySeverity
import com.ayomancing.surfia.ui.screens.parent.ChildProfile
import com.ayomancing.surfia.ui.screens.parent.DailyCount
import com.ayomancing.surfia.ui.screens.parent.DataAnakScreen
import com.ayomancing.surfia.ui.screens.parent.HomeScreen
import com.ayomancing.surfia.ui.screens.parent.HomeSummary
import com.ayomancing.surfia.ui.screens.parent.IzinBlokirScreen
import com.ayomancing.surfia.ui.screens.parent.IzinBlokirTabAll
import com.ayomancing.surfia.ui.screens.parent.LaporanAktivitasScreen
import com.ayomancing.surfia.ui.screens.parent.NotificationMonth
import com.ayomancing.surfia.ui.screens.parent.NotifikasiScreen
import com.ayomancing.surfia.ui.screens.parent.ParentProfile
import com.ayomancing.surfia.ui.screens.parent.ProfilScreen
import com.ayomancing.surfia.ui.screens.parent.SiteRule

/** One page of the gallery: a name and the composable it shows. */
class GalleryEntry(val name: String, val content: @Composable () -> Unit)

/**
 * Temporary launcher list of every built screen and component, so each can be opened and
 * checked on a device before real navigation exists. Back returns to the list.
 * Add an entry here for each new screen.
 */
val galleryEntries: List<GalleryEntry> = listOf(
    GalleryEntry("Welcome") { WelcomeScreen(onContinue = {}) },
    GalleryEntry("Perizinan") {
        var items by remember {
            mutableStateOf(
                listOf("Aksesibilitas", "Notifikasi", "Perangkat Admin", "Media Capture")
                    .map { PermissionItem(it, isGranted = false) },
            )
        }
        PerizinanScreen(
            permissions = items,
            onPermissionClick = { i -> items = items.mapIndexed { j, p -> if (i == j) p.copy(isGranted = !p.isGranted) else p } },
            onContinue = {},
        )
    },
    GalleryEntry("Register") {
        var form by remember { mutableStateOf(RegisterForm()) }
        RegisterScreen(form, onFormChange = { form = it }, onRegister = {}, onLogin = {}, onTermsClick = {})
    },
    GalleryEntry("Login") {
        var form by remember { mutableStateOf(LoginForm()) }
        LoginScreen(form, onFormChange = { form = it }, onLogin = {}, onForgotPassword = {}, onRegister = {})
    },
    GalleryEntry("Pilih Pengguna") { PilihPenggunaScreen(onSelectRole = {}, onLogout = {}) },
    GalleryEntry("Pilih Anak") {
        PilihAnakScreen(
            children = listOf(ChildOption("1", "Budi"), ChildOption("2", "Sari")),
            onSelectChild = {},
            onAddChild = {},
        )
    },
    GalleryEntry("Savior (tap tombolnya)") {
        var active by remember { mutableStateOf(false) }
        SaviorScreen(isActive = active, onToggle = { active = !active }, onOpenSettings = {})
    },
    GalleryEntry("Pengaturan (anak)") {
        PengaturanScreen(
            childName = "Budi",
            childAge = "6 tahun",
            appVersion = "1.0",
            onBack = {},
            onOpenRiwayat = {},
            onOpenTentang = {},
            onLogout = {},
        )
    },
    GalleryEntry("Riwayat (anak)") {
        var query by remember { mutableStateOf("") }
        val day = RiwayatDay(
            key = "today",
            title = "Hari ini · Jumat, 27 November 2026",
            items = listOf(
                ActivityItem("1", "www.wikipedia.com", "Jumat, 27 November 2026 10:27 WIB", isPositive = true, isBlocked = false),
                ActivityItem("2", "situs-judi.example", "Jumat, 27 November 2026 07:00 WIB", isPositive = false, isBlocked = true),
            ),
        )
        val shown = listOf(day.copy(items = day.items.filter { it.domain.contains(query.trim(), ignoreCase = true) }))
            .filter { it.items.isNotEmpty() }
        RiwayatScreen(query = query, onQueryChange = { query = it }, days = shown, hasHistory = true, onBack = {})
    },
    GalleryEntry("Tentang Surfia") { TentangSurfiaScreen(appVersion = "1.0", onBack = {}) },
    GalleryEntry("Konten diblokir") { ContentBlockedScreen(onClose = {}) },
    GalleryEntry("Gambar diblokir (tile di browser)") {
        Box(Modifier.fillMaxSize().background(Color(0xFF20232A)), contentAlignment = Alignment.Center) {
            BlockedImageCover(Modifier.size(200.dp, 286.dp))
        }
    },
    GalleryEntry("Lakukan Tindakan") {
        LakukanTindakanScreen(
            childName = "Budi",
            domain = "www.bonanzatoto.com",
            onBlockAccess = {},
            onAllowAccess = {},
            onOpenBlockedList = {},
        )
    },
    GalleryEntry("Home (tap gembok, pilih anak)") {
        var activities by remember {
            mutableStateOf(
                listOf(
                    ActivityItem("1", "www.wikipedia.org", "Hari ini, 09.12", isPositive = true, isBlocked = false),
                    ActivityItem("2", "www.youtube.com", "Hari ini, 08.40", isPositive = true, isBlocked = false),
                    ActivityItem("3", "situs-judi.example", "Kemarin, 21.05", isPositive = false, isBlocked = false),
                    ActivityItem("4", "konten-dewasa.example", "Kemarin, 19.30", isPositive = false, isBlocked = true),
                ),
            )
        }
        var child by remember { mutableStateOf<String?>(null) }
        var period by remember { mutableStateOf(0) }
        var confirming by remember { mutableStateOf<ActivityItem?>(null) }
        HomeScreen(
            parentName = "Naruto",
            dateText = "Minggu, 8 November 2026",
            children = listOf("Budi", "Sari"),
            selectedChild = child,
            onChildSelect = { child = it },
            summary = HomeSummary(positivePercent = 50, positiveCount = 2, negativeCount = 2),
            periodIndex = period,
            onPeriodSelect = { period = it },
            activities = activities,
            onActivityLockClick = { confirming = it },
            lockConfirmation = confirming,
            onLockConfirm = { item ->
                activities = activities.map { if (it.id == item.id) it.copy(isBlocked = !it.isBlocked) else it }
                confirming = null
            },
            onLockDismiss = { confirming = null },
            onNotificationsClick = {},
            onTabSelect = {},
        )
    },
    GalleryEntry("Notifikasi (tap Blokir/Izinkan)") {
        var requests by remember {
            mutableStateOf(listOf(AccessRequest("1", "Budi", "10.24", "www.situs-judi.example", "Perjudian")))
        }
        fun decide(r: AccessRequest, d: AccessDecision) {
            requests = requests.map { if (it.id == r.id) it.copy(decision = d) else it }
        }
        NotifikasiScreen(
            requests = requests,
            history = listOf(
                NotificationMonth(
                    "Oktober 2026",
                    listOf(AccessRequest("2", "Sari", "19.02", "www.game-online.example", "Game", AccessDecision.Allowed)),
                ),
            ),
            onBlock = { decide(it, AccessDecision.Blocked) },
            onAllow = { decide(it, AccessDecision.Allowed) },
            onBack = {},
        )
    },
    GalleryEntry("Data Anak") {
        DataAnakScreen(
            children = listOf(
                ChildProfile("1", "Budi", "6 tahun", "Laki-laki", "12 Maret 2020", isProtected = true),
                ChildProfile("2", "Sari", "7 tahun", "Perempuan", "3 Juli 2019", isProtected = false),
            ),
            onEditChild = {},
            onOpenReport = {},
            onAddChild = {},
            onTabSelect = {},
        )
    },
    GalleryEntry("Profil") {
        ProfilScreen(
            profile = ParentProfile("Naruto Uzumaki", "naruto@gmail.com", "0812 3456 7890", childCount = 2),
            onEditProfile = {},
            onSettingClick = {},
            onLogout = {},
            onTabSelect = {},
        )
    },
    GalleryEntry("Laporan Aktifitas") {
        var period by remember { mutableStateOf(0) }
        LaporanAktivitasScreen(
            periodIndex = period,
            onPeriodSelect = { period = it },
            visited = 86,
            blocked = 14,
            total = 100,
            daily = listOf(3, 5, 2, 8, 4, 1, 6).zip(listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")) { c, d -> DailyCount(d, c) },
            categories = listOf(
                CategoryShare("Pornografi", 70, CategorySeverity.High),
                CategoryShare("Kekerasan", 28, CategorySeverity.Medium),
                CategoryShare("Pendidikan", 2, CategorySeverity.Low),
            ),
            onBack = {},
        )
    },
    GalleryEntry("Izin & Blokir (cari, tab, toggle)") {
        var query by remember { mutableStateOf("") }
        var tab by remember { mutableStateOf(IzinBlokirTabAll) }
        var rules by remember {
            mutableStateOf(
                listOf(
                    SiteRule("1", "wikipedia.org", "Edukasi", isBlocked = false),
                    SiteRule("2", "ruangguru.com", "Edukasi", isBlocked = false),
                    SiteRule("3", "situs-judi.example", "Perjudian", isBlocked = true),
                    SiteRule("4", "kasino-online.example", "Perjudian", isBlocked = true),
                ),
            )
        }
        IzinBlokirScreen(
            scopeTitle = "Semua anak",
            scopeDetail = "Budi (6 tahun) · Sari (7 tahun)",
            appliesTo = "semua anak",
            query = query,
            onQueryChange = { query = it },
            tabIndex = tab,
            onTabSelect = { tab = it },
            rules = rules,
            onToggleRule = { r -> rules = rules.map { if (it.id == r.id) it.copy(isBlocked = !it.isBlocked) else it } },
            onAddRule = {},
            onScopeClick = {},
            onBack = {},
        )
    },
    GalleryEntry("Komponen: form auth") { AuthFormPreview() },
    GalleryEntry("Komponen: header, tab, bottom nav") { ParentChromePreview() },
)

@Composable
fun DevGallery() {
    var openName by rememberSaveable { mutableStateOf<String?>(null) }
    val open = galleryEntries.firstOrNull { it.name == openName }

    if (open != null) {
        BackHandler { openName = null }
        Box(Modifier.fillMaxSize()) { open.content() }
        return
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding()) {
        item {
            Text("Surfia · galeri layar", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(20.dp))
        }
        items(galleryEntries, key = { it.name }) { entry ->
            Text(
                entry.name,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .clickable { openName = entry.name }
                    .padding(horizontal = 20.dp, vertical = 16.dp)
                    .fillMaxSize(),
            )
            HorizontalDivider()
        }
    }
}
