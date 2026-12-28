package vn.connectopen.doc.ui.screens.readers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ParsedDocument
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.ui.components.FormatBadgePill
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import vn.connectopen.doc.ui.theme.ReaderSurfaceColors

@Composable
fun ZipArchiveReaderPane(
    doc: ParsedDocument.ZipArchiveDocument,
    surface: ReaderSurfaceColors,
    searchQuery: String,
    hasStatusBarInset: Boolean,
    onOpenZipEntry: (zipFilePath: String, entryPath: String, displayName: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val filteredEntries = remember(doc.entries, searchQuery) {
        val norm = TextNormalizeUtils.normalizeForSearch(searchQuery)
        if (norm.isEmpty()) doc.entries
        else doc.entries.filter {
            TextNormalizeUtils.normalizeForSearch(it.entryPath).contains(norm)
        }
    }

    val topSpacerMod = if (hasStatusBarInset) {
        Modifier.statusBarsPadding().padding(top = 70.dp)
    } else {
        Modifier.padding(top = 70.dp)
    }

    Column(modifier = modifier.fillMaxSize().background(surface.background)) {
        Column(modifier = Modifier.fillMaxWidth().then(topSpacerMod).padding(horizontal = 14.dp, vertical = 6.dp)) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surfaceLowest,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Archive,
                        contentDescription = null,
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.zip_summary_bar, filteredEntries.size),
                        color = palette.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2
                    )
                }
            }
        }

        if (filteredEntries.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.zip_empty),
                    color = surface.textSecondary,
                    fontSize = 14.5.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredEntries, key = { it.entryPath }) { item ->
                    val folderPath = item.entryPath.substringBeforeLast('/', "").trim('/')
                    val meta = buildString {
                        if (folderPath.isNotEmpty()) append(folderPath).append(" · ")
                        append(TextNormalizeUtils.formatFileSize(item.sizeBytes))
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = item.isSupported) {
                                onOpenZipEntry(doc.sourceFilePath, item.entryPath, item.displayName)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surfaceLowest,
                        border = BorderStroke(1.dp, palette.surfaceStroke)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FormatBadgePill(format = item.format)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = item.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = meta,
                                    color = palette.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.isSupported) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = palette.brandCobalt,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = palette.tonalButtonBg
                                ) {
                                    Text(
                                        text = stringResource(R.string.zip_unsupported_entry),
                                        color = palette.textSecondary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
