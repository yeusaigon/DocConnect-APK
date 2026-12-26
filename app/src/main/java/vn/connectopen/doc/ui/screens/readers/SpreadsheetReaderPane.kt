package vn.connectopen.doc.ui.screens.readers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SpreadsheetReaderPane(
    doc: ParsedDocument.SpreadsheetDocument,
    activeSheetIndex: Int,
    onSelectSheet: (Int) -> Unit,
    surface: ReaderSurfaceColors,
    freezeHeaderRow: Boolean,
    searchQuery: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val clipboard = LocalClipboardManager.current
    val hScroll = rememberScrollState()
    var inspectedCell by remember { mutableStateOf<Pair<String, String>?>(null) }
    var sheetScale by remember { mutableFloatStateOf(1f) }
    var showZoomPill by remember { mutableStateOf(false) }

    LaunchedEffect(showZoomPill, sheetScale) {
        if (showZoomPill) {
            delay(1100)
            showZoomPill = false
        }
    }

    val safeIndex = activeSheetIndex.coerceIn(0, (doc.sheets.size - 1).coerceAtLeast(0))
    val activeSheet = doc.sheets.getOrNull(safeIndex)
    val colWidth = (128f * sheetScale).dp
    val rowNumWidth = (46f * sheetScale).dp
    val cellFontSp = (13f * sheetScale).coerceIn(9.5f, 24f)
    val rowMinHeight = (42f * sheetScale).dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surface.background)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } >= 2) {
                            val zoom = event.calculateZoom()
                            if (abs(zoom - 1f) > 0.008f) {
                                sheetScale = ReaderGestureMath.computeSpreadsheetScale(sheetScale, zoom)
                                showZoomPill = true
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (doc.sheets.size > 1) {
                ScrollableTabRow(
                    selectedTabIndex = safeIndex,
                    containerColor = palette.surfaceLowest,
                    contentColor = palette.brandCobalt,
                    edgePadding = 12.dp
                ) {
                    doc.sheets.forEachIndexed { idx, sheet ->
                        Tab(
                            selected = idx == safeIndex,
                            onClick = { onSelectSheet(idx) },
                            text = {
                                Text(
                                    text = sheet.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (idx == safeIndex) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            if (activeSheet == null || activeSheet.rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.empty_doc_content),
                        color = surface.textSecondary,
                        fontSize = 15.sp
                    )
                }
            } else {
                val colCount = activeSheet.maxColumns.coerceAtLeast(1)
                val colHeaders = remember(colCount) {
                    (0 until colCount).map { TextNormalizeUtils.columnIndexToName(it) }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.surfaceLowest)
                        .horizontalScroll(hScroll)
                ) {
                    Box(modifier = Modifier.width(rowNumWidth).height((32f * sheetScale).dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "#",
                            color = palette.textSecondary,
                            fontSize = (11.5f * sheetScale).coerceIn(9f, 18f).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    colHeaders.forEach { letter ->
                        Box(
                            modifier = Modifier.width(colWidth).height((32f * sheetScale).dp).padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = letter,
                                color = palette.textSecondary,
                                fontSize = (11.5f * sheetScale).coerceIn(9f, 18f).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                HorizontalDivider(color = surface.border)

                val dataRows = if (freezeHeaderRow && activeSheet.rows.isNotEmpty()) {
                    val firstRow = activeSheet.rows.first()
                    SheetRowLine(
                        rowNumber = 1,
                        cells = firstRow,
                        colCount = colCount,
                        colWidth = colWidth,
                        rowNumWidth = rowNumWidth,
                        rowMinHeight = rowMinHeight,
                        cellFontSp = cellFontSp,
                        isHeader = true,
                        searchQuery = searchQuery,
                        surface = surface,
                        hScrollModifier = Modifier.horizontalScroll(hScroll),
                        onCellClick = { colIdx, text ->
                            inspectedCell = "${TextNormalizeUtils.columnIndexToName(colIdx)}1" to text
                        }
                    )
                    HorizontalDivider(color = palette.brandCobalt.copy(alpha = 0.4f))
                    activeSheet.rows.drop(1)
                } else {
                    activeSheet.rows
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    itemsIndexed(dataRows) { idx, row ->
                        val actualRowNumber = if (freezeHeaderRow) idx + 2 else idx + 1
                        SheetRowLine(
                            rowNumber = actualRowNumber,
                            cells = row,
                            colCount = colCount,
                            colWidth = colWidth,
                            rowNumWidth = rowNumWidth,
                            rowMinHeight = rowMinHeight,
                            cellFontSp = cellFontSp,
                            isHeader = false,
                            searchQuery = searchQuery,
                            surface = surface,
                            hScrollModifier = Modifier.horizontalScroll(hScroll),
                            onCellClick = { colIdx, text ->
                                inspectedCell = "${TextNormalizeUtils.columnIndexToName(colIdx)}$actualRowNumber" to text
                            }
                        )
                        HorizontalDivider(color = surface.border)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = showZoomPill,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 74.dp, end = 14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.brandDeep.copy(alpha = 0.88f)
            ) {
                Text(
                    text = stringResource(R.string.zoom_indicator_percent, (sheetScale * 100).roundToInt()),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clickable { sheetScale = 1f }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    inspectedCell?.let { (ref, content) ->
        AlertDialog(
            onDismissRequest = { inspectedCell = null },
            title = { Text(text = stringResource(R.string.cell_detail_title, ref), fontWeight = FontWeight.Bold) },
            text = { Text(text = content.ifEmpty { "—" }, fontSize = 15.sp) },
            confirmButton = {
                TextButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(content))
                        inspectedCell = null
                    }
                ) {
                    Text(text = stringResource(R.string.copy_text))
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectedCell = null }) {
                    Text(text = stringResource(R.string.close))
                }
            }
        )
    }
}

@Composable
private fun SheetRowLine(
    rowNumber: Int,
    cells: List<String>,
    colCount: Int,
    colWidth: Dp,
    rowNumWidth: Dp,
    rowMinHeight: Dp,
    cellFontSp: Float,
    isHeader: Boolean,
    searchQuery: String,
    surface: ReaderSurfaceColors,
    hScrollModifier: Modifier,
    onCellClick: (Int, String) -> Unit
) {
    val palette = LocalBrandPalette.current
    val rowBg = when {
        isHeader -> palette.brandContainer.copy(alpha = 0.7f)
        rowNumber % 2 == 0 -> surface.cardBackground.copy(alpha = 0.55f)
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(hScrollModifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(rowNumWidth).defaultMinSize(minHeight = rowMinHeight),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = rowNumber.toString(),
                color = surface.textSecondary,
                fontSize = (cellFontSp - 1.5f).coerceAtLeast(8.5f).sp,
                fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Medium
            )
        }
        for (c in 0 until colCount) {
            val value = cells.getOrElse(c) { "" }
            val matched = searchQuery.isNotBlank() && value.contains(searchQuery.trim(), ignoreCase = true)
            Surface(
                modifier = Modifier
                    .width(colWidth)
                    .defaultMinSize(minHeight = rowMinHeight)
                    .clickable { onCellClick(c, value) },
                color = if (matched) Color(0x55FACC15) else Color.Transparent,
                border = BorderStroke(0.5.dp, surface.border.copy(alpha = 0.4f))
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = value,
                        color = surface.textPrimary,
                        fontSize = cellFontSp.sp,
                        fontWeight = if (isHeader || matched) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
