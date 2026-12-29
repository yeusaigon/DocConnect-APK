package vn.connectopen.doc.ui.screens.readers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
import vn.connectopen.doc.data.TtsUiState
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.util.Locale

@Composable
fun WebHtmlReaderPane(
    doc: ParsedDocument.WebHtmlDocument,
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
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isSepia = canvasTheme == ReaderCanvasTheme.SEPIA
    val themeName = when {
        surface.isDarkSurface -> "dark"
        isSepia -> "sepia"
        else -> "light"
    }
    val fontScale = (fontSizeSp / 15f).coerceIn(0.8f, 2.0f)

    LaunchedEffect(themeName, fontScale) {
        val scaleStr = String.format(Locale.US, "%.2f", fontScale)
        webController.evaluateJs(
            "window.setDocTheme && window.setDocTheme('$themeName');" +
                "window.setFontScale && window.setFontScale($scaleStr);"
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
        RichStructuredHtmlRenderer.renderWebHtml(
            doc = doc,
            darkCanvas = surface.isDarkSurface,
            sepiaCanvas = isSepia,
            fontSizeSp = fontSizeSp,
            searchQuery = searchQuery
        )
    }

    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (doc.htmlBody.isBlank() && doc.headers.isEmpty()) {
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
    }
}
