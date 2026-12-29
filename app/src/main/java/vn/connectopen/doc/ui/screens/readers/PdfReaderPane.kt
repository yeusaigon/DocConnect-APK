package vn.connectopen.doc.ui.screens.readers

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.MotionEvent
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.ReaderGestureMath
import vn.connectopen.doc.data.ScrollChromeGuard
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
import kotlin.math.abs
import kotlin.math.roundToInt

private val NightInvertColorMatrix = ColorMatrix(
    floatArrayOf(
        -0.92f, 0f, 0f, 0f, 240f,
        0f, -0.92f, 0f, 0f, 240f,
        0f, 0f, -0.92f, 0f, 240f,
        0f, 0f, 0f, 1f, 0f
    )
)

@Composable
fun PdfReaderPane(
    doc: ParsedDocument.PdfHandle,
    initialPage: Int,
    jumpToPageRequest: Int?,
    onJumpHandled: () -> Unit,
    surface: ReaderSurfaceColors,
    invertInDark: Boolean,
    fitWidthLocked: Boolean,
    hasStatusBarInset: Boolean,
    chromeVisible: Boolean,
    autoScrollEnabled: Boolean = false,
    autoScrollSpeedLevel: Int = 2,
    ttsActivePage: Int? = null,
    onAutoScrollEnded: () -> Unit = {},
    onPointerTouch: (Float, Float, Int, Int) -> Unit = { _, _, _, _ -> },
    onToggleChrome: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    onRequestJumpDialog: () -> Unit,
    onRenderPage: suspend (String, Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestPointerTouch by rememberUpdatedState(onPointerTouch)
    val latestAutoScrollEnded by rememberUpdatedState(onAutoScrollEnded)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPage.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
    )

    var zoomState by remember { mutableStateOf(ReaderGestureMath.ZoomState(1f, 0f, 0f)) }
    var settledRenderWidthPx by remember { mutableIntStateOf(1080) }
    var showZoomPill by remember { mutableStateOf(false) }

    LaunchedEffect(fitWidthLocked) {
        if (fitWidthLocked) {
            zoomState = zoomState.copy(offsetX = 0f)
        }
    }

    LaunchedEffect(jumpToPageRequest) {
        if (jumpToPageRequest != null && jumpToPageRequest in 0 until doc.pageCount) {
            listState.animateScrollToItem(jumpToPageRequest)
            onJumpHandled()
        }
    }

    LaunchedEffect(ttsActivePage) {
        if (ttsActivePage != null && ttsActivePage in 0 until doc.pageCount && ttsActivePage != listState.firstVisibleItemIndex) {
            listState.animateScrollToItem(ttsActivePage)
        }
    }

    LaunchedEffect(autoScrollEnabled, autoScrollSpeedLevel) {
        if (!autoScrollEnabled) return@LaunchedEffect
        val dpPerSec = when (autoScrollSpeedLevel.coerceIn(1, 5)) {
            1 -> 22f
            2 -> 36f
            3 -> 54f
            4 -> 78f
            else -> 112f
        }
        val framePx = with(density) { dpPerSec.dp.toPx() } / 60f
        while (isActive && autoScrollEnabled) {
            delay(16L)
            if (!listState.canScrollForward) {
                latestAutoScrollEnded()
                break
            }
            listState.dispatchRawDelta(framePx)
        }
    }

    LaunchedEffect(zoomState.scale) {
        if (zoomState.scale > 1.03f) {
            showZoomPill = true
            delay(1200)
            showZoomPill = false
        } else {
            showZoomPill = false
        }
    }

    val currentPage by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0)) }
    }

    LaunchedEffect(currentPage) {
        onCurrentPageChanged(currentPage)
    }

    val scrollGuard = remember(doc.renderFilePath) {
        ScrollChromeGuard(hideThresholdPx = 110, showThresholdPx = 84, topShowZonePx = 24, cooldownMs = 400L)
    }
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        val virtualY = listState.firstVisibleItemIndex * 1000 + listState.firstVisibleItemScrollOffset
        val virtualMax = if (doc.pageCount > 1) Int.MAX_VALUE else 1200
        when (scrollGuard.onScroll(virtualY, virtualMax, SystemClock.uptimeMillis())) {
            ScrollChromeGuard.Decision.HIDE_CHROME -> onScrollDirection(true)
            ScrollChromeGuard.Decision.SHOW_CHROME -> onScrollDirection(false)
            ScrollChromeGuard.Decision.NONE -> Unit
        }
    }

    val applyInvert = surface.isDarkSurface && invertInDark
    val pageColorFilter = if (applyInvert) ColorFilter.colorMatrix(NightInvertColorMatrix) else null

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            val density = LocalDensity.current
            val viewportW = with(density) { maxWidth.toPx().coerceAtLeast(320f) }
            val viewportH = with(density) { maxHeight.toPx().coerceAtLeast(320f) }
            val baseWidthPx = with(density) { (maxWidth - 16.dp).toPx().roundToInt().coerceAtLeast(720) }

            // Re-render razor-sharp HD bitmap shortly after pinch/double-tap settles
            LaunchedEffect(zoomState.scale, baseWidthPx) {
                val target = ReaderGestureMath.computePdfRenderWidthPx(baseWidthPx, zoomState.scale, maxWidthPx = 3000)
                if (target != settledRenderWidthPx) {
                    delay(180)
                    settledRenderWidthPx = target
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Passive initial-pass pointer observer for Reading Pointer (never consumes scroll/zoom!)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            latestPointerTouch(first.position.x, first.position.y, MotionEvent.ACTION_DOWN, 1)
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) {
                                    val last = event.changes.firstOrNull()
                                    if (last != null) {
                                        latestPointerTouch(last.position.x, last.position.y, MotionEvent.ACTION_UP, 1)
                                    }
                                    break
                                }
                                val c = pressed.first()
                                latestPointerTouch(c.position.x, c.position.y, MotionEvent.ACTION_MOVE, pressed.size)
                            }
                        }
                    }
                    // Tap toggles immersive chrome; double-tap zooms 1x <-> 2.4x RIGHT AT FINGER POINT
                    .pointerInput(viewportW, viewportH, fitWidthLocked) {
                        detectTapGestures(
                            onTap = { onToggleChrome() },
                            onDoubleTap = { tapOffset ->
                                zoomState = if (zoomState.scale > 1.15f) {
                                    ReaderGestureMath.ZoomState(1f, 0f, 0f)
                                } else {
                                    ReaderGestureMath.applyFocalZoom(
                                        current = zoomState,
                                        zoomFactor = 2.4f,
                                        focusX = tapOffset.x,
                                        focusY = tapOffset.y,
                                        viewportW = viewportW,
                                        viewportH = viewportH,
                                        maxScale = 5f,
                                        lockHorizontal = fitWidthLocked
                                    )
                                }
                            }
                        )
                    }
                    // Always-active multi-touch pinch (works immediately from 1.0x!) + smooth vertical page flow when zoomed
                    .pointerInput(viewportW, viewportH, fitWidthLocked) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    val zoomChange = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (abs(zoomChange - 1f) > 0.002f || pan != androidx.compose.ui.geometry.Offset.Zero) {
                                        zoomState = ReaderGestureMath.applyFocalZoom(
                                            current = zoomState,
                                            zoomFactor = zoomChange,
                                            panX = pan.x,
                                            panY = pan.y,
                                            focusX = centroid.x,
                                            focusY = centroid.y,
                                            viewportW = viewportW,
                                            viewportH = viewportH,
                                            minScale = 1f,
                                            maxScale = 5f,
                                            lockHorizontal = fitWidthLocked
                                        )
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                } else if (pressedCount == 1 && zoomState.scale > 1.02f) {
                                    val pan = event.calculatePan()
                                    if (abs(pan.x) > 0.5f || abs(pan.y) > 0.5f) {
                                        val nextX = if (fitWidthLocked) {
                                            0f
                                        } else {
                                            ReaderGestureMath.clampHorizontalOffset(
                                                offsetX = zoomState.offsetX + pan.x,
                                                scale = zoomState.scale,
                                                viewportWidthPx = viewportW
                                            )
                                        }
                                        zoomState = zoomState.copy(offsetX = nextX)
                                        // Smoothly scroll vertical PDF pages even while zoomed in (Google Drive style)
                                        if (abs(pan.y) > 0.5f) {
                                            listState.dispatchRawDelta(-pan.y / zoomState.scale)
                                        }
                                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomState.scale
                            scaleY = zoomState.scale
                            translationX = if (fitWidthLocked) 0f else zoomState.offsetX
                            translationY = 0f
                        },
                    contentPadding = PaddingValues(
                        start = 8.dp,
                        end = 8.dp,
                        top = if (hasStatusBarInset) 98.dp else 72.dp,
                        bottom = 36.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    items(doc.pageCount, key = { it }) { pageIndex ->
                        val desiredWidth = if (abs(pageIndex - currentPage) <= 1) {
                            settledRenderWidthPx
                        } else {
                            baseWidthPx
                        }
                        PdfPageCard(
                            pdfPath = doc.renderFilePath,
                            pageIndex = pageIndex,
                            renderWidthPx = desiredWidth,
                            placeholderAspectRatio = doc.pageAspectRatios.getOrNull(pageIndex) ?: 0.707f,
                            colorFilter = pageColorFilter,
                            borderColor = surface.border,
                            onRenderPage = onRenderPage
                        )
                    }
                }

                // Transient zoom percentage pill (auto-hides after 1.2s)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showZoomPill,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 74.dp, end = 14.dp)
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

                // Single minimalist page counter pill (tap to jump to any page; fades with chrome)
                androidx.compose.animation.AnimatedVisibility(
                    visible = doc.pageCount > 0 && (chromeVisible || listState.isScrollInProgress),
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 14.dp, bottom = 18.dp)
                ) {
                    Surface(
                        modifier = Modifier.clickable(onClick = onRequestJumpDialog),
                        shape = RoundedCornerShape(999.dp),
                        color = palette.brandDeep.copy(alpha = 0.86f),
                        shadowElevation = 4.dp
                    ) {
                        Text(
                            text = stringResource(R.string.page_counter, currentPage + 1, doc.pageCount),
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
}

@Composable
private fun PdfPageCard(
    pdfPath: String,
    pageIndex: Int,
    renderWidthPx: Int,
    placeholderAspectRatio: Float,
    colorFilter: ColorFilter?,
    borderColor: Color,
    onRenderPage: suspend (String, Int, Int) -> Bitmap?
) {
    // Keep previous lower-res bitmap visible while HD bitmap renders (zero white flash on zoom!)
    var bitmap by remember(pdfPath, pageIndex) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pdfPath, pageIndex, renderWidthPx) {
        val rendered = onRenderPage(pdfPath, pageIndex, renderWidthPx)
        if (rendered != null) {
            bitmap = rendered
        }
    }

    val bmp = bitmap
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (bmp != null) {
                    Modifier.aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                } else {
                    Modifier.aspectRatio(placeholderAspectRatio.coerceIn(0.35f, 2.8f))
                }
            ),
        shape = RoundedCornerShape(6.dp),
        color = Color.White,
        border = BorderStroke(0.5.dp, borderColor)
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = stringResource(R.string.page_label, pageIndex + 1),
                contentScale = ContentScale.Fit,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}
