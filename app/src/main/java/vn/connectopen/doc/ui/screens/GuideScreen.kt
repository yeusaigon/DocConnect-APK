package vn.connectopen.doc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.AuthorizedFolder
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.theme.LocalBrandPalette

private enum class GestureIllustrationKind {
    TAP_FULLSCREEN,
    PINCH_ZOOM,
    DOUBLE_TAP_SWIPE,
    TOP_OUTLINE_MENU,
    READING_POINTER,
    TTS_KARAOKE
}

@Composable
fun GuideScreen(
    state: DocUiState,
    onAddFolder: () -> Unit,
    onRemoveFolder: (AuthorizedFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.guide_gestures_section).uppercase(),
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VisualGestureCard(
                        kind = GestureIllustrationKind.TAP_FULLSCREEN,
                        title = stringResource(R.string.gesture_1_title),
                        subtitle = stringResource(R.string.gesture_1_desc),
                        accent = palette.brandCobalt,
                        stageTint = palette.brandContainer.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f)
                    )
                    VisualGestureCard(
                        kind = GestureIllustrationKind.PINCH_ZOOM,
                        title = stringResource(R.string.gesture_2_title),
                        subtitle = stringResource(R.string.gesture_2_desc),
                        accent = palette.badgeExcel,
                        stageTint = palette.badgeExcelBg.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VisualGestureCard(
                        kind = GestureIllustrationKind.DOUBLE_TAP_SWIPE,
                        title = stringResource(R.string.gesture_3_title),
                        subtitle = stringResource(R.string.gesture_3_desc),
                        accent = palette.badgeSlides,
                        stageTint = palette.badgeSlidesBg.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                    VisualGestureCard(
                        kind = GestureIllustrationKind.TOP_OUTLINE_MENU,
                        title = stringResource(R.string.gesture_4_title),
                        subtitle = stringResource(R.string.gesture_4_desc),
                        accent = palette.badgeOther,
                        stageTint = palette.badgeOtherBg.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VisualGestureCard(
                        kind = GestureIllustrationKind.READING_POINTER,
                        title = stringResource(R.string.gesture_5_title),
                        subtitle = stringResource(R.string.gesture_5_desc),
                        accent = Color(0xFF0284C7),
                        stageTint = Color(0xFFE0F2FE).copy(alpha = if (palette.isDark) 0.14f else 0.9f),
                        modifier = Modifier.weight(1f)
                    )
                    VisualGestureCard(
                        kind = GestureIllustrationKind.TTS_KARAOKE,
                        title = stringResource(R.string.gesture_6_title),
                        subtitle = stringResource(R.string.gesture_6_desc),
                        accent = Color(0xFF059669),
                        stageTint = Color(0xFFD1FAE5).copy(alpha = if (palette.isDark) 0.14f else 0.9f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.authorized_folders_section, state.authorizedFolders.size).uppercase(),
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                    FilledTonalButton(
                        onClick = onAddFolder,
                        modifier = Modifier.defaultMinSize(minHeight = 38.dp),
                        shape = RoundedCornerShape(11.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandContainer,
                            contentColor = palette.brandCobalt
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.add_folder_button),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (state.authorizedFolders.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceLowest,
                        border = BorderStroke(1.dp, palette.surfaceStroke)
                    ) {
                        Text(
                            text = stringResource(R.string.no_folder_granted),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                } else {
                    state.authorizedFolders.forEach { folder ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surfaceLowest,
                            border = BorderStroke(1.dp, palette.surfaceStroke)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = palette.brandCobalt
                                )
                                Text(
                                    text = folder.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveFolder(folder) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.remove_folder),
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualGestureCard(
    kind: GestureIllustrationKind,
    title: String,
    subtitle: String,
    accent: Color,
    stageTint: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(1.dp, palette.surfaceStroke),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp),
                shape = RoundedCornerShape(13.dp),
                color = stageTint,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val cardSurface = palette.surfaceLowest
                    val lineTint = palette.textSecondary.copy(alpha = 0.35f)
                    when (kind) {
                        GestureIllustrationKind.TAP_FULLSCREEN -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val phoneW = size.width * 0.56f
                                val phoneH = size.height * 0.94f
                                val left = (size.width - phoneW) / 2f
                                val top = (size.height - phoneH) / 2f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(phoneW, phoneH),
                                    cornerRadius = CornerRadius(18f, 18f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.55f),
                                    topLeft = Offset(left, top),
                                    size = Size(phoneW, phoneH),
                                    cornerRadius = CornerRadius(18f, 18f),
                                    style = Stroke(width = 3f)
                                )
                                // Auto-hiding TopAppBar (dashed outline)
                                val barPad = phoneW * 0.08f
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.16f),
                                    topLeft = Offset(left + barPad, top + 8f),
                                    size = Size(phoneW - barPad * 2, phoneH * 0.16f),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.65f),
                                    topLeft = Offset(left + barPad, top + 8f),
                                    size = Size(phoneW - barPad * 2, phoneH * 0.16f),
                                    cornerRadius = CornerRadius(6f, 6f),
                                    style = Stroke(
                                        width = 2f,
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                                    )
                                )
                                // Doc lines
                                val x1 = left + phoneW * 0.16f
                                val x2 = left + phoneW * 0.84f
                                drawLine(lineTint, Offset(x1, top + phoneH * 0.34f), Offset(x2, top + phoneH * 0.34f), 4f, StrokeCap.Round)
                                drawLine(lineTint, Offset(x1, top + phoneH * 0.44f), Offset(x2 * 0.94f, top + phoneH * 0.44f), 4f, StrokeCap.Round)
                                drawLine(lineTint, Offset(x1, top + phoneH * 0.78f), Offset(x2, top + phoneH * 0.78f), 4f, StrokeCap.Round)
                                drawLine(lineTint, Offset(x1, top + phoneH * 0.87f), Offset(x2 * 0.88f, top + phoneH * 0.87f), 4f, StrokeCap.Round)

                                // Center tap pulse
                                val center = Offset(size.width / 2f, top + phoneH * 0.61f)
                                drawCircle(accent.copy(alpha = 0.18f), radius = phoneW * 0.24f, center = center)
                                drawCircle(accent, radius = phoneW * 0.11f, center = center)
                            }
                        }
                        GestureIllustrationKind.PINCH_ZOOM -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val docW = size.width * 0.72f
                                val docH = size.height * 0.86f
                                val left = (size.width - docW) / 2f
                                val top = (size.height - docH) / 2f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(docW, docH),
                                    cornerRadius = CornerRadius(18f, 18f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.55f),
                                    topLeft = Offset(left, top),
                                    size = Size(docW, docH),
                                    cornerRadius = CornerRadius(18f, 18f),
                                    style = Stroke(width = 3f)
                                )
                                drawLine(lineTint, Offset(left + 16f, top + 20f), Offset(left + docW * 0.58f, top + 20f), 5f, StrokeCap.Round)
                                drawLine(lineTint, Offset(left + 16f, top + 33f), Offset(left + docW * 0.45f, top + 33f), 4f, StrokeCap.Round)

                                // Diagonal pinch-out arrows
                                val cx = size.width / 2f
                                val cy = size.height / 2f + 6f
                                val span = docW * 0.24f
                                val p1 = Offset(cx - span, cy + span * 0.65f)
                                val p2 = Offset(cx + span, cy - span * 0.65f)
                                drawLine(accent, Offset(cx - 8f, cy + 4f), p1, 4.5f, StrokeCap.Round)
                                drawLine(accent, p1, Offset(p1.x + 12f, p1.y), 4.5f, StrokeCap.Round)
                                drawLine(accent, p1, Offset(p1.x, p1.y - 12f), 4.5f, StrokeCap.Round)

                                drawLine(accent, Offset(cx + 8f, cy - 4f), p2, 4.5f, StrokeCap.Round)
                                drawLine(accent, p2, Offset(p2.x - 12f, p2.y), 4.5f, StrokeCap.Round)
                                drawLine(accent, p2, Offset(p2.x, p2.y + 12f), 4.5f, StrokeCap.Round)
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 18.dp, bottom = 12.dp),
                                shape = RoundedCornerShape(7.dp),
                                color = accent
                            ) {
                                Text(
                                    text = "500%",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        GestureIllustrationKind.DOUBLE_TAP_SWIPE -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                                val slideW = size.width * 0.76f
                                val slideH = size.height * 0.64f
                                val left = (size.width - slideW) / 2f
                                val top = (size.height - slideH) / 2f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(slideW, slideH),
                                    cornerRadius = CornerRadius(16f, 16f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.55f),
                                    topLeft = Offset(left, top),
                                    size = Size(slideW, slideH),
                                    cornerRadius = CornerRadius(16f, 16f),
                                    style = Stroke(width = 3f)
                                )
                                // Left & right swipe chevrons
                                val midY = top + slideH * 0.52f
                                val lx = left - 10f
                                drawLine(accent, Offset(lx + 16f, midY), Offset(lx, midY), 4f, StrokeCap.Round)
                                drawLine(accent, Offset(lx, midY), Offset(lx + 7f, midY - 7f), 4f, StrokeCap.Round)
                                drawLine(accent, Offset(lx, midY), Offset(lx + 7f, midY + 7f), 4f, StrokeCap.Round)

                                val rx = left + slideW + 10f
                                drawLine(accent, Offset(rx - 16f, midY), Offset(rx, midY), 4f, StrokeCap.Round)
                                drawLine(accent, Offset(rx, midY), Offset(rx - 7f, midY - 7f), 4f, StrokeCap.Round)
                                drawLine(accent, Offset(rx, midY), Offset(rx - 7f, midY + 7f), 4f, StrokeCap.Round)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "SLIDE 2/8",
                                    color = accent,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accent.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, accent)
                                ) {
                                    Text(
                                        text = "2×",
                                        color = accent,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        GestureIllustrationKind.TOP_OUTLINE_MENU -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val barW = size.width * 0.86f
                                val barH = size.height * 0.30f
                                val left = (size.width - barW) / 2f
                                val top = size.height * 0.14f
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(left, top),
                                    size = Size(barW, barH),
                                    cornerRadius = CornerRadius(14f, 14f)
                                )
                                // Back arrow + title placeholder
                                drawLine(Color.White, Offset(left + 12f, top + barH / 2f), Offset(left + 22f, top + barH / 2f), 3f, StrokeCap.Round)
                                drawRoundRect(
                                    color = Color.White.copy(alpha = 0.45f),
                                    topLeft = Offset(left + 30f, top + barH * 0.38f),
                                    size = Size(barW * 0.28f, barH * 0.24f),
                                    cornerRadius = CornerRadius(5f, 5f)
                                )
                                // Highlighted 3-bar Outline button
                                val btnSize = barH * 0.72f
                                val btnLeft = left + barW * 0.64f
                                val btnTop = top + (barH - btnSize) / 2f
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = Offset(btnLeft, btnTop),
                                    size = Size(btnSize, btnSize),
                                    cornerRadius = CornerRadius(8f, 8f)
                                )
                                listOf(0.32f, 0.50f, 0.68f).forEachIndexed { idx, frac ->
                                    val y = btnTop + btnSize * frac
                                    val endX = if (idx == 2) btnLeft + btnSize * 0.72f else btnLeft + btnSize * 0.80f
                                    drawLine(accent, Offset(btnLeft + btnSize * 0.22f, y), Offset(endX, y), 3.2f, StrokeCap.Round)
                                }
                                // 3-dot Menu icon
                                val dotX = left + barW * 0.90f
                                listOf(0.32f, 0.50f, 0.68f).forEach { frac ->
                                    drawCircle(Color.White, radius = 2.6f, center = Offset(dotX, top + barH * frac))
                                }
                                // Mini outline drawer preview below
                                val drW = barW * 0.54f
                                val drH = size.height * 0.38f
                                val drTop = top + barH + 10f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left + 6f, drTop),
                                    size = Size(drW, drH),
                                    cornerRadius = CornerRadius(12f, 12f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.45f),
                                    topLeft = Offset(left + 6f, drTop),
                                    size = Size(drW, drH),
                                    cornerRadius = CornerRadius(12f, 12f),
                                    style = Stroke(width = 2.2f)
                                )
                                drawLine(accent.copy(alpha = 0.65f), Offset(left + 16f, drTop + drH * 0.38f), Offset(left + drW * 0.82f, drTop + drH * 0.38f), 4.5f, StrokeCap.Round)
                                drawLine(lineTint, Offset(left + 16f, drTop + drH * 0.68f), Offset(left + drW * 0.66f, drTop + drH * 0.68f), 4f, StrokeCap.Round)
                            }
                        }
                        GestureIllustrationKind.READING_POINTER -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val docW = size.width * 0.78f
                                val docH = size.height * 0.86f
                                val left = (size.width - docW) / 2f
                                val top = (size.height - docH) / 2f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(docW, docH),
                                    cornerRadius = CornerRadius(16f, 16f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.45f),
                                    topLeft = Offset(left, top),
                                    size = Size(docW, docH),
                                    cornerRadius = CornerRadius(16f, 16f),
                                    style = Stroke(width = 2.5f)
                                )
                                // Active focal wash + Caret bar + glowing bead
                                val lineY = top + docH * 0.48f
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.16f),
                                    topLeft = Offset(left + 6f, lineY - 11f),
                                    size = Size(docW - 12f, 22f),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawLine(lineTint, Offset(left + 16f, top + docH * 0.26f), Offset(left + docW * 0.82f, top + docH * 0.26f), 4f, StrokeCap.Round)
                                drawLine(accent.copy(alpha = 0.85f), Offset(left + 16f, lineY), Offset(left + docW * 0.78f, lineY), 4.5f, StrokeCap.Round)
                                drawLine(lineTint, Offset(left + 16f, top + docH * 0.72f), Offset(left + docW * 0.68f, top + docH * 0.72f), 4f, StrokeCap.Round)
                                val cx = left + docW * 0.44f
                                drawLine(accent, Offset(cx, lineY - 12f), Offset(cx, lineY + 12f), 4.5f, StrokeCap.Round)
                                drawCircle(Color(0xFF06ACFF), radius = 6.5f, center = Offset(cx, lineY - 16f))
                            }
                        }
                        GestureIllustrationKind.TTS_KARAOKE -> {
                            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                                val cardW = size.width * 0.82f
                                val cardH = size.height * 0.84f
                                val left = (size.width - cardW) / 2f
                                val top = (size.height - cardH) / 2f
                                drawRoundRect(
                                    color = cardSurface,
                                    topLeft = Offset(left, top),
                                    size = Size(cardW, cardH),
                                    cornerRadius = CornerRadius(16f, 16f)
                                )
                                drawRoundRect(
                                    color = accent.copy(alpha = 0.45f),
                                    topLeft = Offset(left, top),
                                    size = Size(cardW, cardH),
                                    cornerRadius = CornerRadius(16f, 16f),
                                    style = Stroke(width = 2.5f)
                                )
                                // Yellow Karaoke word pill + sentence bar
                                val r1 = top + cardH * 0.28f
                                drawLine(lineTint, Offset(left + 14f, r1), Offset(left + cardW * 0.36f, r1), 5f, StrokeCap.Round)
                                drawRoundRect(
                                    color = Color(0xFFFDE047),
                                    topLeft = Offset(left + cardW * 0.41f, r1 - 8f),
                                    size = Size(cardW * 0.28f, 16f),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawLine(lineTint, Offset(left + cardW * 0.74f, r1), Offset(left + cardW - 14f, r1), 5f, StrokeCap.Round)
                                // Bottom dark floating dock bar
                                val dockH = cardH * 0.32f
                                val dockTop = top + cardH * 0.56f
                                drawRoundRect(
                                    color = Color(0xFF0F172A),
                                    topLeft = Offset(left + 10f, dockTop),
                                    size = Size(cardW - 20f, dockH),
                                    cornerRadius = CornerRadius(10f, 10f)
                                )
                                drawCircle(accent, radius = dockH * 0.30f, center = Offset(left + cardW * 0.26f, dockTop + dockH / 2f))
                                listOf(0.45f, 0.55f, 0.65f, 0.75f).forEachIndexed { i, xf ->
                                    val bh = if (i % 2 == 0) dockH * 0.44f else dockH * 0.28f
                                    val bx = left + cardW * xf
                                    drawLine(Color(0xFF38BDF8), Offset(bx, dockTop + (dockH - bh) / 2f), Offset(bx, dockTop + (dockH + bh) / 2f), 4f, StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
