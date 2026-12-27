package vn.connectopen.doc.ui.screens.readers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun WordReaderPane(
    doc: ParsedDocument.WordDocument,
    surface: ReaderSurfaceColors,
    canvasTheme: ReaderCanvasTheme,
    fontSizeSp: Float,
    searchQuery: String,
    showTabletOutlineRail: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var a4PageMode by rememberSaveable(doc.title) { mutableStateOf(true) }

    val isSepia = canvasTheme == ReaderCanvasTheme.SEPIA
    val html = remember(doc, a4PageMode, surface.isDarkSurface, isSepia, fontSizeSp, searchQuery) {
        RichOfficeHtmlRenderer.renderWordHtml(
            doc = doc,
            a4PageMode = a4PageMode,
            darkCanvas = surface.isDarkSurface,
            sepiaCanvas = isSepia,
            fontSizeSp = fontSizeSp,
            searchQuery = searchQuery
        )
    }

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (showTabletOutlineRail && doc.outline.isNotEmpty() && chromeVisible) {
            Surface(
                modifier = Modifier.width(220.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Text(
                            text = stringResource(R.string.outline_toc).uppercase(),
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    itemsIndexed(doc.outline) { _, item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = palette.surface
                        ) {
                            Text(
                                text = item.title,
                                color = palette.textPrimary,
                                fontSize = if (item.level == 1) 13.sp else 12.sp,
                                fontWeight = if (item.level == 1) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    start = ((item.level - 1) * 10 + 10).dp,
                                    end = 10.dp,
                                    top = 8.dp,
                                    bottom = 8.dp
                                )
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            if (chromeVisible) {
                Surface(
                    color = palette.surfaceLowest,
                    border = BorderStroke(0.5.dp, palette.surfaceStroke)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.word_mode_label),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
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

            if (doc.blocks.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty_doc_content),
                        color = surface.textSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                OfflineRichWebView(
                    htmlContent = html,
                    enableJsBridge = false,
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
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
