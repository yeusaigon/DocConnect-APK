package vn.connectopen.doc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.data.LibraryFilter
import vn.connectopen.doc.data.RecentDocEntry
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.ConciseBanner
import vn.connectopen.doc.ui.components.FormatBadgePill
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    state: DocUiState,
    filteredDocs: List<RecentDocEntry>,
    onSearchChange: (String) -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onOpenPicker: () -> Unit,
    onGrantFolder: () -> Unit,
    onSelectDoc: (RecentDocEntry) -> Unit,
    onTogglePin: (RecentDocEntry) -> Unit,
    onRemoveDoc: (RecentDocEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val haptic = LocalHapticFeedback.current

    val pdfCount = state.recentDocs.count { it.format == DocFormat.PDF }
    val wordCount = state.recentDocs.count { it.format == DocFormat.DOCX }
    val excelCount = state.recentDocs.count { it.format == DocFormat.XLSX || it.format == DocFormat.CSV }
    val slideCount = state.recentDocs.count { it.format == DocFormat.PPTX }

    val resumeCandidate = state.recentDocs
        .filter { it.lastOpenedMillis > 0L && it.totalPagesOrSlides > 1 }
        .maxByOrNull { it.lastOpenedMillis }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
    ) {
        // Search Bar
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = {
                Text(
                    text = stringResource(R.string.search_documents_hint),
                    color = palette.textSecondary,
                    fontSize = 14.sp
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = palette.textSecondary
                )
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = null,
                            tint = palette.textSecondary
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = palette.surfaceLowest,
                unfocusedContainerColor = palette.surfaceLowest,
                focusedBorderColor = palette.brandCobalt,
                unfocusedBorderColor = palette.surfaceStroke,
                focusedTextColor = palette.textPrimary,
                unfocusedTextColor = palette.textPrimary
            )
        )

        if (state.isScanningFolders) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = palette.brandCobalt
            )
        }

        if (filteredDocs.isEmpty() && state.recentDocs.isEmpty()) {
            LibraryEmptyState(
                hasFilterOrSearch = false,
                onGrantFolder = onGrantFolder,
                onOpenPicker = onOpenPicker,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            val pinned = filteredDocs.filter { it.isPinned }
            val recent = filteredDocs.filterNot { it.isPinned }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.syncSummaryBanner?.let { banner ->
                    item(key = "sync_banner") {
                        ConciseBanner(text = banner)
                    }
                }

                // Colorful Category Counter Strip (1-tap filter)
                item(key = "cat_strip") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CategoryTile(
                            count = pdfCount,
                            label = stringResource(R.string.filter_pdf),
                            fg = palette.badgePdf,
                            bg = palette.badgePdfBg,
                            selected = state.selectedFilter == LibraryFilter.PDF,
                            onClick = {
                                onFilterChange(
                                    if (state.selectedFilter == LibraryFilter.PDF) LibraryFilter.ALL else LibraryFilter.PDF
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CategoryTile(
                            count = wordCount,
                            label = stringResource(R.string.filter_word),
                            fg = palette.badgeWord,
                            bg = palette.badgeWordBg,
                            selected = state.selectedFilter == LibraryFilter.WORD,
                            onClick = {
                                onFilterChange(
                                    if (state.selectedFilter == LibraryFilter.WORD) LibraryFilter.ALL else LibraryFilter.WORD
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CategoryTile(
                            count = excelCount,
                            label = stringResource(R.string.filter_excel),
                            fg = palette.badgeExcel,
                            bg = palette.badgeExcelBg,
                            selected = state.selectedFilter == LibraryFilter.EXCEL,
                            onClick = {
                                onFilterChange(
                                    if (state.selectedFilter == LibraryFilter.EXCEL) LibraryFilter.ALL else LibraryFilter.EXCEL
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CategoryTile(
                            count = slideCount,
                            label = stringResource(R.string.filter_slides),
                            fg = palette.badgeSlides,
                            bg = palette.badgeSlidesBg,
                            selected = state.selectedFilter == LibraryFilter.SLIDES,
                            onClick = {
                                onFilterChange(
                                    if (state.selectedFilter == LibraryFilter.SLIDES) LibraryFilter.ALL else LibraryFilter.SLIDES
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Filter Chips (including All & Other)
                item(key = "filter_chips") {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            LibraryFilter.ALL to R.string.filter_all,
                            LibraryFilter.PDF to R.string.filter_pdf,
                            LibraryFilter.WORD to R.string.filter_word,
                            LibraryFilter.EXCEL to R.string.filter_excel,
                            LibraryFilter.SLIDES to R.string.filter_slides,
                            LibraryFilter.OTHER to R.string.filter_other
                        ).forEach { (filter, resId) ->
                            val selected = state.selectedFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onFilterChange(filter)
                                },
                                label = {
                                    Text(
                                        text = stringResource(resId),
                                        fontSize = 12.5.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.brandContainer,
                                    selectedLabelColor = palette.brandCobalt,
                                    containerColor = palette.surfaceLowest,
                                    labelColor = palette.textSecondary
                                )
                            )
                        }
                    }
                }

                // Hero Resume Card (only when filter is ALL and search empty)
                if (resumeCandidate != null && state.searchQuery.isBlank() && state.selectedFilter == LibraryFilter.ALL) {
                    item(key = "hero_resume") {
                        HeroResumeCard(
                            doc = resumeCandidate,
                            onClick = { onSelectDoc(resumeCandidate) }
                        )
                    }
                }

                if (filteredDocs.isEmpty()) {
                    item(key = "empty_search") {
                        LibraryEmptyState(
                            hasFilterOrSearch = true,
                            onGrantFolder = onGrantFolder,
                            onOpenPicker = onOpenPicker,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                        )
                    }
                } else {
                    if (pinned.isNotEmpty()) {
                        item(key = "hdr_pinned") {
                            SectionLabel(text = stringResource(R.string.section_pinned))
                        }
                        items(pinned, key = { "pin_${it.id}" }) { doc ->
                            DocumentRowCard(
                                doc = doc,
                                isSelected = state.activeEntry?.id == doc.id,
                                onClick = { onSelectDoc(doc) },
                                onTogglePin = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTogglePin(doc)
                                },
                                onRemove = { onRemoveDoc(doc) }
                            )
                        }
                    }

                    if (recent.isNotEmpty()) {
                        item(key = "hdr_recent") {
                            SectionLabel(text = stringResource(R.string.section_recent))
                        }
                        items(recent, key = { "rec_${it.id}" }) { doc ->
                            DocumentRowCard(
                                doc = doc,
                                isSelected = state.activeEntry?.id == doc.id,
                                onClick = { onSelectDoc(doc) },
                                onTogglePin = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onTogglePin(doc)
                                },
                                onRemove = { onRemoveDoc(doc) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    count: Int,
    label: String,
    fg: Color,
    bg: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, fg.copy(alpha = if (selected) 0.9f else 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = count.toString(),
                color = fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = label,
                color = fg,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HeroResumeCard(
    doc: RecentDocEntry,
    onClick: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val total = doc.totalPagesOrSlides.coerceAtLeast(1)
    val current = (doc.lastPageOrSlide + 1).coerceIn(1, total)
    val fraction = (current.toFloat() / total.toFloat()).coerceIn(0.05f, 1f)
    val pct = ((current.toFloat() / total.toFloat()) * 100f).toInt()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(palette.brandBright, palette.brandCobalt, palette.brandDeep)
                )
            )
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.resume_kicker),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "${doc.format.badge} · ${TextNormalizeUtils.formatFileSize(doc.sizeBytes)}",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(
                text = doc.displayName,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color.White.copy(alpha = 0.24f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val unitText = if (doc.format == DocFormat.PPTX) {
                    stringResource(R.string.progress_slide_format, current, total)
                } else {
                    stringResource(R.string.progress_page_format, current, total)
                }
                Text(
                    text = "$unitText ($pct%)",
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White
                ) {
                    Text(
                        text = stringResource(R.string.resume_cta),
                        color = palette.brandDeep,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val palette = LocalBrandPalette.current
    Text(
        text = text.uppercase(),
        color = palette.textSecondary,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(vertical = 2.dp, horizontal = 4.dp)
    )
}

@Composable
private fun DocumentRowCard(
    doc: RecentDocEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    val dateText = if (doc.lastOpenedMillis > 0L) dateFmt.format(Date(doc.lastOpenedMillis)) else ""
    val sizeText = TextNormalizeUtils.formatFileSize(doc.sizeBytes)

    val progressOrSource = when {
        doc.isPasswordProtected -> stringResource(R.string.locked_pdf_hint)
        doc.format == DocFormat.PDF && doc.totalPagesOrSlides > 0 ->
            stringResource(R.string.progress_page_format, doc.lastPageOrSlide + 1, doc.totalPagesOrSlides)
        doc.format == DocFormat.PPTX && doc.totalPagesOrSlides > 0 ->
            stringResource(R.string.progress_slide_format, doc.lastPageOrSlide + 1, doc.totalPagesOrSlides)
        (doc.format == DocFormat.XLSX || doc.format == DocFormat.CSV) && doc.totalPagesOrSlides > 0 ->
            stringResource(R.string.progress_sheets_format, doc.totalPagesOrSlides)
        doc.sourceLabel.isNotBlank() -> doc.sourceLabel
        else -> null
    }

    val metaLine = listOfNotNull(sizeText, progressOrSource, dateText.takeIf { it.isNotEmpty() })
        .joinToString(" · ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) palette.brandContainer else palette.surfaceLowest,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) palette.brandCobalt else palette.surfaceStroke
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            FormatBadgePill(format = doc.format)

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = doc.displayName,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = metaLine,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (doc.isPasswordProtected) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = stringResource(R.string.locked_pdf_hint),
                    tint = palette.badgePdf,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onTogglePin,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = if (doc.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                    contentDescription = stringResource(
                        if (doc.isPinned) R.string.action_unpin else R.string.action_pin
                    ),
                    tint = if (doc.isPinned) palette.brandCobalt else palette.textSecondary
                )
            }

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.action_remove),
                    tint = palette.textSecondary
                )
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    hasFilterOrSearch: Boolean,
    onGrantFolder: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Box(
        modifier = modifier.padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = palette.brandContainer
            ) {
                Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = palette.brandCobalt,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Text(
                text = stringResource(if (hasFilterOrSearch) R.string.empty_search_title else R.string.empty_library_title),
                color = palette.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(if (hasFilterOrSearch) R.string.empty_search_subtitle else R.string.empty_library_subtitle),
                color = palette.textSecondary,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center
            )
            if (!hasFilterOrSearch) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onGrantFolder,
                    modifier = Modifier.defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandCobalt,
                        contentColor = Color.White
                    )
                ) {
                    Icon(imageVector = Icons.Outlined.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = stringResource(R.string.grant_folder_cta),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
