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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.io.File

@Composable
fun SpreadsheetReaderPane(
    doc: ParsedDocument.SpreadsheetDocument,
    activeSheetIndex: Int,
    onSelectSheet: (Int) -> Unit,
    surface: ReaderSurfaceColors,
    fontPreset: ReaderFontPreset,
    freezeHeaderRow: Boolean,
    searchQuery: String,
    webController: OfflineWebViewController,
    onSearchMatches: (Int, Int) -> Unit,
    hasStatusBarInset: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val clipboard = LocalClipboardManager.current
    var selectedCell by remember(activeSheetIndex, doc.sourceFilePath) { mutableStateOf<Pair<String, String>?>(null) }
    var sheetJsNames by remember(doc.sourceFilePath) { mutableStateOf<List<String>>(emptyList()) }
    var sheetJsReady by remember(doc.sourceFilePath) { mutableStateOf(false) }

    val useSheetJs = doc.useSheetJsEngine &&
        !doc.sourceFilePath.isNullOrBlank() &&
        File(doc.sourceFilePath).exists()

    val tabNames = if (useSheetJs && sheetJsNames.isNotEmpty()) {
        sheetJsNames
    } else {
        doc.sheets.map { it.name }
    }
    val safeIndex = activeSheetIndex.coerceIn(0, (tabNames.size - 1).coerceAtLeast(0))
    val activeSheet = doc.sheets.getOrNull(safeIndex)

    LaunchedEffect(useSheetJs, sheetJsReady, safeIndex) {
        if (useSheetJs && sheetJsReady) {
            webController.evaluateJs("window.selectSheet($safeIndex);")
        }
    }
    LaunchedEffect(useSheetJs, sheetJsReady, surface.isDarkSurface, freezeHeaderRow, fontPreset) {
        if (useSheetJs && sheetJsReady) {
            webController.evaluateJs(
                "window.setSheetTheme(${surface.isDarkSurface});window.setFreezeHeader($freezeHeaderRow);window.setFontPreset('${fontPreset.jsKey}');"
            )
        }
    }
    LaunchedEffect(useSheetJs, sheetJsReady, searchQuery) {
        if (useSheetJs && sheetJsReady) {
            webController.evaluateJs("window.setSearchQuery(${JSONObject.quote(searchQuery)});")
        }
    }

    val fxTopMod = if (hasStatusBarInset) {
        Modifier.statusBarsPadding().padding(top = 64.dp)
    } else {
        Modifier.padding(top = 64.dp)
    }

    Column(modifier = modifier.fillMaxSize().background(surface.background)) {
        // Fixed-size Box: WebView NEVER resizes when fx bar hides/shows (eliminates scroll jitter!)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (useSheetJs) {
                val initScript = remember(doc.sourceFilePath) {
                    val opts = JSONObject().apply {
                        put("dark", surface.isDarkSurface)
                        put("freeze", freezeHeaderRow)
                        put("fontPreset", fontPreset.jsKey)
                        put("sheetIndex", safeIndex)
                        put("searchQuery", searchQuery)
                    }.toString()
                    "window.bootSheetJsFromStream('https://offline.docconnect.local/doc', $opts);"
                }
                OfflineRichWebView(
                    assetHtmlPath = "engines/sheet_viewer.html",
                    streamedDocPath = doc.sourceFilePath,
                    bootScript = initScript,
                    enableJsBridge = true,
                    controller = webController,
                    onCellSelected = { ref, content -> selectedCell = ref to content },
                    onSearchMatches = onSearchMatches,
                    onSheetNames = { json ->
                        runCatching {
                            val arr = JSONArray(json)
                            sheetJsNames = List(arr.length()) { i -> arr.optString(i, "Sheet ${i + 1}") }
                        }
                    },
                    onRenderReady = { sheetJsReady = true },
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (activeSheet == null || activeSheet.rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty_doc_content),
                        color = surface.textSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                val html = remember(activeSheet, surface.isDarkSurface, freezeHeaderRow, searchQuery, fontPreset) {
                    RichOfficeHtmlRenderer.renderSpreadsheetHtml(
                        sheet = activeSheet,
                        darkCanvas = surface.isDarkSurface,
                        freezeHeader = freezeHeaderRow,
                        searchQuery = searchQuery,
                        fontPreset = fontPreset
                    )
                }
                OfflineRichWebView(
                    htmlContent = html,
                    enableJsBridge = true,
                    controller = webController,
                    onCellSelected = { ref, content -> selectedCell = ref to content },
                    onSearchMatches = onSearchMatches,
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Floating Formula / Cell Inspection Bar (fx) — slides away with TopAppBar without resizing grid
            androidx.compose.animation.AnimatedVisibility(
                visible = chromeVisible && (useSheetJs || (activeSheet != null && activeSheet.rows.isNotEmpty())),
                enter = slideInVertically { -it } + fadeIn(),
                exit = slideOutVertically { -it } + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .then(fxTopMod)
            ) {
                val ref = selectedCell?.first ?: "A1"
                val value = selectedCell?.second ?: activeSheet?.rows?.firstOrNull()?.firstOrNull().orEmpty()
                Surface(
                    color = palette.surfaceLowest.copy(alpha = 0.96f),
                    border = BorderStroke(0.5.dp, palette.surfaceStroke),
                    shadowElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (value.isNotBlank()) clipboard.setText(AnnotatedString(value))
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = palette.badgeExcelBg
                        ) {
                            Text(
                                text = ref,
                                color = palette.badgeExcel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "fx",
                            color = palette.badgeExcel,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            fontStyle = FontStyle.Italic
                        )
                        Text(
                            text = value.ifBlank { "—" },
                            color = palette.textPrimary,
                            fontSize = 12.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Bottom commercial sheet tabs (Excel Mobile / Google Sheets style)
        if (tabNames.size > 1) {
            ScrollableTabRow(
                selectedTabIndex = safeIndex,
                containerColor = palette.surfaceLowest,
                contentColor = palette.badgeExcel,
                edgePadding = 10.dp
            ) {
                tabNames.forEachIndexed { idx, sheetName ->
                    Tab(
                        selected = idx == safeIndex,
                        onClick = { onSelectSheet(idx) },
                        text = {
                            Text(
                                text = sheetName,
                                fontSize = 12.5.sp,
                                fontWeight = if (idx == safeIndex) FontWeight.ExtraBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }
    }
}
