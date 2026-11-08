package com.ayomancing.surfia.ui.screens.onboarding

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.AuthBackground
import com.ayomancing.surfia.ui.components.AuthCard
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme
import kotlin.math.roundToInt

/** One child profile the parent can assign to this device. */
data class ChildOption(val id: String, val name: String)

/** Border of the list's scrollbar track (Figma #D9D9D9); not in the theme palette. */
private val ScrollbarTrackBorder = Color(0xFFD9D9D9)

/** Figma shows three 40dp rows with 20dp gaps before the list scrolls. */
private val ListViewportHeight = 160.dp

/**
 * Pilih Anak (Figma 280:1427): on the auth background, a bordered white card with the title,
 * a subtitle and a scrolling list of the parent's children followed by a "Tambah Anak +" row,
 * with a thin blue scrollbar to the right of the list.
 *
 * There is no "continue" button in the design: each child row is a link, so tapping a child
 * picks it ([onSelectChild]) and the last row starts adding a new child ([onAddChild]).
 */
@Composable
fun PilihAnakScreen(
    children: List<ChildOption>,
    onSelectChild: (String) -> Unit,
    onAddChild: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AuthBackground(modifier) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .padding(horizontal = 27.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                PilihAnakCard(
                    children = children,
                    onSelectChild = onSelectChild,
                    onAddChild = onAddChild,
                )
            }
        }
    }
}

@Composable
private fun PilihAnakCard(
    children: List<ChildOption>,
    onSelectChild: (String) -> Unit,
    onAddChild: () -> Unit,
) {
    // Figma: 358×317 card at y = 300 (vertically centered), title 40dp below its top.
    AuthCard(
        bordered = true,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.pilih_anak_title),
            style = ArimoStyles.button,
            color = Color.Black,
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = stringResource(R.string.pilih_anak_subtitle),
            style = ArimoStyles.caption,
            color = Color.Black,
        )
        Spacer(Modifier.height(40.dp))

        val listState = rememberScrollState()
        // Rows start 29dp in from the card edge (18 + 11) and stop 5dp before the scrollbar.
        Row(
            Modifier
                .fillMaxWidth()
                .height(ListViewportHeight)
                .padding(start = 11.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(listState),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                children.forEach { child ->
                    ChildRow(name = child.name, onClick = { onSelectChild(child.id) })
                }
                ChildRow(
                    name = stringResource(R.string.pilih_anak_add_child),
                    onClick = onAddChild,
                    trailingSymbol = stringResource(R.string.pilih_anak_add_symbol),
                )
            }
            Spacer(Modifier.width(5.dp))
            ListScrollbar(listState, Modifier.fillMaxHeight())
        }
    }
}

/** A 40dp outlined pill with the child's name 30dp from its left edge. */
@Composable
private fun ChildRow(
    name: String,
    onClick: () -> Unit,
    trailingSymbol: String? = null,
) {
    val shape = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(shape)
            .background(Color.White, shape)
            .border(1.dp, SurfiaTheme.colors.strokeCic, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 30.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            style = ArimoStyles.field,
            color = Color.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingSymbol != null) {
            Text(
                text = trailingSymbol,
                style = ArimoStyles.field,
                color = SurfiaTheme.colors.textWarm,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * Figma's slider: a 6dp white track with a light grey outline and a 4dp blue thumb inset by
 * 1dp. The thumb's length and position follow [state]; nothing is drawn when the list fits.
 */
@Composable
private fun ListScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    val scrollable = state.maxValue in 1 until Int.MAX_VALUE
    if (!scrollable) {
        Spacer(modifier.width(6.dp))
        return
    }
    val shape = MaterialTheme.shapes.medium
    Box(
        modifier
            .width(6.dp)
            .background(Color.White, shape)
            .border(1.dp, ScrollbarTrackBorder, shape)
            .padding(1.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val trackHeight = constraints.maxHeight
                    val viewport = state.viewportSize.coerceAtLeast(1)
                    val fraction = viewport.toFloat() / (viewport + state.maxValue)
                    val thumbHeight = (trackHeight * fraction).roundToInt().coerceIn(0, trackHeight)
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = thumbHeight, maxHeight = thumbHeight),
                    )
                    layout(placeable.width, trackHeight) {
                        val progress = state.value.toFloat() / state.maxValue
                        placeable.placeRelative(0, ((trackHeight - thumbHeight) * progress).roundToInt())
                    }
                }
                .background(MaterialTheme.colorScheme.primary, shape),
        )
    }
}

private val PreviewChildren = listOf(
    ChildOption(id = "1", name = "Budi"),
    ChildOption(id = "2", name = "Sari"),
)

@Preview(name = "Pilih Anak", widthDp = 412, heightDp = 917)
@Composable
private fun PilihAnakScreenPreview() {
    SurfiaTheme {
        PilihAnakScreen(children = PreviewChildren, onSelectChild = {}, onAddChild = {})
    }
}

@Preview(name = "Pilih Anak - long list", widthDp = 412, heightDp = 917)
@Composable
private fun PilihAnakScreenLongListPreview() {
    SurfiaTheme {
        PilihAnakScreen(
            children = PreviewChildren + listOf(
                ChildOption(id = "3", name = "Andi"),
                ChildOption(id = "4", name = "Rina"),
            ),
            onSelectChild = {},
            onAddChild = {},
        )
    }
}
