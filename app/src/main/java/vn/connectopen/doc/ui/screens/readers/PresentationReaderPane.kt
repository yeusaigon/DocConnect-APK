package vn.connectopen.doc.ui.screens.readers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.RichOfficeHtmlRenderer
import vn.connectopen.doc.ui.components.OfflineRichWebView
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun PresentationReaderPane(
    doc: ParsedDocument.PresentationDocument,
    initialSlideIndex: Int,
    surface: ReaderSurfaceColors,
    showTabletSlideRail: Boolean,
    isTabletopPosture: Boolean,
    chromeVisible: Boolean,
    onToggleChrome: () -> Unit,
    onToggleReadAloud: () -> Unit,
    onSlideChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()

    if (doc.slides.isEmpty()) {
        Box(
            modifier = modifier.fillMaxSize().background(surface.background).clickable(onClick = onToggleChrome),
            contentAlignment = Alignment.Center
        ) {
            Text(text = stringResource(R.string.empty_doc_content), color = surface.textSecondary, fontSize = 15.sp)
        }
        return
    }

    val safeInit = initialSlideIndex.coerceIn(0, doc.slides.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeInit, pageCount = { doc.slides.size })
    val activeSlide = doc.slides[pagerState.currentPage]

    LaunchedEffect(pagerState.currentPage) {
        onSlideChanged(pagerState.currentPage)
    }

    // Foldable Tabletop Mode: Top half = crisp 16:9 slide, Bottom half = speaker notes + quick controls!
    if (isTabletopPosture) {
        Column(modifier = modifier.fillMaxSize().background(Color(0xFF090D16))) {
            val html = remember(activeSlide) {
                RichOfficeHtmlRenderer.renderSlideHtml(activeSlide, doc.media, darkStage = true)
            }
            OfflineRichWebView(
                htmlContent = html,
                mediaBytes = doc.media,
                enableJsBridge = true,
                onSingleTap = onToggleChrome,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                color = Color(0xFF111827)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${stringResource(R.string.speaker_notes).uppercase()} (${pagerState.currentPage + 1}/${doc.slides.size})",
                            color = Color(0xFFFDBA74),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = activeSlide.speakerNotes.ifBlank { activeSlide.title.ifBlank { "Slide ${activeSlide.number}" } },
                            color = Color(0xFFE2E8F0),
                            fontSize = 14.sp,
                            lineHeight = 21.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (pagerState.currentPage > 0) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                }
                            },
                            enabled = pagerState.currentPage > 0,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text(stringResource(R.string.prev_slide), fontWeight = FontWeight.Bold) }
                        FilledTonalButton(
                            onClick = onToggleReadAloud,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) { Text("TTS", fontWeight = FontWeight.Bold) }
                        FilledTonalButton(
                            onClick = {
                                if (pagerState.currentPage < doc.slides.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            },
                            enabled = pagerState.currentPage < doc.slides.lastIndex,
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = palette.badgeSlides,
                                contentColor = Color.White
                            )
                        ) { Text(stringResource(R.string.next_slide), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
        return
    }

    Row(modifier = modifier.fillMaxSize().background(if (surface.isDarkSurface) Color(0xFF090D16) else Color(0xFFE3EAF4))) {
        if (showTabletSlideRail && doc.slides.size > 1 && chromeVisible) {
            Surface(
                modifier = Modifier.width(196.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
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
                            color = if (active) palette.badgeSlides else palette.surface
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Slide ${slide.number}",
                                    color = if (active) Color.White.copy(alpha = 0.88f) else palette.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = slide.title.ifBlank { "—" },
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontSize = 12.sp,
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

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { idx ->
                val slide = doc.slides[idx]
                val html = remember(slide, surface.isDarkSurface) {
                    RichOfficeHtmlRenderer.renderSlideHtml(slide, doc.media, darkStage = surface.isDarkSurface)
                }
                OfflineRichWebView(
                    htmlContent = html,
                    mediaBytes = doc.media,
                    enableJsBridge = true,
                    onSingleTap = onToggleChrome,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Compact speaker notes & quick slide strip (only shown when chrome is visible)
            if (chromeVisible) {
                if (activeSlide.speakerNotes.isNotBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = palette.surfaceLowest,
                        border = BorderStroke(1.dp, palette.surfaceStroke)
                    ) {
                        Text(
                            text = activeSlide.speakerNotes,
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                if (doc.slides.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        doc.slides.forEachIndexed { idx, _ ->
                            val active = idx == pagerState.currentPage
                            Surface(
                                modifier = Modifier.clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                                shape = RoundedCornerShape(9.dp),
                                color = if (active) palette.badgeSlides else palette.surfaceLowest,
                                border = BorderStroke(1.dp, if (active) palette.badgeSlides else palette.surfaceStroke)
                            ) {
                                Text(
                                    text = "S${idx + 1}",
                                    color = if (active) Color.White else palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
