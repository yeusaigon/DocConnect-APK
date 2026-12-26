package vn.connectopen.doc.ui.screens.readers

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.PresentationSlide
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun PresentationReaderPane(
    doc: ParsedDocument.PresentationDocument,
    initialSlideIndex: Int,
    surface: ReaderSurfaceColors,
    fontSizeSp: Float,
    showTabletSlideRail: Boolean,
    onSlideChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    var pagerMode by rememberSaveable { mutableStateOf(true) }
    var currentSlideIdx by rememberSaveable {
        mutableIntStateOf(initialSlideIndex.coerceIn(0, (doc.slides.size - 1).coerceAtLeast(0)))
    }

    if (doc.slides.isEmpty()) {
        Box(modifier = modifier.fillMaxSize().background(surface.background), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.empty_doc_content), color = surface.textSecondary, fontSize = 15.sp)
        }
        return
    }

    Row(modifier = modifier.fillMaxSize().background(surface.background)) {
        if (showTabletSlideRail && doc.slides.size > 1) {
            Surface(
                modifier = Modifier.width(210.dp).fillMaxHeight(),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(doc.slides) { idx, slide ->
                        val active = idx == currentSlideIdx
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clickable {
                                    currentSlideIdx = idx
                                    onSlideChanged(idx)
                                    if (!pagerMode) scope.launch { listState.animateScrollToItem(idx) }
                                },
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

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.progress_slide_format, currentSlideIdx + 1, doc.slides.size),
                    color = surface.textSecondary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChip(
                        label = stringResource(R.string.slide_mode_pager),
                        selected = pagerMode,
                        onClick = { pagerMode = true }
                    )
                    ModeChip(
                        label = stringResource(R.string.slide_mode_list),
                        selected = !pagerMode,
                        onClick = { pagerMode = false }
                    )
                }
            }

            if (pagerMode) {
                val activeSlide = doc.slides.getOrElse(currentSlideIdx) { doc.slides.first() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    SlideCard(
                        slide = activeSlide,
                        media = doc.media,
                        surface = surface,
                        fontSizeSp = fontSizeSp,
                        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (currentSlideIdx > 0) {
                                currentSlideIdx -= 1
                                onSlideChanged(currentSlideIdx)
                            }
                        },
                        enabled = currentSlideIdx > 0,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.tonalButtonBg,
                            contentColor = palette.textPrimary
                        )
                    ) {
                        Text(text = stringResource(R.string.prev_slide), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = {
                            if (currentSlideIdx < doc.slides.lastIndex) {
                                currentSlideIdx += 1
                                onSlideChanged(currentSlideIdx)
                            }
                        },
                        enabled = currentSlideIdx < doc.slides.lastIndex,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White
                        )
                    ) {
                        Text(text = stringResource(R.string.next_slide), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(doc.slides) { _, slide ->
                        SlideCard(
                            slide = slide,
                            media = doc.media,
                            surface = surface,
                            fontSizeSp = fontSizeSp,
                            modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier.defaultMinSize(minHeight = 38.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) palette.brandContainer else palette.surfaceLowest,
        border = BorderStroke(1.dp, if (selected) palette.brandCobalt else palette.surfaceStroke)
    ) {
        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                color = if (selected) palette.brandCobalt else palette.textSecondary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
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
