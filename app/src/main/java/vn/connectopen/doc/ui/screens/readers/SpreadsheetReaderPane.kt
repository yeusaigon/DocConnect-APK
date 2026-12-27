package vn.connectopen.doc.ui.screens.readers

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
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
import vn.connectopen.doc.data.SpreadsheetSheet
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.components.OfflineWebViewController
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import java.io.File
import kotlin.math.roundToInt

private data class SelectedCellDetail(
    val ref: String,
    val content: String,
    val url: String
)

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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var selectedCell by remember(activeSheetIndex, doc.sourceFilePath) {
        mutableStateOf<SelectedCellDetail?>(null)
    }
    var showCellDetailDialog by remember(activeSheetIndex, doc.sourceFilePath) {
        mutableStateOf(false)
    }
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

    // Exact CSS px (= dp in WebView viewport-width mode) needed so TopAppBar NEVER overlaps Row 1 or #/A/B/C
    val statusTopDp = if (hasStatusBarInset) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding().value
    } else {
        0f
    }
    val topInsetCssPx = remember(statusTopDp) {
        (statusTopDp + 68f).roundToInt().coerceIn(66, 150)
    }

    LaunchedEffect(useSheetJs, sheetJsReady, safeIndex) {
        if (useSheetJs && sheetJsReady) {
            webController.evaluateJs("window.selectSheet($safeIndex);")
        }
    }
    LaunchedEffect(useSheetJs, sheetJsReady, topInsetCssPx) {
        if (useSheetJs && sheetJsReady) {
            webController.evaluateJs("window.setTopPad && window.setTopPad($topInsetCssPx);")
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

    val openExternalLink: (String) -> Unit = { url ->
        if (url.isNotBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(surface.background)) {
        // Fixed-size Box: WebView NEVER resizes when TopAppBar hides/shows (zero scroll jitter!)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (useSheetJs) {
                val initScript = remember(doc.sourceFilePath) {
                    val opts = JSONObject().apply {
                        put("topPad", topInsetCssPx)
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
                    loadWithOverviewMode = false,
                    controller = webController,
                    onCellSelectedDetail = { ref, content, url ->
                        selectedCell = SelectedCellDetail(ref, content, url)
                    },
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
                val html = remember(activeSheet, surface.isDarkSurface, freezeHeaderRow, searchQuery, fontPreset, topInsetCssPx) {
                    RichOfficeHtmlRenderer.renderSpreadsheetHtml(
                        sheet = activeSheet,
                        darkCanvas = surface.isDarkSurface,
                        freezeHeader = freezeHeaderRow,
                        searchQuery = searchQuery,
                        fontPreset = fontPreset,
                        topInsetDp = topInsetCssPx
                    )
                }
                OfflineRichWebView(
                    htmlContent = html,
                    enableJsBridge = true,
                    loadWithOverviewMode = false,
                    controller = webController,
                    onCellSelectedDetail = { ref, content, url ->
                        selectedCell = SelectedCellDetail(ref, content, url)
                    },
                    onSearchMatches = onSearchMatches,
                    onSingleTap = onToggleChrome,
                    onScrollDirection = onScrollDirection,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Google Sheets Mobile style docked bottom fx bar: zero overlap with TopAppBar or Row 1, zero scroll resize!
        val hasContent = useSheetJs || (activeSheet != null && activeSheet.rows.isNotEmpty())
        if (hasContent) {
            val defaultA1 = activeSheet?.rows?.firstOrNull()?.firstOrNull().orEmpty()
            val defaultA1Url = activeSheet?.let { sh ->
                sh.hyperlinks[SpreadsheetSheet.cellKey(0, 0)] ?: RichOfficeHtmlRenderer.extractFirstUrl(defaultA1)
            }.orEmpty()
            val ref = selectedCell?.ref ?: "A1"
            val value = selectedCell?.content ?: defaultA1
            val url = selectedCell?.url ?: defaultA1Url

            Surface(
                color = palette.surfaceLowest,
                border = BorderStroke(0.5.dp, palette.surfaceStroke),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 44.dp)
                        .clickable(enabled = value.isNotBlank()) { showCellDetailDialog = true }
                        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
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
                        text = value.replace('\n', ' ').ifBlank { "—" },
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (url.isNotBlank()) {
                        Surface(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 32.dp)
                                .clickable { openExternalLink(url) },
                            shape = RoundedCornerShape(8.dp),
                            color = palette.brandContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = stringResource(R.string.open_link_action),
                                    tint = palette.brandCobalt,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = stringResource(R.string.open_link_action),
                                    color = palette.brandCobalt,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (value.isNotBlank()) {
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(value)) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.copy_text),
                                tint = palette.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom commercial sheet tabs (Google Sheets style)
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

    if (showCellDetailDialog) {
        val ref = selectedCell?.ref ?: "A1"
        val value = selectedCell?.content ?: activeSheet?.rows?.firstOrNull()?.firstOrNull().orEmpty()
        val url = selectedCell?.url.orEmpty()
        AlertDialog(
            onDismissRequest = { showCellDetailDialog = false },
            title = {
                Text(
                    text = stringResource(R.string.cell_detail_title, ref),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = value,
                        color = palette.textPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (url.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                showCellDetailDialog = false
                                openExternalLink(url)
                            }
                        ) {
                            Text(stringResource(R.string.open_link_action))
                        }
                    }
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(value))
                            showCellDetailDialog = false
                        }
                    ) {
                        Text(stringResource(R.string.copy_text))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showCellDetailDialog = false }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}
