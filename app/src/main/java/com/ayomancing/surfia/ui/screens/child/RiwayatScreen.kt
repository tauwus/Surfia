package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.TitledBackHeader
import com.ayomancing.surfia.ui.screens.parent.ActivityItem
import com.ayomancing.surfia.ui.screens.parent.SearchField
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** One card of Riwayat: a day heading ("Hari ini · Jumat, 27 November 2026") and its visits. */
data class RiwayatDay(
    val key: String,
    val title: String,
    val items: List<ActivityItem>,
)

/**
 * Riwayat (Figma 439:139): every website visit on this child's phone, newest first, one white
 * outlined card per day under a "Telusuri Histori" search field. Read only: the rows have no
 * lock button, since the child must not unblock sites; the parent does that from Home.
 *
 * @param hasHistory false shows "nothing recorded yet" instead of "no match" when [days] is empty.
 */
@Composable
fun RiwayatScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    days: List<RiwayatDay>,
    hasHistory: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        TitledBackHeader(title = stringResource(R.string.riwayat_title), onBack = onBack)
        Box(Modifier.padding(horizontal = 20.dp)) {
            SearchField(
                query = query,
                onQueryChange = onQueryChange,
                hint = stringResource(R.string.riwayat_search_hint),
            )
        }
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(),
            // Figma: the first card 19dp under the search field, cards 19dp apart.
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 19.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp),
        ) {
            if (days.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(if (hasHistory) R.string.riwayat_no_match else R.string.riwayat_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SurfiaTheme.colors.textMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 40.dp),
                    )
                }
            }
            items(days, key = { it.key }) { day -> DayCard(day) }
        }
    }
}

/** White card, grey 1dp outline, 8dp corners: Arimo bold 14 heading over 72dp rows. */
@Composable
private fun DayCard(day: RiwayatDay) {
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White)
            .border(1.dp, SurfiaTheme.colors.strokeCic, shape)
            .padding(bottom = 5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.height(48.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text = day.title,
                style = ArimoStyles.body.copy(fontWeight = FontWeight.Bold),
                color = Color.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        day.items.forEach { HistoryRow(it) }
    }
}

/**
 * One visit: 33dp sentiment circle (smile on the positive tint, frown on the negative tint) and
 * the domain (Inter semibold 12) over the time (10sp grey). 72dp tall, 14dp side padding.
 */
@Composable
private fun HistoryRow(item: ActivityItem) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(horizontal = 14.dp),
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
            Text(
                text = item.time,
                style = MaterialTheme.typography.labelSmall,
                color = SurfiaTheme.colors.textHint,
                maxLines = 1,
            )
        }
    }
}

private val PreviewDays = listOf(
    RiwayatDay(
        key = "2026-11-27",
        title = "Hari ini · Jumat, 27 November 2026",
        items = listOf(
            ActivityItem("1", "www.wikipedia.com", "Jumat, 27 November 2026 10:27 WIB", isPositive = true, isBlocked = false),
            ActivityItem("2", "www.youtube.com", "Jumat, 27 November 2026 08:30 WIB", isPositive = true, isBlocked = false),
            ActivityItem("3", "situs-judi.example", "Jumat, 27 November 2026 07:00 WIB", isPositive = false, isBlocked = true),
        ),
    ),
    RiwayatDay(
        key = "2026-11-26",
        title = "Kemarin · Kamis, 26 November 2026",
        items = listOf(
            ActivityItem("4", "www.wikipedia.com", "Kamis, 26 November 2026 19:12 WIB", isPositive = true, isBlocked = false),
            ActivityItem("5", "konten-dewasa.example", "Kamis, 26 November 2026 16:45 WIB", isPositive = false, isBlocked = true),
        ),
    ),
)

@Preview(name = "Riwayat", widthDp = 412, heightDp = 917)
@Composable
private fun RiwayatScreenPreview() {
    SurfiaTheme {
        RiwayatScreen(query = "", onQueryChange = {}, days = PreviewDays, hasHistory = true, onBack = {})
    }
}

@Preview(name = "Riwayat kosong", widthDp = 412, heightDp = 917)
@Composable
private fun RiwayatScreenEmptyPreview() {
    SurfiaTheme {
        RiwayatScreen(query = "", onQueryChange = {}, days = emptyList(), hasHistory = false, onBack = {})
    }
}
