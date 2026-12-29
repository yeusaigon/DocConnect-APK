package vn.connectopen.doc.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ReadingPointerStyle
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import kotlin.math.roundToInt

/**
 * 1C Smart Reading Pointer Overlay:
 * - CARET (1A): Blinking vertical caret + top cyan anchor bead floating 20dp above fingertip so finger never covers text,
 *   staying gently pinned at the last line when lifted.
 * - RULER (1B): Horizontal frosted focal window with a draggable right-edge handle.
 * Never intercepts document scrolling or pinch-to-zoom.
 */
@Composable
fun ReadingPointerOverlay(
    style: ReadingPointerStyle,
    caretNormX: Float,
    caretNormY: Float,
    caretHasAnchor: Boolean,
    isFingerDown: Boolean,
    rulerNormY: Float,
    onRulerNormYChange: (Float) -> Unit,
    chromeVisible: Boolean,
    hasStatusBarInset: Boolean,
    canSpeakFromPointer: Boolean,
    onStyleChange: (ReadingPointerStyle) -> Unit,
    onSpeakFromPointer: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (style == ReadingPointerStyle.OFF) return

    val palette = LocalBrandPalette.current
    val density = LocalDensity.current

    val blinkTransition = rememberInfiniteTransition(label = "caret_blink")
    val blinkAlpha by blinkTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 560),
            repeatMode = RepeatMode.Reverse
        ),
        label = "caret_alpha"
    )
    val caretAlpha = if (isFingerDown) 1f else blinkAlpha

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val viewportW = with(density) { maxWidth.toPx().coerceAtLeast(100f) }
        val viewportH = with(density) { maxHeight.toPx().coerceAtLeast(100f) }

        if (style == ReadingPointerStyle.CARET && caretHasAnchor) {
            val lineHeightPx = with(density) { 26.dp.toPx() }
            val caretW = with(density) { 3.dp.toPx() }
            val beadW = with(density) { 10.dp.toPx() }
            val cx = (caretNormX.coerceIn(0.03f, 0.97f) * viewportW).roundToInt()
            val cy = (caretNormY.coerceIn(0.08f, 0.92f) * viewportH).roundToInt()

            // Soft focal line wash across screen width so eye never loses line
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, (cy - lineHeightPx / 2f).roundToInt()) }
                    .fillMaxWidth()
                    .height(26.dp)
                    .background(palette.brandCobalt.copy(alpha = if (isFingerDown) 0.14f else 0.08f))
            )

            // Subtle left accent rail marker for active line
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, (cy - lineHeightPx / 2f).roundToInt()) }
                    .width(3.dp)
                    .height(26.dp)
                    .background(palette.brandCobalt)
            )

            // Blinking vertical Caret bar
            Box(
                modifier = Modifier
                    .offset { IntOffset((cx - caretW / 2f).roundToInt(), (cy - lineHeightPx / 2f).roundToInt()) }
                    .alpha(caretAlpha)
                    .width(3.dp)
                    .height(26.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.brandCobalt)
            )

            // Top glowing Cyan Anchor Bead (marks exact reading focus)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (cx - beadW / 2f).roundToInt(),
                            (cy - lineHeightPx / 2f - beadW * 0.65f).roundToInt()
                        )
                    }
                    .alpha(caretAlpha)
                    .size(10.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(palette.brandSky)
                    .border(1.5.dp, Color.White, CircleShape)
            )
        } else if (style == ReadingPointerStyle.RULER) {
            val safeY = rulerNormY.coerceIn(0.14f, 0.86f)
            val bandHeightDp = 42.dp
            val bandHeightPx = with(density) { bandHeightDp.toPx() }
            val topDimHeightPx = (safeY * viewportH - bandHeightPx / 2f).coerceAtLeast(0f)

            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { topDimHeightPx.toDp() })
                        .background(Color.Black.copy(alpha = 0.14f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(bandHeightDp)
                        .background(palette.brandSky.copy(alpha = 0.10f))
                        .border(1.dp, palette.brandCobalt.copy(alpha = 0.55f))
                ) {
                    // Right-edge draggable thumb handle (only this knob consumes vertical drag so page scroll remains free!)
                    Surface(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .size(width = 36.dp, height = 34.dp)
                            .pointerInput(viewportH) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val curPx = safeY * viewportH + dragAmount.y
                                    onRulerNormYChange((curPx / viewportH).coerceIn(0.14f, 0.86f))
                                }
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = palette.brandCobalt,
                        shadowElevation = 4.dp,
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.DragHandle,
                                contentDescription = stringResource(R.string.pointer_drag_ruler_hint),
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .background(Color.Black.copy(alpha = 0.14f))
                )
            }
        }

        // Compact floating 1C Switcher + "Đọc từ đây ▶" Pill (shown when Chrome is visible)
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 12.dp, end = 12.dp)
                .then(if (hasStatusBarInset) Modifier else Modifier)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.navSurface,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    PointerChip(
                        label = stringResource(R.string.pointer_caret),
                        selected = style == ReadingPointerStyle.CARET,
                        onClick = { onStyleChange(ReadingPointerStyle.CARET) }
                    )
                    PointerChip(
                        label = stringResource(R.string.pointer_ruler),
                        selected = style == ReadingPointerStyle.RULER,
                        onClick = { onStyleChange(ReadingPointerStyle.RULER) }
                    )
                    if (canSpeakFromPointer) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onSpeakFromPointer),
                            shape = RoundedCornerShape(999.dp),
                            color = palette.brandCobalt
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.pointer_speak_from_here),
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { onStyleChange(ReadingPointerStyle.OFF) },
                        shape = CircleShape,
                        color = palette.tonalButtonBg
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.pointer_off),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PointerChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.brandContainer else Color.Transparent
    ) {
        Text(
            text = label,
            color = if (selected) palette.brandCobalt else palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
