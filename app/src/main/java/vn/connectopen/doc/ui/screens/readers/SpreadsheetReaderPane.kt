package vn.connectopen.doc.ui.screens.readers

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun SpreadsheetReaderPane(
    doc: ParsedDocument.SpreadsheetDocument,
    activeSheetIndex: Int,
    onSelectSheet: (Int) -> Unit,
    surface: ReaderSurfaceColors,
    freezeHeaderRow: Boolean,
    searchQuery: String,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val clipboard = LocalClipboardManager.current
    var selectedCell by remember(activeSheetIndex) { mutableStateOf<Pair<String, String>?>(null) }

    val safeIndex = activeSheetIndex.coerceIn(0, (doc.sheets.size - 1).coerceAtLeast(0))
    val activeSheet = doc.sheets.getOrNull(safeIndex)

    Column(modifier = modifier.fillMaxSize().background(surface.background)) {
        // Commercial Formula / Cell Inspection Bar (fx)
        if (activeSheet != null && activeSheet.rows.isNotEmpty() && chromeVisible) {
            val ref = selectedCell?.first ?: "A1"
            val value = selectedCell?.second ?: activeSheet.rows.firstOrNull()?.firstOrNull().orEmpty()
            Surface(
                color = palette.surfaceLowest,
                border = BorderStroke(0.5.dp, palette.surfaceStroke)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (value.isNotBlank()) clipboard.setText(AnnotatedString(value))
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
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

        if (activeSheet == null || activeSheet.rows.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.empty_doc_content),
                    color = surface.textSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            val html = remember(activeSheet, surface.isDarkSurface, freezeHeaderRow, searchQuery) {
                RichOfficeHtmlRenderer.renderSpreadsheetHtml(
                    sheet = activeSheet,
                    darkCanvas = surface.isDarkSurface,
                    freezeHeader = freezeHeaderRow,
                    searchQuery = searchQuery
                )
            }
            OfflineRichWebView(
                htmlContent = html,
                enableJsBridge = true,
                onCellSelected = { ref, content -> selectedCell = ref to content },
                onSingleTap = onToggleChrome,
                onScrollDirection = onScrollDirection,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }

        // Bottom commercial sheet tabs (Excel Mobile / Google Sheets style)
        if (doc.sheets.size > 1) {
            ScrollableTabRow(
                selectedTabIndex = safeIndex,
                containerColor = palette.surfaceLowest,
                contentColor = palette.badgeExcel,
                edgePadding = 10.dp
            ) {
                doc.sheets.forEachIndexed { idx, sheet ->
                    Tab(
                        selected = idx == safeIndex,
                        onClick = { onSelectSheet(idx) },
                        text = {
                            Text(
                                text = sheet.name,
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
