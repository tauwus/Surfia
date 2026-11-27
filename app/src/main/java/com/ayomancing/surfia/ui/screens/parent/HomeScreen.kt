package com.ayomancing.surfia.ui.screens.parent

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.SurfiaBottomNav
import com.ayomancing.surfia.ui.components.SurfiaTab
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** Numbers of the "Ringkasan Bulanan" card. */
data class HomeSummary(
    val positivePercent: Int,
    val positiveCount: Int,
    val negativeCount: Int,
)

/** One row of the activity list: a visited site, when, its sentiment and whether it is locked. */
data class ActivityItem(
    val id: String,
    val domain: String,
    val time: String,
    val isPositive: Boolean,
    val isBlocked: Boolean,
    /** Shown as a compact badge when "Semua anak" is selected. */
    val childName: String? = null,
)

/** Bell button background (Figma: #D9D9D9 at 12% on the blue header; not in the theme). */
private val BellButtonColor = Color(0xFFD9D9D9).copy(alpha = 0.12f)

/** Dropdown pill fill (Figma: white at 12%). */
private val PillFillColor = Color.White.copy(alpha = 0.12f)

/** Date under the greeting (Figma: white at 70%). */
private val DateColor = Color.White.copy(alpha = 0.7f)

/** Modal scrim behind the lock confirmation (Figma: black at 53%). */
private val ScrimColor = Color.Black.copy(alpha = 0.53f)

/** How far the summary card hangs below the blue header (Figma: card ends at 354, blue at 258). */
private val CardOverhang = 96.dp

private val PeriodLabels = listOf(R.string.home_period_all, R.string.home_period_daily, R.string.home_period_monthly)

/**
 * Home of the parent app (Figma 280:960, 280:1174, 280:1067, 280:1988).
 *
 * A blue header with the greeting, date, bell and the "Nama anak ditinjau" dropdown; a white
 * summary card overlapping the header; Semua/Harian/Bulanan text tabs over a line; the list
 * of visited sites with a lock button each; the bottom bar with Home selected.
 *
 * Tapping a lock calls [onActivityLockClick]; the caller then passes that item as
 * [lockConfirmation] to show the confirmation dialog over the dimmed screen (Figma 280:1174).
 * After [onLockConfirm] the caller updates the item's `isBlocked` (Figma 280:1067 / 280:1988).
 */
@Composable
fun HomeScreen(
    parentName: String,
    dateText: String,
    children: List<String>,
    selectedChild: String?,
    onChildSelect: (String?) -> Unit,
    summary: HomeSummary,
    periodIndex: Int,
    onPeriodSelect: (Int) -> Unit,
    activities: List<ActivityItem>,
    onActivityLockClick: (ActivityItem) -> Unit,
    lockConfirmation: ActivityItem?,
    onLockConfirm: (ActivityItem) -> Unit,
    onLockDismiss: () -> Unit,
    onNotificationsClick: () -> Unit,
    onTabSelect: (SurfiaTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(Color.White)) {
        val behindDialog = if (lockConfirmation != null) Modifier.clearAndSetSemantics {} else Modifier
        Column(Modifier.fillMaxSize().then(behindDialog)) {
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                item {
                    HomeHeader(
                        parentName = parentName,
                        dateText = dateText,
                        children = children,
                        selectedChild = selectedChild,
                        onChildSelect = onChildSelect,
                        summary = summary,
                        onNotificationsClick = onNotificationsClick,
                    )
                }
                item {
                    Spacer(Modifier.height(12.dp))
                    PeriodTabs(selectedIndex = periodIndex, onSelect = onPeriodSelect)
                    Spacer(Modifier.height(35.dp))
                }
                items(activities, key = { it.id }) { activity ->
                    ActivityRow(item = activity, onLockClick = { onActivityLockClick(activity) })
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
            SurfiaBottomNav(selected = SurfiaTab.Home, onSelect = onTabSelect)
        }

        if (lockConfirmation != null) {
            LockConfirmationDialog(
                item = lockConfirmation,
                onConfirm = { onLockConfirm(lockConfirmation) },
                onDismiss = onLockDismiss,
            )
        }
    }
}

/**
 * The blue top (258dp in Figma, plus the status bar) with the summary card hanging 96dp below it.
 * Figma: greeting at 29dp/33dp, bell button 34dp at 23dp from the right, label and pill at 26dp.
 */
@Composable
private fun HomeHeader(
    parentName: String,
    dateText: String,
    children: List<String>,
    selectedChild: String?,
    onChildSelect: (String?) -> Unit,
    summary: HomeSummary,
    onNotificationsClick: () -> Unit,
) {
    val blue = MaterialTheme.colorScheme.primary
    val borderColor = SurfiaTheme.colors.strokeCic
    Box(Modifier.fillMaxWidth()) {
        // Blue background with a 1dp bottom border, stopping where the card overhang begins.
        Box(
            Modifier
                .matchParentSize()
                .padding(bottom = CardOverhang)
                .drawBehind {
                    drawRect(blue)
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(borderColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 33.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 29.dp, end = 23.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_greeting, parentName),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(text = dateText, style = MaterialTheme.typography.bodySmall, color = DateColor)
                }
                Box(
                    Modifier
                        .padding(top = 1.dp)
                        .size(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(BellButtonColor)
                        .clickable(role = Role.Button, onClick = onNotificationsClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_bell),
                        contentDescription = stringResource(R.string.home_notifications),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.height(43.dp))
            Text(
                text = stringResource(R.string.home_child_label),
                style = ArimoStyles.field.copy(fontWeight = FontWeight.Bold, lineHeight = 17.sp),
                color = Color.White,
                modifier = Modifier.padding(horizontal = 26.dp),
            )
            Spacer(Modifier.height(7.dp))
            ChildDropdown(
                children = children,
                selectedChild = selectedChild,
                onChildSelect = onChildSelect,
                modifier = Modifier.padding(horizontal = 26.dp),
            )
            Spacer(Modifier.height(16.dp))
            SummaryCard(summary = summary, modifier = Modifier.padding(horizontal = 26.dp))
        }
    }
}

/** 45dp pill (white 12% fill, white outline, 15dp corners) opening a menu of "Semua" + children. */
@Composable
private fun ChildDropdown(
    children: List<String>,
    selectedChild: String?,
    onChildSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val allLabel = stringResource(R.string.home_child_all)
    val shape = RoundedCornerShape(15.dp)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(45.dp)
                .clip(shape)
                .background(PillFillColor)
                .border(1.dp, Color.White, shape)
                .clickable(role = Role.DropdownList, onClickLabel = stringResource(R.string.home_child_picker)) {
                    expanded = true
                }
                .padding(start = 18.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedChild ?: allLabel,
                style = ArimoStyles.field,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_down),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 200.dp),
        ) {
            val options: List<String?> = listOf(null) + children
            options.forEach { child ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = child ?: allLabel,
                            style = ArimoStyles.field,
                            color = if (child == selectedChild) MaterialTheme.colorScheme.primary else Color.Black,
                        )
                    },
                    onClick = {
                        expanded = false
                        onChildSelect(child)
                    },
                )
            }
        }
    }
}

/**
 * White card, 1dp #AEB8C5 border, 15dp corners, 154dp tall: title, three stat columns
 * (Persentase black, Positif green, Negatif red) and a sentence.
 */
@Composable
private fun SummaryCard(summary: HomeSummary, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(15.dp)
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 17.sp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, SurfiaTheme.colors.strokeCic, shape)
            .padding(start = 17.dp, end = 17.dp, top = 22.dp, bottom = 11.dp),
    ) {
        Text(stringResource(R.string.home_summary_title), style = bodyStyle, color = Color.Black)
        Spacer(Modifier.height(27.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp)) {
            SummaryStat(
                label = R.string.home_summary_percentage,
                value = stringResource(R.string.home_summary_percent_value, summary.positivePercent),
                valueColor = Color.Black,
            )
            SummaryStat(
                label = R.string.home_summary_positive,
                value = summary.positiveCount.toString(),
                valueColor = SurfiaTheme.colors.saviorOn.main,
            )
            SummaryStat(
                label = R.string.home_summary_negative,
                value = summary.negativeCount.toString(),
                valueColor = SurfiaTheme.colors.blocked.main,
            )
        }
        Spacer(Modifier.height(21.dp))
        Text(
            text = stringResource(R.string.home_summary_sentence, summary.positivePercent),
            style = bodyStyle,
            color = Color.Black,
        )
    }
}

@Composable
private fun RowScope.SummaryStat(
    @StringRes label: Int,
    value: String,
    valueColor: Color,
) {
    Column(
        Modifier.weight(1f),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = Color.Black)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 21.sp),
            color = valueColor,
        )
    }
}

/**
 * Semua / Harian / Bulanan as plain 14sp text tabs (49dp tall, 24dp apart) over a 2dp #AEB8C5
 * line. Figma doesn't mark the selected tab; here a primary-blue segment of the line does.
 */
@Composable
private fun PeriodTabs(selectedIndex: Int, onSelect: (Int) -> Unit) {
    val gap = Arrangement.spacedBy(24.dp)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(49.dp)
                .selectableGroup(),
            horizontalArrangement = gap,
        ) {
            PeriodLabels.forEachIndexed { index, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = index == selectedIndex,
                            role = Role.Tab,
                            onClick = { onSelect(index) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = Color.Black)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(SurfiaTheme.colors.strokeCic),
            horizontalArrangement = gap,
        ) {
            PeriodLabels.indices.forEach { index ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (index == selectedIndex) MaterialTheme.colorScheme.primary else Color.Transparent),
                )
            }
        }
    }
}

/**
 * One activity: 33dp sentiment circle (smile on the positive tint, frown on the negative tint),
 * domain (Inter semibold 12) over time (10sp grey), and a 19dp lock icon. 72dp tall, 5dp apart.
 */
@Composable
private fun ActivityRow(item: ActivityItem, onLockClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 23.dp, end = 23.dp, bottom = 5.dp)
            .height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Box(
            Modifier
                .size(33.dp)
                .clip(CircleShape)
                .background(if (item.isPositive) SurfiaTheme.colors.positiveTint else SurfiaTheme.colors.negativeTint),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(if (item.isPositive) R.drawable.home_ic_smile else R.drawable.home_ic_frown),
                contentDescription = stringResource(
                    if (item.isPositive) R.string.home_content_positive else R.string.home_content_negative,
                ),
                tint = Color.Unspecified,
                modifier = Modifier.size(width = 23.dp, height = 24.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = item.domain,
                style = MaterialTheme.typography.titleSmall,
                color = Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.time,
                    style = MaterialTheme.typography.labelSmall,
                    color = SurfiaTheme.colors.textHint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!item.childName.isNullOrBlank()) {
                    Text(
                        text = item.childName,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .background(SurfiaTheme.colors.cardInCard, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        // 19dp icon with a 40dp round touch area that doesn't move it.
        Box(Modifier.size(19.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .requiredSize(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onLockClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(
                        if (item.isBlocked) R.drawable.home_ic_lock_keyhole else R.drawable.home_ic_lock_open,
                    ),
                    contentDescription = stringResource(
                        if (item.isBlocked) R.string.home_unlock_site else R.string.home_lock_site,
                        item.domain,
                    ),
                    tint = Color.Unspecified,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

/**
 * "Block website confirmation" (Figma 280:1282): black 53% scrim over the whole screen, a white
 * 267dp card with 3dp corners, a "!" in a grey circle, title, grey message, "Batal" text button
 * and blue "Konfirmasi" button. Tapping the scrim or pressing back dismisses it.
 * Figma only has the locking text; an already locked site gets matching unlock text.
 */
@Composable
private fun LockConfirmationDialog(item: ActivityItem, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    val primary = MaterialTheme.colorScheme.primary
    val title = stringResource(if (item.isBlocked) R.string.home_unlock_title else R.string.home_lock_title)
    Box(
        Modifier
            .fillMaxSize()
            .semantics { paneTitle = title }
            .background(ScrimColor)
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(267.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White)
                .clickable(interactionSource = null, indication = null, onClick = {})
                .padding(horizontal = 15.dp, vertical = 35.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(SurfiaTheme.colors.screenBackground),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "!",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 26.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    color = primary,
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, lineHeight = 18.9.sp),
                color = Color.Black,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(if (item.isBlocked) R.string.home_unlock_message else R.string.home_lock_message),
                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp),
                color = SurfiaTheme.colors.textHint,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            ) {
                Box(
                    Modifier
                        .size(width = 84.dp, height = 32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.home_dialog_cancel), style = MaterialTheme.typography.labelSmall, color = primary)
                }
                Box(
                    Modifier
                        .size(width = 94.dp, height = 32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(primary)
                        .clickable(role = Role.Button, onClick = onConfirm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.home_dialog_confirm), style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }
    }
}

// Previews. Sample domains are neutral stand-ins for the design's sample sites.

private val PreviewSummary = HomeSummary(positivePercent = 67, positiveCount = 67, negativeCount = 47)

private fun previewActivities(thirdBlocked: Boolean) = listOf(
    ActivityItem("1", "www.wikipedia.com", "Senin, 12 Oktober 2026 10:27 WIB", isPositive = true, isBlocked = false),
    ActivityItem("2", "www.youtube.com", "Jumat, 9 Oktober 2026 20:30 WIB", isPositive = true, isBlocked = false),
    ActivityItem("3", "situs-judi.example", "Minggu, 27 September 2026 02:00 WIB", isPositive = false, isBlocked = thirdBlocked),
    ActivityItem("4", "konten-dewasa.example", "Rabu, 16 September 2026 22:22 WIB", isPositive = false, isBlocked = true),
    ActivityItem("5", "taruhan-bola.example", "Selasa, 25 Agustus 2026 16:45 WIB", isPositive = false, isBlocked = true),
)

@Composable
private fun HomePreviewContent(
    activities: List<ActivityItem>,
    lockConfirmation: ActivityItem? = null,
    selectedChild: String? = null,
) {
    SurfiaTheme {
        HomeScreen(
            parentName = "Naruto",
            dateText = "Jumat, 16 Oktober 2026",
            children = listOf("Boruto", "Himawari"),
            selectedChild = selectedChild,
            onChildSelect = {},
            summary = PreviewSummary,
            periodIndex = 0,
            onPeriodSelect = {},
            activities = activities,
            onActivityLockClick = {},
            lockConfirmation = lockConfirmation,
            onLockConfirm = {},
            onLockDismiss = {},
            onNotificationsClick = {},
            onTabSelect = {},
        )
    }
}

@Preview(name = "Home (280:960)", widthDp = 412, heightDp = 917)
@Composable
private fun HomeScreenPreview() {
    HomePreviewContent(activities = previewActivities(thirdBlocked = false))
}

@Preview(name = "Home, lock confirmation (280:1174)", widthDp = 412, heightDp = 917)
@Composable
private fun HomeScreenLockDialogPreview() {
    val activities = previewActivities(thirdBlocked = false)
    HomePreviewContent(activities = activities, lockConfirmation = activities[2])
}

@Preview(name = "Home, site locked (280:1067 / 280:1988)", widthDp = 412, heightDp = 917)
@Composable
private fun HomeScreenLockedPreview() {
    HomePreviewContent(activities = previewActivities(thirdBlocked = true))
}

@Preview(name = "Home, child selected (not in Figma)", widthDp = 412, heightDp = 917)
@Composable
private fun HomeScreenChildSelectedPreview() {
    HomePreviewContent(activities = previewActivities(thirdBlocked = true), selectedChild = "Boruto")
}
