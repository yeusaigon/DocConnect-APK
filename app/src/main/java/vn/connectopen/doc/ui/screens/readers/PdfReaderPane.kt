package vn.connectopen.doc.ui.screens.readers

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors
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
    showTabletPageRail: Boolean,
    onToggleFitWidth: () -> Unit,
    onToggleNightInvert: () -> Unit,
    onRenderPage: suspend (String, Int, Int) -> Bitmap?,
    onCurrentPageChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialPage.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
    )

    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(fitWidthLocked) {
        if (fitWidthLocked) {
            offset = Offset(0f, offset.y)
            if (scale < 1.05f) offset = Offset.Zero
        }
    }

    LaunchedEffect(jumpToPageRequest) {
        if (jumpToPageRequest != null && jumpToPageRequest in 0 until doc.pageCount) {
            listState.animateScrollToItem(jumpToPageRequest)
            onJumpHandled()
        }
    }

    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
        scale = nextScale
        offset = if (nextScale > 1.02f) {
            Offset(
                x = if (fitWidthLocked) 0f else (offset.x + panChange.x).coerceIn(-900f, 900f),
                y = (offset.y + panChange.y).coerceIn(-600f, 600f)
            )
        } else {
            Offset.Zero
        }
    }

    val currentPage by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0)) }
    }

    LaunchedEffect(currentPage) {
        onCurrentPageChanged(currentPage)
    }

    val applyInvert = surface.isDarkSurface && invertInDark
    val pageColorFilter = if (applyInvert) ColorFilter.colorMatrix(NightInvertColorMatrix) else null

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (showTabletPageRail && doc.pageCount > 1) {
            Surface(
                modifier = Modifier.width(126.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(doc.pageCount) { idx ->
                        val active = idx == currentPage
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                                .clickable {
                                    scope.launch { listState.animateScrollToItem(idx) }
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) palette.brandCobalt else palette.surface,
                            border = BorderStroke(1.dp, if (active) palette.brandCobalt else Color.Transparent)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = stringResource(R.string.page_label, idx + 1),
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .pointerInput(fitWidthLocked) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.0f
                            }
                        }
                    )
                }
                .then(
                    if (scale > 1.02f) {
                        Modifier.transformable(state = transformState)
                    } else {
                        Modifier
                    }
                )
        ) {
            val density = LocalDensity.current
            val targetRenderWidthPx = with(density) { (maxWidth - 24.dp).toPx().roundToInt().coerceAtLeast(720) }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = if (fitWidthLocked) 0f else offset.x,
                        translationY = offset.y
                    ),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 92.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(doc.pageCount, key = { it }) { pageIndex ->
                    PdfPageCard(
                        pdfPath = doc.renderFilePath,
                        pageIndex = pageIndex,
                        renderWidthPx = targetRenderWidthPx,
                        colorFilter = pageColorFilter,
                        borderColor = surface.border,
                        onRenderPage = onRenderPage
                    )
                }
            }

            // M3 Expressive Brand Floating Toolbar (Large contrasty buttons)
            if (doc.pageCount > 0) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = palette.brandDeep,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToolbarPill(
                            text = "−",
                            onClick = {
                                val next = (scale - 0.25f).coerceAtLeast(1f)
                                scale = next
                                if (next <= 1.02f) offset = Offset.Zero
                            }
                        )
                        ToolbarPill(
                            text = "${(scale * 100).roundToInt()}%",
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        )
                        ToolbarPill(
                            text = "+",
                            onClick = { scale = (scale + 0.25f).coerceAtMost(4f) }
                        )
                        ToolbarPill(
                            text = stringResource(R.string.page_counter, currentPage + 1, doc.pageCount),
                            highlighted = true,
                            onClick = {
                                val nextIdx = (currentPage + 1) % doc.pageCount
                                scope.launch { listState.animateScrollToItem(nextIdx) }
                            }
                        )
                        ToolbarPill(
                            text = stringResource(R.string.fit_width_label),
                            highlighted = fitWidthLocked,
                            onClick = onToggleFitWidth
                        )
                        ToolbarPill(
                            text = stringResource(R.string.night_mode_short),
                            highlighted = applyInvert,
                            onClick = onToggleNightInvert
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolbarPill(
    text: String,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(13.dp),
        color = if (highlighted) palette.brandSky else Color.White.copy(alpha = 0.16f)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (highlighted) Color(0xFF001B4D) else Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PdfPageCard(
    pdfPath: String,
    pageIndex: Int,
    renderWidthPx: Int,
    colorFilter: ColorFilter?,
    borderColor: Color,
    onRenderPage: suspend (String, Int, Int) -> Bitmap?
) {
    var bitmap by remember(pdfPath, pageIndex, renderWidthPx) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pdfPath, pageIndex, renderWidthPx) {
        bitmap = onRenderPage(pdfPath, pageIndex, renderWidthPx)
    }

    val bmp = bitmap
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (bmp != null) {
                    Modifier.aspectRatio(bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat())
                } else {
                    Modifier.aspectRatio(0.707f)
                }
            ),
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
        border = BorderStroke(1.dp, borderColor)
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
