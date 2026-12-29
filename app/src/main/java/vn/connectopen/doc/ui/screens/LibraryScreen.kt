package vn.connectopen.doc.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
import vn.connectopen.doc.data.LibrarySortHelper
import vn.connectopen.doc.data.LibrarySortOption
import vn.connectopen.doc.data.RecentDocEntry
import vn.connectopen.doc.data.StorageDeleteHelper
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.DocLensFolderIcon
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
    useTwoColumnGrid: Boolean,
    supportsFullDeviceScan: Boolean,
    onSearchChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    onClearFilter: () -> Unit,
    onSortChange: (LibrarySortOption) -> Unit,
    onOpenPicker: () -> Unit,
    onRequestFullDeviceScan: () -> Unit,
    onQuickScanDownload: () -> Unit,
    onQuickScanDocuments: () -> Unit,
    onSelectDoc: (RecentDocEntry) -> Unit,
    onTogglePin: (RecentDocEntry) -> Unit,
    onShareDoc: (RecentDocEntry) -> Unit,
    onRemoveDoc: (RecentDocEntry) -> Unit,
    onDeleteDocFromDevice: (RecentDocEntry) -> Unit,
    onHideFolder: (String, List<RecentDocEntry>) -> Unit,
    onDeleteFolderDocsFromDevice: (String, List<RecentDocEntry>) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val haptic = LocalHapticFeedback.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    // Windows Explorer single-expand accordion: all collapsed by default when entering Folder view
    var expandedFolderKey by rememberSaveable(state.sortOption) { mutableStateOf<String?>(null) }

    val resumeCandidate = state.recentDocs
        .filter { it.lastOpenedMillis > 0L && it.totalPagesOrSlides > 1 }
        .maxByOrNull { it.lastOpenedMillis }

    val unknownFolderLabel = stringResource(R.string.folder_unknown)
    val folderGroups = remember(filteredDocs, state.sortOption, state.sortAscending, unknownFolderLabel) {
        if (state.sortOption == LibrarySortOption.FOLDER) {
            LibrarySortHelper.groupByFolder(filteredDocs, state.sortAscending, unknownFolderLabel)
        } else {
            emptyList()
        }
    }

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
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = palette.textSecondary) },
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
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.brandCobalt)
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
            // Put filter strip inside LazyColumn so the entire library scrolls seamlessly and triggers auto-hide TopAppBar!
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 76.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.recentDocs.isNotEmpty()) {
                    item(key = "summary_and_sort_bar") {
                        val dirArrow = if (state.sortAscending) "↑" else "↓"
                        val shortSortLabel = when (state.sortOption) {
                            LibrarySortOption.DATE -> stringResource(R.string.sort_short_date)
                            LibrarySortOption.NAME -> stringResource(R.string.sort_short_name)
                            LibrarySortOption.TYPE -> stringResource(R.string.sort_short_type)
                            LibrarySortOption.SIZE -> stringResource(R.string.sort_short_size)
                            LibrarySortOption.FOLDER -> stringResource(R.string.sort_short_folder)
                        }
                        val activeFilterLabel = when {
                            state.pinnedOnly -> stringResource(R.string.filter_pinned)
                            state.selectedFilter == LibraryFilter.PDF -> stringResource(R.string.filter_pdf)
                            state.selectedFilter == LibraryFilter.WORD -> stringResource(R.string.filter_word)
                            state.selectedFilter == LibraryFilter.EXCEL -> stringResource(R.string.filter_excel)
                            state.selectedFilter == LibraryFilter.SLIDES -> stringResource(R.string.filter_slides)
                            state.selectedFilter == LibraryFilter.OTHER -> stringResource(R.string.filter_other)
                            else -> null
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (activeFilterLabel != null) {
                                Surface(
                                    modifier = Modifier.clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onClearFilter()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = palette.brandContainer,
                                    border = BorderStroke(1.dp, palette.brandCobalt.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = stringResource(R.string.library_active_filter_chip, filteredDocs.size),
                                        color = palette.brandCobalt,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = if (state.sortOption == LibrarySortOption.FOLDER) {
                                        stringResource(R.string.library_summary_folders_docs, folderGroups.size, filteredDocs.size)
                                    } else {
                                        stringResource(R.string.library_summary_docs, filteredDocs.size)
                                    },
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }

                            Box {
                                Surface(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 36.dp)
                                        .clickable { sortMenuExpanded = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = palette.surfaceLowest,
                                    border = BorderStroke(1.5.dp, palette.brandCobalt.copy(alpha = 0.72f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Sort,
                                            contentDescription = null,
                                            tint = palette.brandCobalt,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "$shortSortLabel $dirArrow",
                                            color = palette.brandCobalt,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowDropDown,
                                            contentDescription = null,
                                            tint = palette.brandCobalt,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    val menuRows = listOf(
                                        LibrarySortOption.DATE to if (state.sortOption == LibrarySortOption.DATE && state.sortAscending) {
                                            R.string.sort_menu_date_asc
                                        } else {
                                            R.string.sort_menu_date_desc
                                        },
                                        LibrarySortOption.NAME to if (state.sortOption == LibrarySortOption.NAME && !state.sortAscending) {
                                            R.string.sort_menu_name_desc
                                        } else {
                                            R.string.sort_menu_name_asc
                                        },
                                        LibrarySortOption.TYPE to R.string.sort_menu_type,
                                        LibrarySortOption.SIZE to if (state.sortOption == LibrarySortOption.SIZE && state.sortAscending) {
                                            R.string.sort_menu_size_asc
                                        } else {
                                            R.string.sort_menu_size_desc
                                        },
                                        LibrarySortOption.FOLDER to R.string.sort_menu_folder
                                    )
                                    menuRows.forEach { (option, labelRes) ->
                                        val isCurrent = state.sortOption == option
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                                    color = if (isCurrent) palette.brandCobalt else palette.textPrimary,
                                                    fontSize = 13.5.sp
                                                )
                                            },
                                            leadingIcon = {
                                                if (isCurrent) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Check,
                                                        contentDescription = null,
                                                        tint = palette.brandCobalt,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            },
                                            trailingIcon = if (isCurrent) {
                                                {
                                                    Text(
                                                        text = dirArrow,
                                                        color = palette.brandCobalt,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 13.sp
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSortChange(option)
                                                sortMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (resumeCandidate != null && !state.pinnedOnly && state.searchQuery.isBlank() && state.selectedFilter == LibraryFilter.ALL) {
                    item(key = "resume_strip") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDoc(resumeCandidate) },
                            shape = RoundedCornerShape(13.dp),
                            color = palette.brandContainer.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, palette.brandCobalt.copy(alpha = 0.25f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF6B4A))
                                )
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
                } else if (state.sortOption == LibrarySortOption.FOLDER) {
                    items(folderGroups, key = { "folder_${it.folderKey}" }) { group ->
                        val isExpanded = expandedFolderKey == group.folderKey
                        val isProtected = StorageDeleteHelper.isProtectedSystemFolder(group.folderLabel)
                        FolderGroupCard(
                            folderName = group.folderLabel,
                            docs = group.docs,
                            activeDocId = state.activeEntry?.id,
                            useTwoColumnGrid = useTwoColumnGrid,
                            isExpanded = isExpanded,
                            isProtectedSystemFolder = isProtected,
                            onToggle = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                expandedFolderKey = if (isExpanded) null else group.folderKey
                            },
                            onHideFolder = { onHideFolder(group.folderLabel, group.docs) },
                            onDeleteFolderDocs = { onDeleteFolderDocsFromDevice(group.folderLabel, group.docs) },
                            onSelectDoc = onSelectDoc,
                            onTogglePin = { doc ->
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onTogglePin(doc)
                            },
                            onShareDoc = onShareDoc,
                            onRemoveDoc = onRemoveDoc,
                            onDeleteDocFromDevice = onDeleteDocFromDevice
                        )
                    }
                } else if (useTwoColumnGrid) {
                    // 2-column card grid for Phone Landscape & Tablet Portrait (maximizes horizontal space!)
                    val pairs = filteredDocs.chunked(2)
                    items(pairs, key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { doc ->
                                DocumentRowCard(
                                    doc = doc,
                                    isSelected = state.activeEntry?.id == doc.id,
                                    onClick = { onSelectDoc(doc) },
                                    onTogglePin = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onTogglePin(doc)
                                    },
                                    onShare = { onShareDoc(doc) },
                                    onRemove = { onRemoveDoc(doc) },
                                    onDeleteFromDevice = { onDeleteDocFromDevice(doc) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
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
                            onRemove = { onRemoveDoc(doc) },
                            onDeleteFromDevice = { onDeleteDocFromDevice(doc) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderGroupCard(
    folderName: String,
    docs: List<RecentDocEntry>,
    activeDocId: String?,
    useTwoColumnGrid: Boolean,
    isExpanded: Boolean,
    isProtectedSystemFolder: Boolean,
    onToggle: () -> Unit,
    onHideFolder: () -> Unit,
    onDeleteFolderDocs: () -> Unit,
    onSelectDoc: (RecentDocEntry) -> Unit,
    onTogglePin: (RecentDocEntry) -> Unit,
    onShareDoc: (RecentDocEntry) -> Unit,
    onRemoveDoc: (RecentDocEntry) -> Unit,
    onDeleteDocFromDevice: (RecentDocEntry) -> Unit
) {
    val palette = LocalBrandPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    val folderMeta = remember(docs) {
        val badges = docs.map { it.format.badge }.distinct().take(3).joinToString(", ")
        val totalSize = TextNormalizeUtils.formatFileSize(docs.sumOf { it.sizeBytes.coerceAtLeast(0L) })
        if (badges.isNotBlank()) "$badges · $totalSize" else totalSize
    }
    val expandedHeaderBg = if (palette.isDark) Color(0xFF17253B) else Color(0xFFEFF5FF)
    val expandedBodyBg = if (palette.isDark) Color(0xFF0E1626) else Color(0xFFF8FAFC)
    val dividerTint = if (palette.isDark) Color(0xFF233554) else Color(0xFFD6E4FF)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        shape = RoundedCornerShape(16.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) palette.brandCobalt else palette.surfaceStroke
        ),
        shadowElevation = if (isExpanded) 3.dp else 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isExpanded) expandedHeaderBg else palette.surfaceLowest)
                    .clickable(onClick = onToggle)
                    .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DocLensFolderIcon(isOpen = isExpanded, size = 38.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = folderName,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.KeyboardArrowDown else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = if (isExpanded) palette.brandCobalt else palette.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = folderMeta,
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isExpanded) palette.brandCobalt else Color(0xFFFEF3C7)
                ) {
                    Text(
                        text = stringResource(R.string.folder_files_count, docs.size),
                        color = if (isExpanded) Color.White else Color(0xFFB45309),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = stringResource(R.string.doc_more_actions),
                            tint = palette.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                            text = { Text(stringResource(R.string.folder_action_hide)) },
                            onClick = {
                                menuExpanded = false
                                onHideFolder()
                            }
                        )
                        if (isProtectedSystemFolder) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = palette.textSecondary
                                    )
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.folder_system_protected_hint),
                                        color = palette.textSecondary,
                                        fontSize = 12.sp
                                    )
                                },
                                enabled = false,
                                onClick = {}
                            )
                        } else {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteForever,
                                        contentDescription = null,
                                        tint = Color(0xFFE11D48)
                                    )
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.folder_action_delete_docs),
                                        color = Color(0xFFE11D48),
                                        fontWeight = FontWeight.Bold
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDeleteFolderDocs()
                                }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = dividerTint, thickness = 1.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(expandedBodyBg)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (useTwoColumnGrid) {
                            docs.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                ) {
                                    pair.forEach { doc ->
                                        DocumentRowCard(
                                            doc = doc,
                                            isSelected = activeDocId == doc.id,
                                            hideFolderLabel = true,
                                            onClick = { onSelectDoc(doc) },
                                            onTogglePin = { onTogglePin(doc) },
                                            onShare = { onShareDoc(doc) },
                                            onRemove = { onRemoveDoc(doc) },
                                            onDeleteFromDevice = { onDeleteDocFromDevice(doc) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        } else {
                            docs.forEach { doc ->
                                DocumentRowCard(
                                    doc = doc,
                                    isSelected = activeDocId == doc.id,
                                    hideFolderLabel = true,
                                    onClick = { onSelectDoc(doc) },
                                    onTogglePin = { onTogglePin(doc) },
                                    onShare = { onShareDoc(doc) },
                                    onRemove = { onRemoveDoc(doc) },
                                    onDeleteFromDevice = { onDeleteDocFromDevice(doc) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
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
    hideFolderLabel: Boolean = false,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onShare: () -> Unit,
    onRemove: () -> Unit,
    onDeleteFromDevice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var menuExpanded by remember { mutableStateOf(false) }

    val dateText = remember(doc.lastOpenedMillis) {
        if (doc.lastOpenedMillis > 0L) {
            SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(doc.lastOpenedMillis))
        } else ""
    }
    val progressLabel = when {
        doc.format == DocFormat.PDF && doc.totalPagesOrSlides > 0 ->
            "${doc.lastPageOrSlide + 1}/${doc.totalPagesOrSlides}"
        doc.format == DocFormat.PPTX && doc.totalPagesOrSlides > 0 ->
            "S${doc.lastPageOrSlide + 1}/${doc.totalPagesOrSlides}"
        else -> ""
    }
    val metaParts = listOfNotNull(
        if (hideFolderLabel) null else doc.sourceLabel.takeIf { it.isNotBlank() },
        TextNormalizeUtils.formatFileSize(doc.sizeBytes),
        progressLabel.takeIf { it.isNotBlank() },
        dateText.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    val selectedCardBg = remember(isSelected, palette.surfaceLowest, palette.brandContainer) {
        if (isSelected) lerp(palette.surfaceLowest, palette.brandContainer, 0.72f) else palette.surfaceLowest
    }
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = selectedCardBg,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) palette.brandCobalt else palette.surfaceStroke
        ),
        shadowElevation = if (isSelected) 2.dp else 0.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 11.dp, end = 2.dp, top = 9.dp, bottom = 9.dp),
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
                            tint = Color(0xFFFF6B4A),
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
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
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
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.doc_more_actions),
                        tint = palette.textSecondary,
                        modifier = Modifier.size(19.dp)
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
                        leadingIcon = { Icon(Icons.Outlined.VisibilityOff, contentDescription = null) },
                        text = { Text(stringResource(R.string.action_remove)) },
                        onClick = {
                            menuExpanded = false
                            onRemove()
                        }
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteForever,
                                contentDescription = null,
                                tint = Color(0xFFE11D48)
                            )
                        },
                        text = {
                            Text(
                                text = stringResource(R.string.action_delete_from_device),
                                color = Color(0xFFE11D48),
                                fontWeight = FontWeight.Bold
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteFromDevice()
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
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.linearGradient(listOf(palette.brandSky, palette.brandCobalt))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = stringResource(if (hasFilterOrSearch) R.string.empty_search_title else R.string.empty_library_title),
            color = palette.textPrimary,
            fontSize = 17.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center
        )
        if (!hasFilterOrSearch) {
            Spacer(modifier = Modifier.height(16.dp))
            if (supportsFullDeviceScan) {
                Button(
                    onClick = onRequestFullDeviceScan,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.brandCobalt, contentColor = Color.White)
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
                        colors = ButtonDefaults.buttonColors(containerColor = palette.brandCobalt, contentColor = Color.White)
                    ) { Text("Download", fontWeight = FontWeight.Bold) }
                    FilledTonalButton(
                        onClick = onQuickScanDocuments,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandContainer,
                            contentColor = palette.onBrandContainer
                        )
                    ) { Text("Documents", fontWeight = FontWeight.Bold) }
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
