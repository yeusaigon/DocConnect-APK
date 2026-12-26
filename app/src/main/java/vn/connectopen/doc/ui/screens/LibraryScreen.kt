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
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import vn.connectopen.doc.ui.components.FormatBadgePill
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryScreen(
    state: DocUiState,
    filteredDocs: List<RecentDocEntry>,
    showSearchBar: Boolean,
    supportsFullDeviceScan: Boolean,
    onSearchChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onOpenPicker: () -> Unit,
    onRequestFullDeviceScan: () -> Unit,
    onQuickScanDownload: () -> Unit,
    onQuickScanDocuments: () -> Unit,
    onSelectDoc: (RecentDocEntry) -> Unit,
    onTogglePin: (RecentDocEntry) -> Unit,
    onShareDoc: (RecentDocEntry) -> Unit,
    onRemoveDoc: (RecentDocEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val haptic = LocalHapticFeedback.current

    val allCount = state.recentDocs.size
    val pdfCount = state.recentDocs.count { it.format == DocFormat.PDF }
    val wordCount = state.recentDocs.count { it.format == DocFormat.DOCX }
    val excelCount = state.recentDocs.count { it.format == DocFormat.XLSX || it.format == DocFormat.CSV }
    val slideCount = state.recentDocs.count { it.format == DocFormat.PPTX }
    val otherCount = (allCount - pdfCount - wordCount - excelCount - slideCount).coerceAtLeast(0)

    val resumeCandidate = state.recentDocs
        .filter { it.lastOpenedMillis > 0L && it.totalPagesOrSlides > 1 }
        .maxByOrNull { it.lastOpenedMillis }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
    ) {
        if (showSearchBar) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_documents_hint),
                        color = palette.textSecondary,
                        fontSize = 14.sp
                    )
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = palette.textSecondary)
                },
                trailingIcon = {
                    IconButton(onClick = {
                        onSearchChange("")
                        onCloseSearch()
                    }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = palette.textSecondary)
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
        }

        if (state.isScanningFolders) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = palette.brandCobalt
            )
        }

        if (state.recentDocs.isNotEmpty() && !state.pinnedOnly) {
            // Single compact chip row with inline counts (replaces duplicate 4-tile grid + chip row)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val chipItems = listOf(
                    Triple(LibraryFilter.ALL, stringResource(R.string.all_docs_count, allCount), palette.brandCobalt),
                    Triple(LibraryFilter.PDF, stringResource(R.string.format_count_chip, stringResource(R.string.filter_pdf), pdfCount), palette.badgePdf),
                    Triple(LibraryFilter.WORD, stringResource(R.string.format_count_chip, stringResource(R.string.filter_word), wordCount), palette.badgeWord),
                    Triple(LibraryFilter.EXCEL, stringResource(R.string.format_count_chip, stringResource(R.string.filter_excel), excelCount), palette.badgeExcel),
                    Triple(LibraryFilter.SLIDES, stringResource(R.string.format_count_chip, stringResource(R.string.filter_slides), slideCount), palette.badgeSlides),
                    Triple(LibraryFilter.OTHER, stringResource(R.string.format_count_chip, stringResource(R.string.filter_other), otherCount), palette.badgeOther)
                )
                chipItems.forEach { (filter, label, accent) ->
                    val selected = state.selectedFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onFilterChange(filter)
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.14f),
                            selectedLabelColor = accent,
                            containerColor = palette.surfaceLowest,
                            labelColor = palette.textSecondary
                        )
                    )
                }
            }
        }

        if (filteredDocs.isEmpty() && state.recentDocs.isEmpty()) {
            LibraryEmptyState(
                hasFilterOrSearch = false,
                supportsFullDeviceScan = supportsFullDeviceScan,
                onRequestFullDeviceScan = onRequestFullDeviceScan,
                onQuickScanDownload = onQuickScanDownload,
                onQuickScanDocuments = onQuickScanDocuments,
                onOpenPicker = onOpenPicker,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Ultra-compact 1-line resume strip (replaces tall Hero card)
                if (resumeCandidate != null && !state.pinnedOnly && state.searchQuery.isBlank() && state.selectedFilter == LibraryFilter.ALL) {
                    item(key = "resume_strip") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDoc(resumeCandidate) },
                            shape = RoundedCornerShape(12.dp),
                            color = palette.brandContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, palette.brandCobalt.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.resume_strip_format, resumeCandidate.displayName),
                                    color = palette.onBrandContainer,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val progressText = when (resumeCandidate.format) {
                                    DocFormat.PDF -> "${resumeCandidate.lastPageOrSlide + 1}/${resumeCandidate.totalPagesOrSlides}"
                                    DocFormat.PPTX -> "S${resumeCandidate.lastPageOrSlide + 1}/${resumeCandidate.totalPagesOrSlides}"
                                    else -> "→"
                                }
                                Text(
                                    text = progressText,
                                    color = palette.brandCobalt,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                if (filteredDocs.isEmpty()) {
                    item(key = "empty_search") {
                        LibraryEmptyState(
                            hasFilterOrSearch = true,
                            supportsFullDeviceScan = supportsFullDeviceScan,
                            onRequestFullDeviceScan = onRequestFullDeviceScan,
                            onQuickScanDownload = onQuickScanDownload,
                            onQuickScanDocuments = onQuickScanDocuments,
                            onOpenPicker = onOpenPicker,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp)
                        )
                    }
                } else {
                    items(filteredDocs, key = { it.id }) { doc ->
                        DocumentRowCard(
                            doc = doc,
                            isSelected = state.activeEntry?.id == doc.id,
                            onClick = { onSelectDoc(doc) },
                            onTogglePin = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePin(doc)
                            },
                            onShare = { onShareDoc(doc) },
                            onRemove = { onRemoveDoc(doc) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentRowCard(
    doc: RecentDocEntry,
    isSelected: Boolean,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalBrandPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    val dateText = remember(doc.lastOpenedMillis) {
        if (doc.lastOpenedMillis > 0L) {
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(doc.lastOpenedMillis))
        } else {
            ""
        }
    }
    val progressLabel = when {
        doc.format == DocFormat.PDF && doc.totalPagesOrSlides > 0 ->
            stringResource(R.string.progress_page_format, doc.lastPageOrSlide + 1, doc.totalPagesOrSlides)
        doc.format == DocFormat.PPTX && doc.totalPagesOrSlides > 0 ->
            stringResource(R.string.progress_slide_format, doc.lastPageOrSlide + 1, doc.totalPagesOrSlides)
        else -> ""
    }
    val metaParts = listOfNotNull(
        doc.sourceLabel.takeIf { it.isNotBlank() },
        TextNormalizeUtils.formatFileSize(doc.sizeBytes),
        progressLabel.takeIf { it.isNotBlank() },
        dateText.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) palette.brandContainer.copy(alpha = 0.72f) else palette.surfaceLowest,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) palette.brandCobalt else palette.surfaceStroke
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FormatBadgePill(format = doc.format)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (doc.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = palette.brandCobalt,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    if (doc.isPasswordProtected) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = palette.badgePdf,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = doc.displayName,
                        color = palette.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(
                    text = metaParts,
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.doc_more_actions),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = if (doc.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null
                            )
                        },
                        text = { Text(stringResource(if (doc.isPinned) R.string.action_unpin else R.string.action_pin)) },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.Share, contentDescription = null) },
                        text = { Text(stringResource(R.string.share_action)) },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_remove)) },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryEmptyState(
    hasFilterOrSearch: Boolean,
    supportsFullDeviceScan: Boolean,
    onRequestFullDeviceScan: () -> Unit,
    onQuickScanDownload: () -> Unit,
    onQuickScanDocuments: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = palette.brandContainer,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Description,
                    contentDescription = null,
                    tint = palette.brandCobalt,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(if (hasFilterOrSearch) R.string.empty_search_title else R.string.empty_library_title),
            color = palette.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(
                when {
                    hasFilterOrSearch -> R.string.empty_search_subtitle
                    supportsFullDeviceScan -> R.string.scan_all_device_desc
                    else -> R.string.empty_library_subtitle
                }
            ),
            color = palette.textSecondary,
            fontSize = 13.5.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )
        if (!hasFilterOrSearch) {
            Spacer(modifier = Modifier.height(18.dp))
            if (supportsFullDeviceScan) {
                Button(
                    onClick = onRequestFullDeviceScan,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandCobalt,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ManageSearch, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(stringResource(R.string.scan_all_device_cta), fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onQuickScanDownload,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White
                        )
                    ) {
                        Text("Download", fontWeight = FontWeight.Bold)
                    }
                    FilledTonalButton(
                        onClick = onQuickScanDocuments,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandContainer,
                            contentColor = palette.onBrandContainer
                        )
                    ) {
                        Text("Documents", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            FilledTonalButton(
                onClick = onOpenPicker,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.tonalButtonBg,
                    contentColor = palette.textPrimary
                )
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text(stringResource(R.string.choose_file_cta), fontWeight = FontWeight.Bold)
            }
        }
    }
}
