package com.ayomancing.surfia.ui.screens.parent

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.BackHeader
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** The 2dp line between the latest requests and the month list (Figma #D9D9D9; not in the theme). */
private val SectionDividerColor = Color(0xFFD9D9D9)

/** What the parent decided about a request. Pending requests show active Blokir/Izinkan buttons. */
enum class AccessDecision { Pending, Blocked, Allowed }

/** A child's attempt to open a flagged website, waiting for (or already given) a decision. */
data class AccessRequest(
    val id: String,
    val childName: String,
    val time: String,
    val site: String,
    val category: String,
    val decision: AccessDecision = AccessDecision.Pending,
)

/** One month of past requests, under a heading such as "Oktober 2026". */
data class NotificationMonth(
    val label: String,
    val requests: List<AccessRequest>,
)

/**
 * Notifikasi (Figma 280:908 and 280:1962): the parent's list of website access requests.
 *
 * At the top are the latest requests ([requests]). A pending one has an amber left edge and
 * active red "Blokir" / green "Izinkan" buttons (280:908). Once the parent has decided, the card
 * stays with an edge in the decision's color (red for blocked, green for allowed) and both
 * buttons greyed out (280:1962). Below a divider, [history] lists older requests by month.
 */
@Composable
fun NotifikasiScreen(
    requests: List<AccessRequest>,
    history: List<NotificationMonth>,
    onBlock: (AccessRequest) -> Unit,
    onAllow: (AccessRequest) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Tapping a still pending card opens its details (Lakukan Tindakan); null = not tappable. */
    onOpen: ((AccessRequest) -> Unit)? = null,
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Column(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        BackHeader(title = stringResource(R.string.notifikasi_title), onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 20.dp, bottom = 20.dp + navBarBottom),
        ) {
            items(requests, key = { "latest-${it.id}" }) { request ->
                AccessRequestCard(
                    request = request,
                    onBlock = { onBlock(request) },
                    onAllow = { onAllow(request) },
                    onOpen = onOpen?.let { open -> { open(request) } },
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (requests.isNotEmpty() && history.isNotEmpty()) {
                item(key = "divider") {
                    // Figma: 20dp below the card, full width, 2dp thick.
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp),
                        thickness = 2.dp,
                        color = SectionDividerColor,
                    )
                }
            }
            history.forEachIndexed { index, month ->
                item(key = "month-$index-${month.label}") {
                    Text(
                        text = month.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SurfiaTheme.colors.textStrong,
                        modifier = Modifier.padding(start = 23.dp, top = 19.dp, bottom = 12.dp),
                    )
                }
                items(month.requests, key = { "history-${it.id}" }) { request ->
                    AccessRequestCard(
                        request = request,
                        onBlock = { onBlock(request) },
                        onAllow = { onAllow(request) },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
            }
        }
    }
}

/**
 * Request card: white, 11dp corners, over a colored layer that peeks out 6dp on the left
 * (Figma: two 365×170 rectangles 6dp apart). Name and time, "Mencoba membuka …", the red
 * category chip, then the two 42dp buttons.
 */
@Composable
private fun AccessRequestCard(
    request: AccessRequest,
    onBlock: () -> Unit,
    onAllow: () -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
) {
    val colors = SurfiaTheme.colors
    val shape = RoundedCornerShape(11.dp)
    val edgeColor = when (request.decision) {
        AccessDecision.Pending -> colors.accentAmber
        AccessDecision.Blocked -> colors.blocked.main
        AccessDecision.Allowed -> colors.saviorOn.main
    }
    val pending = request.decision == AccessDecision.Pending

    Box(
        modifier
            .padding(start = 17.dp, end = 24.dp)
            .fillMaxWidth()
            .shadow(4.dp, shape)
            .background(edgeColor, shape)
            .then(
                if (onOpen != null && pending) {
                    Modifier
                        .clip(shape)
                        .clickable(onClickLabel = stringResource(R.string.notifikasi_open_cd), onClick = onOpen)
                } else {
                    Modifier
                },
            ),
    ) {
        Column(
            Modifier
                .padding(start = 6.dp)
                .fillMaxWidth()
                .background(Color.White, shape)
                .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = request.childName,
                    style = ArimoStyles.label,
                    color = colors.textStrong,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = request.time,
                    style = ArimoStyles.label,
                    color = colors.textStrong,
                    maxLines = 1,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.notifikasi_request_title, request.site),
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, lineHeight = 20.sp),
                    color = colors.textStrong,
                )
                CategoryChip(request.category)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    DecisionButton(
                        text = stringResource(R.string.notifikasi_block),
                        color = colors.blocked.main,
                        enabled = pending,
                        onClick = onBlock,
                        modifier = Modifier.weight(1f),
                    )
                    DecisionButton(
                        text = stringResource(R.string.notifikasi_allow),
                        color = colors.saviorOn.main,
                        enabled = pending,
                        onClick = onAllow,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** "Kategori: Perjudian": 25dp pill, light red with a 1dp red outline, Arimo 11 red. */
@Composable
private fun CategoryChip(category: String) {
    val blocked = SurfiaTheme.colors.blocked
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier
            .height(25.dp)
            .background(blocked.container, shape)
            .border(1.dp, blocked.main, shape)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.notifikasi_category, category),
            style = ArimoStyles.small,
            color = blocked.main,
            maxLines = 1,
        )
    }
}

/**
 * Red "Blokir" / green "Izinkan": 42dp tall, 15dp corners, Arimo bold 12 white. After a
 * decision both turn grey (Figma #AEB8C5, the theme's strokeCic) and stop responding.
 */
@Composable
private fun DecisionButton(
    text: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(42.dp),
        enabled = enabled,
        shape = RoundedCornerShape(15.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color.White,
            disabledContainerColor = SurfiaTheme.colors.strokeCic,
            disabledContentColor = Color.White,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(text, style = ArimoStyles.label.copy(fontWeight = FontWeight.Bold))
    }
}

// Neutral sample sites stand in for the real domains used in the design.
private val SampleRequest = AccessRequest(
    id = "1",
    childName = "Budi",
    time = "Kamis, 15 Oktober 2026 16:00",
    site = "www.situs-judi.example",
    category = "Perjudian",
)

private val SampleHistory = listOf(NotificationMonth("Oktober 2026", emptyList()))

@Preview(name = "Notifikasi - permintaan baru", widthDp = 412, heightDp = 917)
@Composable
private fun NotifikasiPendingPreview() {
    SurfiaTheme {
        NotifikasiScreen(
            requests = listOf(SampleRequest),
            history = SampleHistory,
            onBlock = {},
            onAllow = {},
            onBack = {},
        )
    }
}

@Preview(name = "Notifikasi - sudah diblokir", widthDp = 412, heightDp = 917)
@Composable
private fun NotifikasiDecidedPreview() {
    SurfiaTheme {
        NotifikasiScreen(
            requests = listOf(SampleRequest.copy(decision = AccessDecision.Blocked)),
            history = SampleHistory,
            onBlock = {},
            onAllow = {},
            onBack = {},
        )
    }
}

@Preview(name = "Notifikasi - riwayat", widthDp = 412, heightDp = 917)
@Composable
private fun NotifikasiHistoryPreview() {
    SurfiaTheme {
        NotifikasiScreen(
            requests = listOf(SampleRequest),
            history = listOf(
                NotificationMonth(
                    "Oktober 2026",
                    listOf(
                        SampleRequest.copy(
                            id = "2",
                            time = "Senin, 12 Oktober 2026 09:30",
                            site = "www.situs-dewasa.example",
                            category = "Dewasa",
                            decision = AccessDecision.Blocked,
                        ),
                        SampleRequest.copy(
                            id = "3",
                            childName = "Sari",
                            time = "Jumat, 2 Oktober 2026 19:10",
                            site = "www.game-online.example",
                            category = "Game",
                            decision = AccessDecision.Allowed,
                        ),
                    ),
                ),
            ),
            onBlock = {},
            onAllow = {},
            onBack = {},
        )
    }
}
