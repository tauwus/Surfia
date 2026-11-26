package com.ayomancing.surfia.ui.screens.child

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R
import com.ayomancing.surfia.ui.components.PrimaryButton
import com.ayomancing.surfia.ui.theme.ArimoStyles
import com.ayomancing.surfia.ui.theme.SurfiaTheme

/** Dark green of the "Access alert" illustration's "!" (Figma #456238; not in the theme). */
private val AlertGreen = Color(0xFF456238)

/** The faint sparkles on the blue background (Figma: white at 53% opacity). */
private val SparkleColor = Color.White.copy(alpha = 0.533f)

/** Footer link color in Figma: white at 67% opacity. */
private val FooterLinkColor = Color.White.copy(alpha = 0.67f)

/** A sparkle in Figma frame coordinates (412dp wide): left, top, width, height in dp. */
private class Sparkle(val left: Float, val top: Float, val width: Float, val height: Float)

private val Sparkles = listOf(
    Sparkle(42f, 80f, 4f, 4f),
    Sparkle(325f, 115f, 3f, 4f),
    Sparkle(34f, 278f, 4f, 3f),
    Sparkle(380f, 156f, 3f, 4f),
    Sparkle(70f, 155f, 3f, 4f),
    Sparkle(320f, 215f, 4f, 3f),
    Sparkle(363f, 286f, 3f, 4f),
    Sparkle(17f, 190f, 4f, 4f),
)

/**
 * Lakukan Tindakan! (Figma 280:934, frame "Notifikasi"): shown when a child opens a flagged
 * website. A blue top half with the document-and-shield illustration, the title and
 * "Oh tidak! [child] mengakses [domain] harus mengizinkan akses?", then the red "Blokir akses"
 * and green "Izinkan akses" buttons and the "Daftar website yang diblokir" link at the bottom.
 *
 * The free space above and below the buttons stretches with the screen height (Figma: 99dp and
 * 126dp on 917dp); on short screens the whole page scrolls.
 */
/** What a decision on an incident covers (see `Incident.decisionTarget`). */
enum class DecisionScope {
    /** One web page: a rule for that page. */
    Page,

    /** A site judged by its name: a rule for the whole site. */
    Site,

    /** Content in an app: only recorded, no rule. */
    App,
}

@Composable
fun LakukanTindakanScreen(
    childName: String,
    domain: String,
    onBlockAccess: () -> Unit,
    onAllowAccess: () -> Unit,
    onOpenBlockedList: () -> Unit,
    modifier: Modifier = Modifier,
    /** Category the classifier found, shown under the alert ("Kategori: Perjudian"). */
    categoryLabel: String? = null,
    /** Screenshot taken on the child device when the content was blocked (Fungsi 2 evidence). */
    evidence: ImageBitmap? = null,
    /** What the decision covers: the page, the whole site, or (content in an app) nothing. */
    scope: DecisionScope = DecisionScope.Page,
    /** Content in an app: blocks the whole app on the children's phones. Null hides the button. */
    onBlockApp: (() -> Unit)? = null,
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .background(SurfiaTheme.colors.screenBackground),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AlertHeader(childName = childName, domain = domain)

            Spacer(Modifier.height(24.dp))
            EvidenceCard(categoryLabel = categoryLabel, evidence = evidence)
            Spacer(Modifier.weight(75f))
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 25.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                if (scope == DecisionScope.App && onBlockApp != null) {
                    ActionButton(
                        text = stringResource(R.string.tindakan_block_whole_app, domain),
                        color = SurfiaTheme.colors.blocked.main,
                        onClick = onBlockApp,
                    )
                } else {
                    ActionButton(
                        text = stringResource(
                            when (scope) {
                                DecisionScope.Page -> R.string.tindakan_block
                                DecisionScope.Site -> R.string.tindakan_block_site
                                DecisionScope.App -> R.string.tindakan_block_app
                            },
                        ),
                        color = SurfiaTheme.colors.blocked.main,
                        onClick = onBlockAccess,
                    )
                }
                ActionButton(
                    text = stringResource(
                        when (scope) {
                            DecisionScope.Page -> R.string.tindakan_allow
                            DecisionScope.Site -> R.string.tindakan_allow_site
                            DecisionScope.App -> R.string.tindakan_allow_app
                        },
                    ),
                    color = SurfiaTheme.colors.saviorOn.main,
                    onClick = onAllowAccess,
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    when (scope) {
                        DecisionScope.Page -> R.string.tindakan_scope_page
                        DecisionScope.Site -> R.string.tindakan_scope_site
                        DecisionScope.App ->
                            if (onBlockApp != null) R.string.tindakan_scope_app_block else R.string.tindakan_scope_app
                    },
                ),
                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 16.sp),
                color = SurfiaTheme.colors.textMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 300.dp),
            )
            Spacer(Modifier.height(24.dp))
            Spacer(Modifier.weight(102f))
            Text(
                text = stringResource(R.string.tindakan_blocked_list),
                style = MaterialTheme.typography.labelMedium.copy(lineHeight = 15.sp),
                color = FooterLinkColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable(role = Role.Button, onClick = onOpenBlockedList),
            )
            Spacer(
                Modifier
                    .navigationBarsPadding()
                    .height(30.dp),
            )
        }
    }
}

/**
 * The blue top half (412×524 in Figma, curved bottom edge) with the sparkles, illustration,
 * title and message. Its content starts 150dp from the top, well below the status bar.
 */
@Composable
private fun AlertHeader(childName: String, domain: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(524.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.tindakan_bg_alert),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Canvas(Modifier.fillMaxSize()) {
            // Horizontal positions follow the screen width; Figma's frame is 412dp wide.
            val scaleX = size.width / 412.dp.toPx()
            Sparkles.forEach { s ->
                drawOval(
                    color = SparkleColor,
                    topLeft = Offset(s.left.dp.toPx() * scaleX, s.top.dp.toPx()),
                    size = Size(s.width.dp.toPx(), s.height.dp.toPx()),
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 34.dp, end = 34.dp, top = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            AccessAlertIllustration()
            Text(
                text = stringResource(R.string.tindakan_title),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 27.sp, lineHeight = 33.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(R.string.tindakan_message, childName, domain),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 23.2.sp),
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 259.dp),
            )
        }
    }
}

/** Figma "Access alert" (116×109): document and shield drawable, plus the "!" text layer. */
@Composable
private fun AccessAlertIllustration() {
    Box(Modifier.size(width = 116.dp, height = 109.dp)) {
        Image(
            painter = painterResource(R.drawable.tindakan_img_access_alert),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        Text(
            text = "!",
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 32.sp,
                lineHeight = 39.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = AlertGreen,
            modifier = Modifier.offset(x = 79.dp, y = 48.dp),
        )
    }
}

/** Red/green action button: 55dp tall, 8dp corners, Arimo bold 14 white. */
@Composable
private fun ActionButton(text: String, color: Color, onClick: () -> Unit) {
    PrimaryButton(
        text = text,
        onClick = onClick,
        containerColor = color,
        height = 55.dp,
        shape = RoundedCornerShape(8.dp),
        textStyle = ArimoStyles.button.copy(fontSize = 14.sp, lineHeight = 16.sp),
    )
}

/** Category chip and the evidence screenshot, between the alert and the buttons. Nothing when both are missing. */
@Composable
private fun EvidenceCard(categoryLabel: String?, evidence: ImageBitmap?) {
    if (categoryLabel == null && evidence == null) return
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 25.dp)
            .background(Color.White, shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (categoryLabel != null) {
            Text(
                text = stringResource(R.string.tindakan_category, categoryLabel),
                style = ArimoStyles.label,
                color = SurfiaTheme.colors.blocked.onContainer,
                modifier = Modifier
                    .background(SurfiaTheme.colors.blocked.container, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        if (evidence != null) {
            Text(stringResource(R.string.tindakan_evidence), style = ArimoStyles.label, color = SurfiaTheme.colors.textMuted)
            Image(
                bitmap = evidence,
                contentDescription = stringResource(R.string.tindakan_evidence_cd),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Preview(name = "Lakukan Tindakan", widthDp = 412, heightDp = 917)
@Composable
private fun LakukanTindakanScreenPreview() {
    SurfiaTheme {
        LakukanTindakanScreen(
            childName = "Budi",
            domain = "www.bonanzatoto.com",
            onBlockAccess = {},
            onAllowAccess = {},
            onOpenBlockedList = {},
        )
    }
}
