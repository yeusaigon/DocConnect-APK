package vn.connectopen.doc.ui.screens.readers

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.data.WordAlign
import vn.connectopen.doc.data.WordBlock
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun WordReaderPane(
    doc: ParsedDocument.WordDocument,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    searchQuery: String,
    showTabletOutlineRail: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    listState: LazyListState = rememberLazyListState(),
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()
    var localFontSp by remember(fontSizeSp) { mutableFloatStateOf(fontSizeSp) }
    var showSizePill by remember { mutableStateOf(false) }

    LaunchedEffect(showSizePill, localFontSp) {
        if (showSizePill) {
            delay(1100)
            showSizePill = false
        }
    }

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (showTabletOutlineRail && doc.outline.isNotEmpty() && chromeVisible) {
            Surface(
                modifier = Modifier.width(232.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 76.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Text(
                            text = stringResource(R.string.outline_toc).uppercase(),
                            color = palette.textSecondary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                    itemsIndexed(doc.outline) { _, item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                                .clickable { scope.launch { listState.animateScrollToItem(item.blockIndex) } },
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
                                    top = 9.dp,
                                    bottom = 9.dp
                                )
                            )
                        }
                    }
                }
            }
        }

        if (doc.blocks.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.empty_doc_content),
                    color = surface.textSecondary,
                    fontSize = 15.sp
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var changed = false
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2) {
                                    val zoom = event.calculateZoom()
                                    if (abs(zoom - 1f) > 0.008f) {
                                        localFontSp = ReaderGestureMath.computePinchedFontSizeSp(localFontSp, zoom)
                                        showSizePill = true
                                        changed = true
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (changed) onFontSizeChange(localFontSp)
                        }
                    }
            ) {
                SelectionContainer(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(doc.blocks) { _, block ->
                            Box(modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth()) {
                                when (block) {
                                    is WordBlock.Paragraph -> {
                                        val size = when (block.headingLevel) {
                                            1 -> (localFontSp + 7f).sp
                                            2 -> (localFontSp + 4f).sp
                                            3 -> (localFontSp + 2f).sp
                                            else -> localFontSp.sp
                                        }
                                        val textAlign = when (block.align) {
                                            WordAlign.CENTER -> TextAlign.Center
                                            WordAlign.END -> TextAlign.End
                                            WordAlign.START -> TextAlign.Start
                                        }
                                        val annotated = remember(block, searchQuery) {
                                            buildHighlightedParagraph(block, searchQuery)
                                        }
                                        Text(
                                            text = annotated,
                                            color = surface.textPrimary,
                                            fontSize = size,
                                            lineHeight = (size.value * 1.48f).sp,
                                            textAlign = textAlign,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = if (block.isListItem) 10.dp else 0.dp,
                                                    top = if (block.headingLevel > 0) 6.dp else 0.dp
                                                )
                                        )
                                    }
                                    is WordBlock.Table -> {
                                        WordTableView(
                                            rows = block.rows,
                                            surface = surface,
                                            fontSizeSp = (localFontSp - 1.5f).coerceAtLeast(11f)
                                        )
                                    }
                                    is WordBlock.Image -> {
                                        val bytes = doc.media[block.mediaKey]
                                        val bmp = remember(block.mediaKey) {
                                            bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                                        }
                                        if (bmp != null) {
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = block.contentDescription,
                                                contentScale = ContentScale.FillWidth,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = showSizePill,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = 74.dp, end = 14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.brandDeep.copy(alpha = 0.88f)
                    ) {
                        Text(
                            text = stringResource(R.string.font_indicator_sp, localFontSp.roundToInt()),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WordTableView(
    rows: List<List<String>>,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = surface.cardBackground,
        border = BorderStroke(1.dp, surface.border)
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            rows.forEachIndexed { rowIdx, row ->
                Row(
                    modifier = Modifier.background(
                        if (rowIdx == 0) surface.textPrimary.copy(alpha = 0.06f) else Color.Transparent
                    )
                ) {
                    row.forEach { cell ->
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = cell,
                                color = surface.textPrimary,
                                fontSize = fontSizeSp.sp,
                                fontWeight = if (rowIdx == 0) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun buildHighlightedParagraph(
    block: WordBlock.Paragraph,
    searchQuery: String
): AnnotatedString = buildAnnotatedString {
    if (block.listBullet.isNotEmpty()) append(block.listBullet)
    for (run in block.runs) {
        val start = length
        append(run.text)
        val end = length
        val decor = when {
            run.underline && run.strike -> TextDecoration.combine(
                listOf(TextDecoration.Underline, TextDecoration.LineThrough)
            )
            run.underline -> TextDecoration.Underline
            run.strike -> TextDecoration.LineThrough
            else -> TextDecoration.None
        }
        addStyle(
            style = SpanStyle(
                fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = decor
            ),
            start = start,
            end = end
        )
    }
    if (searchQuery.isNotBlank()) {
        val full = toString()
        val needle = searchQuery.trim()
        var idx = full.indexOf(needle, ignoreCase = true)
        while (idx >= 0) {
            addStyle(
                style = SpanStyle(
                    background = Color(0xFFFACC15),
                    color = Color(0xFF111827),
                    fontWeight = FontWeight.Bold
                ),
                start = idx,
                end = idx + needle.length
            )
            idx = full.indexOf(needle, startIndex = idx + needle.length, ignoreCase = true)
        }
    }
}
