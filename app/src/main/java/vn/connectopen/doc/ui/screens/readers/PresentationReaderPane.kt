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
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.PresentationSlide
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun PresentationReaderPane(
    doc: ParsedDocument.PresentationDocument,
    initialSlideIndex: Int,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    showTabletSlideRail: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onSlideChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()

    if (doc.slides.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(surface.background)
                .pointerInput(Unit) { detectTapGestures(onTap = { onToggleChrome() }) },
            contentAlignment = Alignment.Center
        ) {
            Text(text = stringResource(R.string.empty_doc_content), color = surface.textSecondary, fontSize = 15.sp)
        }
        return
    }

    val safeInit = initialSlideIndex.coerceIn(0, doc.slides.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInit, pageCount = { doc.slides.size })
    var zoomState by remember(pagerState.currentPage) { mutableStateOf(ReaderGestureMath.ZoomState(1f, 0f, 0f)) }
    var showZoomPill by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        onSlideChanged(pagerState.currentPage)
    }

    LaunchedEffect(zoomState.scale) {
        if (zoomState.scale > 1.03f) {
            showZoomPill = true
            delay(1100)
            showZoomPill = false
        } else {
            showZoomPill = false
        }
    }

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (showTabletSlideRail && doc.slides.size > 1 && chromeVisible) {
            Surface(
                modifier = Modifier.width(204.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 76.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(doc.slides) { idx, slide ->
                        val active = idx == pagerState.currentPage
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) palette.brandCobalt else palette.surface
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Slide ${slide.number}",
                                    color = if (active) Color.White.copy(alpha = 0.85f) else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = slide.title.ifBlank { "—" },
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val density = LocalDensity.current
            val viewportW = with(density) { maxWidth.toPx().coerceAtLeast(320f) }
            val viewportH = with(density) { maxHeight.toPx().coerceAtLeast(320f) }

            HorizontalPager(
                state = pagerState,
                userScrollEnabled = zoomState.scale <= 1.02f,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(viewportW, viewportH) {
                        detectTapGestures(
                            onTap = { onToggleChrome() },
                            onDoubleTap = { tap ->
                                zoomState = if (zoomState.scale > 1.15f) {
                                    ReaderGestureMath.ZoomState(1f, 0f, 0f)
                                } else {
                                    ReaderGestureMath.applyFocalZoom(
                                        current = zoomState,
                                        zoomFactor = 2.2f,
                                        focusX = tap.x,
                                        focusY = tap.y,
                                        viewportW = viewportW,
                                        viewportH = viewportH,
                                        maxScale = 4f
                                    )
                                }
                            }
                        )
                    }
                    .pointerInput(viewportW, viewportH) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val count = event.changes.count { it.pressed }
                                if (count >= 2) {
                                    val zoom = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (abs(zoom - 1f) > 0.002f) {
                                        zoomState = ReaderGestureMath.applyFocalZoom(
                                            current = zoomState,
                                            zoomFactor = zoom,
                                            panX = pan.x,
                                            panY = pan.y,
                                            focusX = centroid.x,
                                            focusY = centroid.y,
                                            viewportW = viewportW,
                                            viewportH = viewportH,
                                            minScale = 1f,
                                            maxScale = 4f
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } else if (count == 1 && zoomState.scale > 1.02f) {
                                    val pan = event.calculatePan()
                                    zoomState = zoomState.copy(
                                        offsetX = ReaderGestureMath.clampHorizontalOffset(zoomState.offsetX + pan.x, zoomState.scale, viewportW),
                                        offsetY = ReaderGestureMath.clampVerticalOffset(zoomState.offsetY + pan.y, zoomState.scale, viewportH)
                                    )
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) { pageIdx ->
                val slide = doc.slides[pageIdx]
                val isActive = pageIdx == pagerState.currentPage
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    SlideCard(
                        slide = slide,
                        media = doc.media,
                        surface = surface,
                        fontSizeSp = fontSizeSp,
                        modifier = Modifier
                            .widthIn(max = 860.dp)
                            .fillMaxWidth()
                            .graphicsLayer {
                                if (isActive) {
                                    scaleX = zoomState.scale
                                    scaleY = zoomState.scale
                                    translationX = zoomState.offsetX
                                    translationY = zoomState.offsetY
                                }
                            }
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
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
                        text = stringResource(R.string.zoom_indicator_percent, (zoomState.scale * 100).roundToInt()),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clickable { zoomState = ReaderGestureMath.ZoomState(1f, 0f, 0f) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Minimal slide counter pill bottom-right (no bulky Prev/Next buttons blocking screen!)
            androidx.compose.animation.AnimatedVisibility(
                visible = chromeVisible || pagerState.isScrollInProgress,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 18.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.brandDeep.copy(alpha = 0.86f),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = stringResource(R.string.page_counter, pagerState.currentPage + 1, doc.slides.size),
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SlideCard(
    slide: PresentationSlide,
    media: Map<String, ByteArray>,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = surface.cardBackground,
        border = BorderStroke(1.dp, surface.border)
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = RoundedCornerShape(8.dp), color = palette.badgeSlidesBg) {
                Text(
                    text = "SLIDE ${slide.number}",
                    color = palette.badgeSlides,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            if (slide.title.isNotBlank()) {
                Text(
                    text = slide.title,
                    color = surface.textPrimary,
                    fontSize = (fontSizeSp + 5f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = (fontSizeSp + 10f).sp
                )
            }

            slide.body.forEach { para ->
                Text(
                    text = "• ${para.text}",
                    color = surface.textPrimary,
                    fontSize = fontSizeSp.sp,
                    fontWeight = if (para.isBold) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = (fontSizeSp * 1.45f).sp,
                    modifier = Modifier.padding(start = (para.level * 14).dp)
                )
            }

            slide.tables.forEach { table ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = surface.background,
                    border = BorderStroke(1.dp, surface.border)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        table.forEachIndexed { rIdx, row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                row.forEach { cell ->
                                    Text(
                                        text = cell,
                                        color = surface.textPrimary,
                                        fontSize = (fontSizeSp - 2f).coerceAtLeast(12f).sp,
                                        fontWeight = if (rIdx == 0) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (rIdx < table.lastIndex) HorizontalDivider(color = surface.border)
                        }
                    }
                }
            }

            slide.imageKeys.forEach { key ->
                val bytes = media[key]
                val bmp = remember(key) { bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) } }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = slide.title,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (slide.speakerNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = surface.border)
                Text(
                    text = stringResource(R.string.speaker_notes).uppercase(),
                    color = surface.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = slide.speakerNotes,
                    color = surface.textSecondary,
                    fontSize = (fontSizeSp - 2f).coerceAtLeast(12.5f).sp,
                    lineHeight = (fontSizeSp * 1.35f).sp
                )
            }
        }
    }
}
