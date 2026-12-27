package vn.connectopen.doc.ui.screens.readers

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.data.ScrollChromeGuard
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PlainTextReaderPane(
    lines: List<String>,
    isMarkdown: Boolean,
    legacyExtension: String?,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    searchQuery: String,
    hasStatusBarInset: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val listState = rememberLazyListState()
    var localFontSp by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp) }
    var showSizePill by remember { mutableStateOf(false) }

    val scrollGuard = remember {
        ScrollChromeGuard(hideThresholdPx = 110, showThresholdPx = 84, topShowZonePx = 24, cooldownMs = 400L)
    }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        val virtualY = listState.firstVisibleItemIndex * 80 + listState.firstVisibleItemScrollOffset
        val virtualMax = (lines.size * 80).coerceAtLeast(0)
        when (scrollGuard.onScroll(virtualY, virtualMax, SystemClock.uptimeMillis())) {
            ScrollChromeGuard.Decision.HIDE_CHROME -> onScrollDirection(true)
            ScrollChromeGuard.Decision.SHOW_CHROME -> onScrollDirection(false)
            ScrollChromeGuard.Decision.NONE -> Unit
        }
    }

    LaunchedEffect(showSizePill, localFontSp) {
        if (showSizePill) {
            delay(1100)
            showSizePill = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surface.background)
            .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var changed = false
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (abs(zoom - 1f) > 0.008f) {
                                localFontSp = ReaderGestureMath.computePinchedFontSizeSp(localFontSp, zoom)
                                showSizePill = true
                                changed = true
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                    if (changed) onFontSizeChange(localFontSp)
                }
            }
    ) {
        SelectionContainer(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = if (hasStatusBarInset) 98.dp else 72.dp,
                    bottom = 36.dp
                ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (legacyExtension != null) {
                    item(key = "legacy_banner") {
                        Surface(
                            modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth().padding(bottom = 8.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.badgeSlidesBg,
                            border = BorderStroke(1.dp, palette.badgeSlides.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.legacy_notice_title),
                                    color = palette.badgeSlides,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.legacy_notice_body, ".$legacyExtension"),
                                    color = surface.textPrimary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }

                if (lines.isEmpty() || lines.all { it.isBlank() }) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(R.string.empty_doc_content),
                                color = surface.textSecondary,
                                fontSize = 15.sp
                            )
                        }
                    }
                } else {
                    items(lines) { rawLine ->
                        val displayLine = remember(rawLine, isMarkdown) {
                            if (isMarkdown) formatMarkdownLine(rawLine) else rawLine
                        }
                        val headingBoost = when {
                            isMarkdown && rawLine.startsWith("# ") -> 6f
                            isMarkdown && rawLine.startsWith("## ") -> 4f
                            isMarkdown && rawLine.startsWith("### ") -> 2f
                            else -> 0f
                        }
                        val isCode = isMarkdown && (rawLine.startsWith("    ") || rawLine.startsWith("```"))
                        val annotated = remember(displayLine, searchQuery, headingBoost) {
                            highlightTextLine(displayLine, searchQuery, isBold = headingBoost > 0f)
                        }
                        Text(
                            text = annotated,
                            color = surface.textPrimary,
                            fontSize = (localFontSp + headingBoost).sp,
                            lineHeight = ((localFontSp + headingBoost) * 1.45f).sp,
                            fontFamily = if (isCode) FontFamily.Monospace else FontFamily.Default,
                            modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth()
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showSizePill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 74.dp, end = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.brandDeep.copy(alpha = 0.88f)
            ) {
                Text(
                    text = stringResource(R.string.font_indicator_sp, localFontSp.roundToInt()),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun formatMarkdownLine(line: String): String {
    val trimmed = line.trimStart()
    return when {
        trimmed.startsWith("### ") -> trimmed.removePrefix("### ")
        trimmed.startsWith("## ") -> trimmed.removePrefix("## ")
        trimmed.startsWith("# ") -> trimmed.removePrefix("# ")
        trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ")}"
        trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ")}"
        else -> line
    }
}

private fun highlightTextLine(text: String, query: String, isBold: Boolean): AnnotatedString =
    buildAnnotatedString {
        append(text)
        if (isBold) addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, text.length)
        val needle = query.trim()
        if (needle.isNotEmpty()) {
            var idx = text.indexOf(needle, ignoreCase = true)
            while (idx >= 0) {
                addStyle(
                    SpanStyle(
                        background = Color(0xFFFACC15),
                        color = Color(0xFF111827),
                        fontWeight = FontWeight.Bold
                    ),
                    idx,
                    idx + needle.length
                )
                idx = text.indexOf(needle, idx + needle.length, ignoreCase = true)
            }
        }
    }
