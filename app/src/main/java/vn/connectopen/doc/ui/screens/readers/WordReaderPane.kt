package vn.connectopen.doc.ui.screens.readers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.data.TtsUiState
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.io.File
import java.util.Locale

@Composable
fun WordReaderPane(
    doc: ParsedDocument.WordDocument,
    surface: ReaderSurfaceColors,
    canvasTheme: ReaderCanvasTheme,
    fontPreset: ReaderFontPreset,
    fontSizeSp: Float,
    searchQuery: String,
    webController: OfflineWebViewController,
    ttsState: TtsUiState,
    ttsKaraokeHighlight: Boolean,
    autoScrollEnabled: Boolean,
    autoScrollSpeedLevel: Int,
    onAutoScrollEnded: () -> Unit,
    onTextSelected: (String) -> Unit,
    onCaretSpeakText: (String) -> Unit,
    onPointerTouch: (Float, Float, Int, Int) -> Unit,
    onSearchMatches: (Int, Int) -> Unit,
    hasStatusBarInset: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var a4PageMode by rememberSaveable(doc.title, doc.sourceFilePath) { mutableStateOf(true) }
    var engineFallback by rememberSaveable(doc.title, doc.sourceFilePath) { mutableStateOf(false) }
    var engineReady by remember(doc.title, doc.sourceFilePath) { mutableStateOf(false) }

    val canUseProDocxEngine = doc.docFormat == DocFormat.DOCX &&
        !doc.usedSafeFallback &&
        !engineFallback &&
        !doc.sourceFilePath.isNullOrBlank() &&
        File(doc.sourceFilePath).exists()

    val isSepia = canvasTheme == ReaderCanvasTheme.SEPIA
    val themeName = when {
        surface.isDarkSurface -> "dark"
        isSepia -> "sepia"
        else -> "light"
    }
    val modeName = if (a4PageMode) "a4" else "mobile"
    val fontScale = (fontSizeSp / 15f).coerceIn(0.8f, 2.0f)

    // Smoothly apply live UI controls to Pro DOCX engine without reloading the WebView
    LaunchedEffect(canUseProDocxEngine, engineReady, modeName, themeName, fontScale, fontPreset) {
        if (canUseProDocxEngine && engineReady) {
            webController.evaluateJs(
                "window.setDocTheme('$themeName');window.setDocMode('$modeName');window.setFontScale(${String.format(Locale.US, "%.2f", fontScale)});window.setFontPreset('${fontPreset.jsKey}');"
            )
        }
    }

    LaunchedEffect(canUseProDocxEngine, engineReady, searchQuery) {
        if (canUseProDocxEngine && engineReady) {
            webController.evaluateJs("window.setSearchQuery(${JSONObject.quote(searchQuery)});")
        }
    }

    LaunchedEffect(
        canUseProDocxEngine,
        engineReady,
        ttsState.isDockVisible,
        ttsState.utteranceSeq,
        ttsState.currentSegmentIndex,
        ttsState.wordStart,
        ttsState.wordEnd,
        ttsKaraokeHighlight
    ) {
        val webReady = !canUseProDocxEngine || engineReady
        if (!webReady) return@LaunchedEffect
        val seg = ttsState.activeSegment
        if (ttsState.isDockVisible && ttsKaraokeHighlight && seg != null) {
            webController.evaluateJs(
                "window.highlightTtsPosition && window.highlightTtsPosition(${ttsState.currentSegmentIndex}, ${JSONObject.quote(seg.text)}, ${ttsState.wordStart}, ${ttsState.wordEnd});"
            )
        } else {
            webController.evaluateJs("window.clearTtsHighlight && window.clearTtsHighlight();")
        }
    }

    LaunchedEffect(canUseProDocxEngine, engineReady, autoScrollEnabled, autoScrollSpeedLevel) {
        val webReady = !canUseProDocxEngine || engineReady
        if (!webReady) return@LaunchedEffect
        val pxPerSec = when (autoScrollSpeedLevel.coerceIn(1, 5)) {
            1 -> 22
            2 -> 36
            3 -> 54
            4 -> 78
            else -> 112
        }
        webController.evaluateJs("window.setAutoScroll && window.setAutoScroll($autoScrollEnabled, $pxPerSec);")
    }

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        // Fixed-size Box container: WebView NEVER resizes when chrome/outline toggles (zero scroll jitter!)
        val subBarTopMod = if (hasStatusBarInset) {
            Modifier.statusBarsPadding().padding(top = 64.dp)
        } else {
            Modifier.padding(top = 64.dp)
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (canUseProDocxEngine) {
                val initScript = remember(doc.sourceFilePath) {
                    val opts = JSONObject().apply {
                        put("mode", modeName)
                        put("theme", themeName)
                        put("fontScale", fontScale.toDouble())
                        put("fontPreset", fontPreset.jsKey)
                        put("searchQuery", searchQuery)
                    }.toString()
                    "window.bootFromStream('https://offline.docconnect.local/doc', $opts);"
                }
                OfflineRichWebView(
                    assetHtmlPath = "engines/docx_viewer.html",
                    streamedDocPath = doc.sourceFilePath,
                    bootScript = initScript,
                    enableJsBridge = true,
                    controller = webController,
                    onSearchMatches = onSearchMatches,
                    onRenderReady = { engineReady = true },
                    onRenderError = { engineFallback = true },
                    onTextSelected = onTextSelected,
                    onCaretSpeakText = onCaretSpeakText,
                    onAutoScrollEnded = onAutoScrollEnded,
                    onPointerTouch = onPointerTouch,
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (doc.blocks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty_doc_content),
                        color = surface.textSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                val html = remember(doc, a4PageMode, surface.isDarkSurface, isSepia, fontSizeSp, searchQuery, fontPreset) {
                    RichOfficeHtmlRenderer.renderWordHtml(
                        doc = doc,
                        a4PageMode = a4PageMode,
                        darkCanvas = surface.isDarkSurface,
                        sepiaCanvas = isSepia,
                        fontSizeSp = fontSizeSp,
                        searchQuery = searchQuery,
                        fontPreset = fontPreset
                    )
                }
                OfflineRichWebView(
                    htmlContent = html,
                    mediaBytes = doc.media,
                    enableJsBridge = true,
                    controller = webController,
                    onSearchMatches = onSearchMatches,
                    onTextSelected = onTextSelected,
                    onCaretSpeakText = onCaretSpeakText,
                    onAutoScrollEnded = onAutoScrollEnded,
                    onPointerTouch = onPointerTouch,
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.fillMaxSize()
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = chromeVisible,
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .then(subBarTopMod)
            ) {
                Surface(
                    color = palette.surfaceLowest.copy(alpha = 0.96f),
                    border = BorderStroke(0.5.dp, palette.surfaceStroke),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.word_mode_label),
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (doc.usedSafeFallback || engineFallback) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = palette.badgeSlidesBg
                                ) {
                                    Text(
                                        text = stringResource(R.string.safe_mode_badge),
                                        color = palette.badgeSlides,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WordModeChip(
                                text = stringResource(R.string.word_mode_a4),
                                selected = a4PageMode,
                                onClick = { a4PageMode = true }
                            )
                            WordModeChip(
                                text = stringResource(R.string.word_mode_mobile),
                                selected = !a4PageMode,
                                onClick = { a4PageMode = false }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordModeChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) palette.brandCobalt else palette.tonalButtonBg
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else palette.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}
