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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.RichStructuredHtmlRenderer
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.util.Locale

@Composable
fun EpubReaderPane(
    doc: ParsedDocument.EpubDocument,
    initialChapterIndex: Int,
    jumpToChapterRequest: Int?,
    onJumpHandled: () -> Unit,
    onChapterChanged: (Int) -> Unit,
    surface: ReaderSurfaceColors,
    canvasTheme: ReaderCanvasTheme,
    fontSizeSp: Float,
    searchQuery: String,
    webController: OfflineWebViewController,
    onSearchMatches: (Int, Int) -> Unit,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val maxIdx = (doc.chapters.size - 1).coerceAtLeast(0)
    var chapterIndex by rememberSaveable(doc.title, doc.chapters.size) {
        mutableIntStateOf(initialChapterIndex.coerceIn(0, maxIdx))
    }

    LaunchedEffect(jumpToChapterRequest) {
        val target = jumpToChapterRequest ?: return@LaunchedEffect
        chapterIndex = target.coerceIn(0, maxIdx)
        onJumpHandled()
    }

    LaunchedEffect(chapterIndex) {
        onChapterChanged(chapterIndex)
    }

    val isSepia = canvasTheme == ReaderCanvasTheme.SEPIA
    val themeName = when {
        surface.isDarkSurface -> "dark"
        isSepia -> "sepia"
        else -> "light"
    }
    val fontScale = (fontSizeSp / 16f).coerceIn(0.8f, 2.0f)

    LaunchedEffect(themeName, fontScale) {
        val scaleStr = String.format(Locale.US, "%.2f", fontScale)
        webController.evaluateJs(
            "window.setDocTheme && window.setDocTheme('$themeName');" +
                "window.setFontScale && window.setFontScale($scaleStr);"
        )
    }

    val activeChapter = doc.chapters.getOrNull(chapterIndex)
    val html = remember(doc, chapterIndex, searchQuery) {
        if (activeChapter == null) {
            ""
        } else {
            RichStructuredHtmlRenderer.renderEpubChapterHtml(
                chapter = activeChapter,
                bookTitle = doc.title,
                author = doc.author,
                darkCanvas = surface.isDarkSurface,
                sepiaCanvas = isSepia,
                fontSizeSp = fontSizeSp,
                searchQuery = searchQuery
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (activeChapter == null) {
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

        AnimatedVisibility(
            visible = chromeVisible && doc.chapters.size > 1,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.surfaceLowest.copy(alpha = 0.96f),
                border = BorderStroke(1.dp, palette.surfaceStroke),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val canPrev = chapterIndex > 0
                    val canNext = chapterIndex < maxIdx
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clickable(enabled = canPrev) { if (canPrev) chapterIndex-- },
                        shape = RoundedCornerShape(12.dp),
                        color = if (canPrev) palette.tonalButtonBg else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.epub_prev_chapter),
                                tint = if (canPrev) palette.textPrimary else palette.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.epub_prev_chapter),
                                color = if (canPrev) palette.textPrimary else palette.textSecondary.copy(alpha = 0.4f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.epub_chapter_counter, chapterIndex + 1, doc.chapters.size),
                        color = Color(0xFF0D9488),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )

                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .clickable(enabled = canNext) { if (canNext) chapterIndex++ },
                        shape = RoundedCornerShape(12.dp),
                        color = if (canNext) Color(0xFF0D9488) else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.epub_next_chapter),
                                color = if (canNext) Color.White else palette.textSecondary.copy(alpha = 0.4f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.epub_next_chapter),
                                tint = if (canNext) Color.White else palette.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
