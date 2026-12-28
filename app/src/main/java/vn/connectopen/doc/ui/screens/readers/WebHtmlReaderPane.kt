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
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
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
                onSingleTap = onToggleChrome,
                onScrollDirection = onScrollDirection,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
