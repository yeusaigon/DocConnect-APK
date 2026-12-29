package vn.connectopen.doc.ui.screens.readers

import android.os.SystemClock
import android.view.MotionEvent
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.data.ScrollChromeGuard
import vn.connectopen.doc.data.TtsUiState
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
    ttsState: TtsUiState = TtsUiState(),
    ttsKaraokeHighlight: Boolean = true,
    autoScrollEnabled: Boolean = false,
    autoScrollSpeedLevel: Int = 2,
    speakFromNormYRequest: Pair<Int, Float>? = null,
    onCaretSpeakText: (String) -> Unit = {},
    onShareSelectedText: (String) -> Unit = {},
    onAutoScrollEnded: () -> Unit = {},
    onNativeSelectionReady: (readAction: (() -> Unit)?, shareAction: (() -> Unit)?) -> Unit = { _, _ -> },
    onPointerTouch: (Float, Float, Int, Int) -> Unit = { _, _, _, _ -> },
    hasStatusBarInset: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val baseToolbar = LocalTextToolbar.current
    val listState = rememberLazyListState()
    var localFontSp by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp) }
    var showSizePill by remember { mutableStateOf(false) }
    var viewportHeightPx by remember { mutableFloatStateOf(640f) }

    val latestPointerTouch by rememberUpdatedState(onPointerTouch)
    val latestAutoScrollEnded by rememberUpdatedState(onAutoScrollEnded)
    val latestSelectionReady by rememberUpdatedState(onNativeSelectionReady)
    val latestShareSelected by rememberUpdatedState(onShareSelectedText)

    val displayLines = remember(lines, isMarkdown) {
        lines.map { if (isMarkdown) formatMarkdownLine(it) else it }
    }

    // Match active TTS sentence onto its host line index for real-time Karaoke + auto-scroll
    val activeSeg = ttsState.activeSegment
    val ttsMatchedLineIdx = remember(ttsState.isDockVisible, ttsKaraokeHighlight, ttsState.currentSegmentIndex, activeSeg?.text, displayLines) {
        if (!ttsState.isDockVisible || !ttsKaraokeHighlight || activeSeg == null) return@remember -1
        val needle = activeSeg.text.replace(Regex("\\s+"), " ").trim()
        if (needle.length < 3) return@remember -1
        val probe = needle.take(40).lowercase()
        displayLines.indexOfFirst { line ->
            val lNorm = line.replace(Regex("\\s+"), " ").trim().lowercase()
            lNorm.contains(probe) || (lNorm.length >= 8 && needle.lowercase().contains(lNorm))
        }
    }

    LaunchedEffect(ttsMatchedLineIdx) {
        if (ttsMatchedLineIdx >= 0 && ttsMatchedLineIdx < displayLines.size) {
            val visibleIndices = listState.layoutInfo.visibleItemsInfo.map { it.index }
            if (ttsMatchedLineIdx !in visibleIndices) {
                listState.animateScrollToItem((ttsMatchedLineIdx - 1).coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(speakFromNormYRequest) {
        val req = speakFromNormYRequest ?: return@LaunchedEffect
        val targetY = req.second * viewportHeightPx
        val visible = listState.layoutInfo.visibleItemsInfo
        val hitItem = visible.firstOrNull { it.offset + it.size >= targetY } ?: visible.firstOrNull()
        val lineOffset = hitItem?.index?.coerceIn(0, (lines.size - 1).coerceAtLeast(0)) ?: 0
        val tailText = lines.drop(lineOffset).joinToString("\n").take(24_000)
        onCaretSpeakText(tailText)
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeedLevel) {
        if (!autoScrollEnabled) return@LaunchedEffect
        val dpPerSec = when (autoScrollSpeedLevel.coerceIn(1, 5)) {
            1 -> 22f
            2 -> 36f
            3 -> 54f
            4 -> 78f
            else -> 112f
        }
        val framePx = with(density) { dpPerSec.dp.toPx() } / 60f
        while (isActive && autoScrollEnabled) {
            delay(16L)
            if (!listState.canScrollForward) {
                latestAutoScrollEnded()
                break
            }
            listState.dispatchRawDelta(framePx)
        }
    }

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

    val wrappingTextToolbar = remember(baseToolbar, clipboard) {
        object : TextToolbar {
            override val status: TextToolbarStatus
                get() = baseToolbar.status

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?
            ) {
                if (onCopyRequested != null) {
                    val triggerCopyAndRun: ((String) -> Unit) -> Unit = { handler ->
                        onCopyRequested.invoke()
                        val copied = clipboard.getText()?.text?.trim().orEmpty()
                        if (copied.isNotEmpty()) handler(copied)
                        baseToolbar.hide()
                    }
                    latestSelectionReady(
                        { triggerCopyAndRun { onCaretSpeakText(it) } },
                        { triggerCopyAndRun { latestShareSelected(it) } }
                    )
                }
                baseToolbar.showMenu(rect, onCopyRequested, onPasteRequested, onCutRequested, onSelectAllRequested)
            }

            override fun hide() {
                latestSelectionReady(null, null)
                baseToolbar.hide()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surface.background)
            .onSizeChanged { viewportHeightPx = it.height.toFloat().coerceAtLeast(100f) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    latestPointerTouch(first.position.x, first.position.y, MotionEvent.ACTION_DOWN, 1)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            val last = event.changes.firstOrNull()
                            if (last != null) {
                                latestPointerTouch(last.position.x, last.position.y, MotionEvent.ACTION_UP, 1)
                            }
                            break
                        }
                        val c = pressed.first()
                        latestPointerTouch(c.position.x, c.position.y, MotionEvent.ACTION_MOVE, pressed.size)
                    }
                }
            }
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
        CompositionLocalProvider(LocalTextToolbar provides wrappingTextToolbar) {
            SelectionContainer(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp,
                        end = 20.dp,
                        top = if (hasStatusBarInset) 98.dp else 72.dp,
                        bottom = 86.dp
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
                        itemsIndexed(displayLines) { idx, displayLine ->
                            val rawLine = lines.getOrElse(idx) { displayLine }
                            val headingBoost = when {
                                isMarkdown && rawLine.startsWith("# ") -> 6f
                                isMarkdown && rawLine.startsWith("## ") -> 4f
                                isMarkdown && rawLine.startsWith("### ") -> 2f
                                else -> 0f
                            }
                            val isCode = isMarkdown && (rawLine.startsWith("    ") || rawLine.startsWith("```"))
                            val isActiveTtsLine = idx == ttsMatchedLineIdx && activeSeg != null
                            val activeWordText = if (isActiveTtsLine && ttsState.wordEnd > ttsState.wordStart) {
                                activeSeg!!.text.substring(
                                    ttsState.wordStart.coerceIn(0, activeSeg.text.length),
                                    ttsState.wordEnd.coerceIn(ttsState.wordStart.coerceIn(0, activeSeg.text.length), activeSeg.text.length)
                                )
                            } else ""

                            val annotated = remember(
                                displayLine,
                                searchQuery,
                                headingBoost,
                                isActiveTtsLine,
                                activeSeg?.text,
                                activeWordText,
                                surface.isDarkSurface
                            ) {
                                highlightTextLine(
                                    text = displayLine,
                                    query = searchQuery,
                                    isBold = headingBoost > 0f,
                                    ttsSentence = if (isActiveTtsLine) activeSeg?.text.orEmpty() else "",
                                    ttsWord = activeWordText,
                                    darkSurface = surface.isDarkSurface
                                )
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

private fun highlightTextLine(
    text: String,
    query: String,
    isBold: Boolean,
    ttsSentence: String = "",
    ttsWord: String = "",
    darkSurface: Boolean = false
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (isBold) addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, text.length)

    if (ttsSentence.isNotBlank()) {
        val normLine = text.replace(Regex("\\s+"), " ").trim()
        val normSent = ttsSentence.replace(Regex("\\s+"), " ").trim()
        val sentIdx = text.indexOf(normSent, ignoreCase = true)
        val sentStart = if (sentIdx >= 0) sentIdx else 0
        val sentEnd = if (sentIdx >= 0) (sentIdx + normSent.length).coerceAtMost(text.length) else text.length
        if (normLine.isNotEmpty()) {
            addStyle(
                SpanStyle(
                    background = if (darkSurface) Color(0x4438BDF8) else Color(0x280172FC)
                ),
                sentStart,
                sentEnd
            )
            if (ttsWord.isNotBlank()) {
                val wordIdx = text.indexOf(ttsWord, startIndex = sentStart, ignoreCase = true)
                if (wordIdx in sentStart until sentEnd) {
                    addStyle(
                        SpanStyle(
                            background = if (darkSurface) Color(0xFF38BDF8) else Color(0xFF0172FC),
                            color = if (darkSurface) Color(0xFF0B111E) else Color.White,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        wordIdx,
                        (wordIdx + ttsWord.length).coerceAtMost(text.length)
                    )
                }
            }
        }
    }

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
