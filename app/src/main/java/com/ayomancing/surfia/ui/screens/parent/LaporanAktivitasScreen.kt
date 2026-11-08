package com.ayomancing.surfia.ui.screens.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.BackHeader
import com.ayomancing.surfia.ui.components.PeriodOptions
import com.ayomancing.surfia.ui.components.SegmentedTabs
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** Baseline under the daily chart (Figma #BBBBBB, 0.8dp; not in the theme). */
private val ChartBaseline = Color(0xFFBBBBBB)

/** Height of the tallest bar of the daily chart (Figma: 80dp for the busiest day). */
private val MaxBarHeight = 80.dp

/** Bars of days with no negative content still show as a thin 2dp line. */
private val MinBarHeight = 2.dp

/** Negative content found on one day of the week, e.g. `DailyCount("Kam", 4)`. */
data class DailyCount(val dayLabel: String, val count: Int)

/** How bad a content category is; picks the color of its bar. */
enum class CategorySeverity { High, Medium, Low }

/** One row of "Kategori Terbanyak": a category and its share of the flagged content. */
data class CategoryShare(val name: String, val percent: Int, val severity: CategorySeverity)

@Composable
private fun CategorySeverity.color(): Color = when (this) {
    CategorySeverity.High -> SurfiaTheme.colors.blocked.main
    CategorySeverity.Medium -> SurfiaTheme.colors.saviorOff.main
    CategorySeverity.Low -> SurfiaTheme.colors.saviorOn.main
}

/**
 * Laporan Aktifitas (Figma 280:643): the activity report of a child. A blue back header,
 * the period tabs (Semua / Harian / Bulanan), three stat tiles (visited, blocked, total),
 * the "Konten Negatif per Hari" bar chart, where the busiest day is red, and the
 * "Kategori Terbanyak" bars. The content scrolls on short screens.
 */
@Composable
fun LaporanAktivitasScreen(
    periodIndex: Int,
    onPeriodSelect: (Int) -> Unit,
    visited: Int,
    blocked: Int,
    total: Int,
    daily: List<DailyCount>,
    categories: List<CategoryShare>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        BackHeader(title = stringResource(R.string.laporan_title), onBack = onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 23.dp, end = 28.dp, top = 40.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(25.dp),
        ) {
            SegmentedTabs(
                options = PeriodOptions,
                selectedIndex = periodIndex,
                onSelect = onPeriodSelect,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                StatTile(stringResource(R.string.laporan_visited), visited, Modifier.weight(1f))
                StatTile(stringResource(R.string.laporan_blocked), blocked, Modifier.weight(1f))
                StatTile(stringResource(R.string.laporan_total), total, Modifier.weight(1f))
            }
            DailyChart(daily)
            CategoryList(categories)
        }
    }
}

/** White 73dp tile with a small label over a big number. */
@Composable
private fun StatTile(label: String, value: Int, modifier: Modifier = Modifier) {
    Column(
        modifier
            .height(73.dp)
            .clip(MaterialTheme.shapes.small)
            .background(Color.White)
            .border(1.dp, SurfiaTheme.colors.segmentBorder, MaterialTheme.shapes.small)
            .padding(top = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = ArimoStyles.caption, color = Color.Black)
        Spacer(Modifier.height(8.dp))
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, lineHeight = 21.sp),
            color = Color.Black,
        )
    }
}

private val SectionTitleStyle = ArimoStyles.body.copy(fontSize = 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold)

/**
 * Bar chart of negative content per day. Bars scale to the busiest day (80dp); the busiest
 * day's bar and number are red, the others white with grey numbers. Day names sit under a
 * thin grey baseline.
 */
@Composable
private fun DailyChart(daily: List<DailyCount>) {
    val maxCount = daily.maxOfOrNull { it.count } ?: 0
    val valueStyle = MaterialTheme.typography.bodySmall
    // TalkBack reads the chart as one "Sen: 1, Sel: 2, …" sentence instead of two loose rows.
    val chartDescription = daily.map { stringResource(R.string.laporan_day_value_cd, it.dayLabel, it.count) }
        .joinToString(", ")
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.laporan_daily_title), style = SectionTitleStyle, color = Color.Black)
        Spacer(Modifier.height(17.dp))
        Column(
            Modifier
                .padding(start = 6.dp, end = 6.dp)
                .clearAndSetSemantics { contentDescription = chartDescription },
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                daily.forEach { day ->
                    val isMax = maxCount > 0 && day.count == maxCount
                    val barHeight = if (maxCount > 0) {
                        (MaxBarHeight * (day.count.toFloat() / maxCount)).coerceAtLeast(MinBarHeight)
                    } else {
                        MinBarHeight
                    }
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = day.count.toString(),
                            style = if (isMax) valueStyle.copy(fontWeight = FontWeight.Bold) else valueStyle,
                            color = if (isMax) SurfiaTheme.colors.blocked.main else SurfiaTheme.colors.textStrong,
                        )
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(barHeight)
                                .background(if (isMax) SurfiaTheme.colors.blocked.main else Color.White),
                        )
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.8.dp)
                    .background(ChartBaseline),
            )
            Spacer(Modifier.height(1.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                daily.forEach { day ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(day.dayLabel, style = valueStyle, color = Color.Black)
                    }
                }
            }
        }
    }
}

/**
 * "Kategori Terbanyak": one row per category with its name, a rounded 12dp bar and the
 * percentage. The largest category fills the bar track; the others scale to it.
 */
@Composable
private fun CategoryList(categories: List<CategoryShare>) {
    val maxPercent = categories.maxOfOrNull { it.percent } ?: 0
    val rowTextStyle = ArimoStyles.body.copy(fontSize = 13.sp, lineHeight = 15.sp)
    Column(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.laporan_category_title), style = SectionTitleStyle, color = Color.Black)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
            categories.forEach { category ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        text = category.name,
                        style = rowTextStyle,
                        color = Color.Black,
                        maxLines = 1,
                        modifier = Modifier.width(79.dp),
                    )
                    Box(Modifier.weight(1f)) {
                        val fraction = if (maxPercent > 0) category.percent.toFloat() / maxPercent else 0f
                        Box(
                            Modifier
                                .widthIn(min = 16.dp)
                                .fillMaxWidth(fraction)
                                .height(12.dp)
                                .clip(CircleShape)
                                .background(category.severity.color()),
                        )
                    }
                    Text(
                        text = stringResource(R.string.laporan_percent, category.percent),
                        style = rowTextStyle,
                        color = Color.Black,
                        maxLines = 1,
                        modifier = Modifier.width(45.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Laporan Aktifitas", widthDp = 412, heightDp = 917)
@Composable
private fun LaporanAktivitasScreenPreview() {
    SurfiaTheme {
        LaporanAktivitasScreen(
            periodIndex = 0,
            onPeriodSelect = {},
            visited = 67,
            blocked = 47,
            total = 100,
            daily = listOf(
                DailyCount("Sen", 1),
                DailyCount("Sel", 2),
                DailyCount("Rab", 0),
                DailyCount("Kam", 4),
                DailyCount("Jum", 1),
                DailyCount("Sab", 0),
                DailyCount("Min", 1),
            ),
            categories = listOf(
                CategoryShare("Pornografi", 70, CategorySeverity.High),
                CategoryShare("Kekerasan", 28, CategorySeverity.Medium),
                CategoryShare("Pendidikan", 2, CategorySeverity.Low),
            ),
            onBack = {},
        )
    }
}
