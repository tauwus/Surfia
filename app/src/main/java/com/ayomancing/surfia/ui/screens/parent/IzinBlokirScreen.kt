package com.ayomancing.surfia.ui.screens.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** Dark green of the "Izinkan" button (Figma #28705A; the theme only has the bright #10B981). */
private val AllowGreen = Color(0xFF28705A)

/** One website rule. The row's detail line is "Diizinkan · <category>" or "Diblokir · <category>". */
data class SiteRule(
    val id: String,
    val domain: String,
    val category: String,
    val isBlocked: Boolean,
    /** "" for the whole site; otherwise the one page this rule covers. */
    val path: String = "",
    /** Set for a blocked app: its name; [domain] is then the package name. */
    val appName: String? = null,
    val childId: String? = null,
    /** Shown as a compact badge when "Semua anak" is selected. */
    val childName: String? = null,
) {
    val isApp: Boolean get() = appName != null

    /** "contoh.com", "contoh.com/halaman" or the app's name. */
    val label: String get() = appName ?: if (path.isEmpty() || path == "/") domain else domain + path
}

/** Filter tabs, in order: "Semua", "Diizinkan", "Diblokir". */
const val IzinBlokirTabAll = 0
const val IzinBlokirTabAllowed = 1
const val IzinBlokirTabBlocked = 2

/**
 * Izin & Blokir (Figma 364:110): the parent's allow and block lists. Under the blue
 * "Profil / Izin & Blokir" header: a card choosing which children the rules apply to,
 * a search field, three filter tabs with counts, the website list (each row with a lock
 * icon, domain, status and category, and a "Blokir" or "Izinkan" button), the
 * "Tambah website" button and a note naming the children.
 *
 * [rules] is the full list. The tab counts come from it, and the list shows the rules that
 * match the selected tab ([IzinBlokirTabAll] / [IzinBlokirTabAllowed] / [IzinBlokirTabBlocked])
 * and contain [query] in their domain or category.
 *
 * @param scopeTitle who the rules are for, e.g. "Semua anak".
 * @param scopeDetail the children in that scope, e.g. "Budi (6 tahun) · Sari (7 tahun)".
 * @param appliesTo the names in the footer note, e.g. "Budi dan Sari".
 */
@Composable
fun IzinBlokirScreen(
    scopeTitle: String,
    scopeDetail: String,
    appliesTo: String,
    query: String,
    onQueryChange: (String) -> Unit,
    tabIndex: Int,
    onTabSelect: (Int) -> Unit,
    rules: List<SiteRule>,
    onToggleRule: (SiteRule) -> Unit,
    onAddRule: () -> Unit,
    onScopeClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scopeOptions: List<Pair<String?, String>> = emptyList(),
    onSelectScope: (String?) -> Unit = {},
) {
    val visibleRules = remember(rules, tabIndex, query) {
        rules.filter { rule ->
            val tabMatches = when (tabIndex) {
                IzinBlokirTabAllowed -> !rule.isBlocked
                IzinBlokirTabBlocked -> rule.isBlocked
                else -> true
            }
            val q = query.trim()
            tabMatches && (q.isEmpty() ||
                rule.label.contains(q, ignoreCase = true) ||
                rule.category.contains(q, ignoreCase = true))
        }
    }
    val blockedCount = rules.count { it.isBlocked }
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        IzinBlokirHeader(onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .imePadding(),
            contentPadding = PaddingValues(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 20.dp + navBarBottom),
        ) {
            item(key = "controls") {
                Column(
                    Modifier.padding(bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ScopeCard(
                        title = scopeTitle,
                        detail = scopeDetail,
                        options = scopeOptions,
                        onSelectScope = onSelectScope,
                        onClick = onScopeClick,
                    )
                    SearchField(query = query, onQueryChange = onQueryChange)
                    FilterTabs(
                        labels = listOf(
                            stringResource(R.string.izin_blokir_tab_all, rules.size),
                            stringResource(R.string.izin_blokir_tab_allowed, rules.size - blockedCount),
                            stringResource(R.string.izin_blokir_tab_blocked, blockedCount),
                        ),
                        selectedIndex = tabIndex,
                        onSelect = onTabSelect,
                    )
                }
            }

            if (visibleRules.isEmpty()) {
                item(key = "empty") { EmptyListCard() }
            } else {
                itemsIndexed(visibleRules, key = { _, rule -> rule.id }) { index, rule ->
                    RuleRow(
                        rule = rule,
                        shape = rowShape(index, visibleRules.size),
                        showDivider = index < visibleRules.lastIndex,
                        onToggle = { onToggleRule(rule) },
                    )
                }
            }

            item(key = "footer") {
                Column(
                    Modifier.padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    PrimaryButton(
                        text = stringResource(R.string.izin_blokir_add),
                        onClick = onAddRule,
                        height = 52.dp,
                        shape = RoundedCornerShape(8.dp),
                        textStyle = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 28.sp),
                    )
                    Text(
                        text = stringResource(R.string.izin_blokir_applies_to, appliesTo),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 18.sp),
                        color = SurfiaTheme.colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/**
 * Blue header: back arrow with the "Profil" label beside it, then the "Izin & Blokir" title.
 * Same box as `BackHeader` (20/30dp padding, 12dp gap, Arimo 24 title), which has no label.
 */
@Composable
private fun IzinBlokirHeader(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 22dp tall in the layout; the touch area is 40dp tall without moving anything.
        Box(Modifier.height(22.dp), contentAlignment = Alignment.CenterStart) {
            Row(
                Modifier
                    .requiredHeight(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onBack),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = stringResource(R.string.izin_blokir_back_cd),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(R.string.izin_blokir_back_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                )
            }
        }
        Text(stringResource(R.string.izin_blokir_title), style = ArimoStyles.heading, color = Color.White)
    }
}

/** "Atur akses untuk / Semua anak / Budi (6 tahun) · Sari (7 tahun)" with a chevron and dropdown. */
@Composable
private fun ScopeCard(
    title: String,
    detail: String,
    options: List<Pair<String?, String>>,
    onSelectScope: (String?) -> Unit,
    onClick: () -> Unit,
) {
    val colors = SurfiaTheme.colors
    val captionStyle = MaterialTheme.typography.bodySmall.copy(lineHeight = 14.sp)
    var expanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(Color.White)
                .clickable(role = Role.Button) {
                    if (options.isNotEmpty()) expanded = true else onClick()
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.izin_blokir_scope_label), style = captionStyle, color = colors.textMuted)
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = colors.textStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = detail,
                    style = captionStyle,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(R.drawable.izin_blokir_ic_chevron_down),
                contentDescription = stringResource(R.string.izin_blokir_scope_cd),
                tint = colors.textMuted,
                modifier = Modifier.size(width = 13.8.dp, height = 8.17.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                    onClick = {
                        expanded = false
                        onSelectScope(id)
                    },
                )
            }
        }
    }
}

/**
 * 44dp white field, grey outline, 8dp corners, search icon and Inter 12 text. Also used by
 * Riwayat (Figma 439:209) with its own [hint].
 */
@Composable
internal fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String = stringResource(R.string.izin_blokir_search_hint),
) {
    val colors = SurfiaTheme.colors
    val shape = RoundedCornerShape(8.dp)
    val textStyle = MaterialTheme.typography.labelMedium
    val keyboard = LocalSoftwareKeyboardController.current
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = textStyle.copy(color = colors.textStrong),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = hint },
        decorationBox = { innerField ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .background(Color.White, shape)
                    .border(1.dp, colors.strokeCic, shape)
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.izin_blokir_ic_search),
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(hint, style = textStyle, color = colors.textMuted)
                    }
                    innerField()
                }
            }
        },
    )
}

/** Three 38dp tabs 6dp apart: the selected one blue with white text, the others white. */
@Composable
private fun FilterTabs(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val isSelected = index == selectedIndex
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(shape)
                    .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.White)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = if (isSelected) Color.White else SurfiaTheme.colors.textMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The list is one white 15dp-corner card: round the top of the first row and the bottom of the last. */
private fun rowShape(index: Int, count: Int): Shape {
    val r = 15.dp
    return RoundedCornerShape(
        topStart = if (index == 0) r else 0.dp,
        topEnd = if (index == 0) r else 0.dp,
        bottomStart = if (index == count - 1) r else 0.dp,
        bottomEnd = if (index == count - 1) r else 0.dp,
    )
}

/** A 70dp website row: lock icon in a 32dp circle, domain and status, and the toggle button. */
@Composable
private fun RuleRow(rule: SiteRule, shape: Shape, showDivider: Boolean, onToggle: () -> Unit) {
    val colors = SurfiaTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(Color.White, shape),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(if (showDivider) 69.dp else 70.dp)
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .background(if (rule.isBlocked) colors.blocked.container else colors.cardInCard, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (rule.isBlocked) R.drawable.izin_blokir_ic_lock else R.drawable.izin_blokir_ic_lock_open,
                    ),
                    contentDescription = null,
                    tint = if (rule.isBlocked) colors.blocked.onContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = rule.label,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = colors.textStrong,
                    // A page rule can be long ("situs.com/artikel/…"): two lines, then "…".
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            if (rule.isBlocked) R.string.izin_blokir_status_blocked else R.string.izin_blokir_status_allowed,
                            rule.category,
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(lineHeight = 14.sp),
                        color = if (rule.isBlocked) colors.blocked.onContainer else colors.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (!rule.childName.isNullOrBlank()) {
                        Text(
                            text = rule.childName,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .background(colors.cardInCard, RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            if (rule.isBlocked) {
                RuleActionButton(
                    text = stringResource(R.string.izin_blokir_action_allow),
                    description = stringResource(R.string.izin_blokir_action_allow_cd, rule.label),
                    color = AllowGreen,
                    onClick = onToggle,
                )
            } else {
                RuleActionButton(
                    text = stringResource(R.string.izin_blokir_action_block),
                    description = stringResource(R.string.izin_blokir_action_block_cd, rule.label),
                    color = colors.blocked.onContainer,
                    onClick = onToggle,
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** 70×40 white button with a 1dp outline and Inter semibold 11 text, both in [color]. */
@Composable
private fun RuleActionButton(text: String, description: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier
            .size(width = 70.dp, height = 40.dp)
            .clip(shape)
            .background(Color.White)
            .border(1.dp, color, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, lineHeight = 16.sp),
            color = color,
            maxLines = 1,
        )
    }
}

/** Shown in place of the list when no rule matches the tab and search (not in Figma). */
@Composable
private fun EmptyListCard() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(70.dp)
            .background(Color.White, MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.izin_blokir_empty),
            style = MaterialTheme.typography.labelMedium,
            color = SurfiaTheme.colors.textMuted,
        )
    }
}

private val SampleRules = listOf(
    SiteRule("1", "wikipedia.org", "Edukasi", isBlocked = false),
    SiteRule("2", "youtube.com", "Video", isBlocked = false),
    SiteRule("3", "ruangguru.com", "Edukasi", isBlocked = false),
    SiteRule("4", "situs-judi.example", "Perjudian", isBlocked = true),
    SiteRule("5", "kasino-online.example", "Perjudian", isBlocked = true),
)

@Composable
private fun IzinBlokirPreviewContent(tabIndex: Int, query: String = "") {
    SurfiaTheme {
        IzinBlokirScreen(
            scopeTitle = "Semua anak",
            scopeDetail = "Budi (6 tahun) · Sari (7 tahun)",
            appliesTo = "Budi dan Sari",
            query = query,
            onQueryChange = {},
            tabIndex = tabIndex,
            onTabSelect = {},
            rules = SampleRules,
            onToggleRule = {},
            onAddRule = {},
            onScopeClick = {},
            onBack = {},
        )
    }
}

@Preview(name = "Izin & Blokir", widthDp = 412, heightDp = 917)
@Composable
private fun IzinBlokirScreenPreview() {
    IzinBlokirPreviewContent(tabIndex = IzinBlokirTabAll)
}

@Preview(name = "Izin & Blokir - Diblokir", widthDp = 412, heightDp = 917)
@Composable
private fun IzinBlokirScreenBlockedPreview() {
    IzinBlokirPreviewContent(tabIndex = IzinBlokirTabBlocked)
}

@Preview(name = "Izin & Blokir - no match", widthDp = 412, heightDp = 917)
@Composable
private fun IzinBlokirScreenEmptyPreview() {
    IzinBlokirPreviewContent(tabIndex = IzinBlokirTabAll, query = "tidak-ada")
}
