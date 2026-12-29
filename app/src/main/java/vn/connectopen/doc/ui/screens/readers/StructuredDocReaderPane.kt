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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
import vn.connectopen.doc.data.TtsUiState
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.util.Locale

@Composable
fun StructuredDocReaderPane(
    doc: ParsedDocument.StructuredTextDocument,
    surface: ReaderSurfaceColors,
    canvasTheme: ReaderCanvasTheme,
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
    var viewMode by rememberSaveable(doc.title, doc.format) {
        mutableStateOf(if (doc.supportsDualView && doc.rows.isNotEmpty()) "table" else "code")
    }

    val isSepia = canvasTheme == ReaderCanvasTheme.SEPIA
    val themeName = when {
        surface.isDarkSurface -> "dark"
        isSepia -> "sepia"
        else -> "light"
    }
    val fontScale = (fontSizeSp / 14.5f).coerceIn(0.8f, 2.0f)

    // Smoothly sync live theme, font scale & view mode without WebView reload
    LaunchedEffect(themeName, fontScale, viewMode) {
        val scaleStr = String.format(Locale.US, "%.2f", fontScale)
        webController.evaluateJs(
            "window.setDocTheme && window.setDocTheme('$themeName');" +
                "window.setFontScale && window.setFontScale($scaleStr);" +
                "window.setViewMode && window.setViewMode('$viewMode');"
        )
    }

    LaunchedEffect(
        ttsState.isDockVisible,
        ttsState.utteranceSeq,
        ttsState.currentSegmentIndex,
        ttsState.wordStart,
        ttsState.wordEnd,
        ttsKaraokeHighlight
    ) {
        val seg = ttsState.activeSegment
        if (ttsState.isDockVisible && ttsKaraokeHighlight && seg != null) {
            webController.evaluateJs(
                "window.highlightTtsPosition && window.highlightTtsPosition(${ttsState.currentSegmentIndex}, ${JSONObject.quote(seg.text)}, ${ttsState.wordStart}, ${ttsState.wordEnd});"
            )
        } else {
            webController.evaluateJs("window.clearTtsHighlight && window.clearTtsHighlight();")
        }
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeedLevel) {
        val pxPerSec = when (autoScrollSpeedLevel.coerceIn(1, 5)) {
            1 -> 22
            2 -> 36
            3 -> 54
            4 -> 78
            else -> 112
        }
        webController.evaluateJs("window.setAutoScroll && window.setAutoScroll($autoScrollEnabled, $pxPerSec);")
    }

    val html = remember(doc, searchQuery) {
        RichStructuredHtmlRenderer.renderStructuredHtml(
            doc = doc,
            darkCanvas = surface.isDarkSurface,
            sepiaCanvas = isSepia,
            initialViewMode = viewMode,
            fontSizeSp = fontSizeSp,
            searchQuery = searchQuery
        )
    }

    val subBarTopMod = if (hasStatusBarInset) {
        Modifier.statusBarsPadding().padding(top = 64.dp)
    } else {
        Modifier.padding(top = 64.dp)
    }

    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (doc.prettySource.isBlank() && doc.rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_doc_content),
                    color = surface.textSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            OfflineRichWebView(
                htmlContent = html,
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

        AnimatedVisibility(
            visible = chromeVisible && doc.supportsDualView && doc.rows.isNotEmpty(),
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
                    Text(
                        text = doc.format.badge,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StructuredModeChip(
                            text = stringResource(R.string.structured_view_table),
                            selected = viewMode == "table",
                            onClick = { viewMode = "table" }
                        )
                        StructuredModeChip(
                            text = stringResource(R.string.structured_view_code),
                            selected = viewMode == "code",
                            onClick = { viewMode = "code" }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StructuredModeChip(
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
