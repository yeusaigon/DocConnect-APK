package vn.connectopen.doc.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.BrandingWatermark
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.TableView
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DeviceLayoutMode
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.theme.LocalBrandPalette

private data class ToolTileSpec(
    val icon: ImageVector,
    val titleRes: Int,
    val c1: Color,
    val c2: Color,
    val onClick: () -> Unit
)

@Composable
fun ToolsHubScreen(
    state: DocUiState,
    layoutMode: DeviceLayoutMode,
    onImagesToPdfClick: () -> Unit,
    onOfficeToPdfClick: () -> Unit,
    onPdfOpenForPngClick: () -> Unit,
    onPdfToTxtClick: () -> Unit,
    onExcelToCsvClick: () -> Unit,
    onExcelToPdfClick: () -> Unit,
    onMergePdfsClick: () -> Unit,
    onSplitPdfClick: () -> Unit,
    onRotatePdfClick: () -> Unit,
    onWatermarkPdfClick: () -> Unit,
    onPageNumberPdfClick: () -> Unit,
    onCompressPdfClick: () -> Unit,
    onProtectPdfClick: () -> Unit,
    onUnlockPdfClick: () -> Unit,
    onExtractOfficeImagesClick: () -> Unit,
    onOpenForTtsClick: () -> Unit,
    onPrintFileClick: () -> Unit,
    onExecuteSplit: (String) -> Unit,
    onDismissSplit: () -> Unit,
    onExecuteRotate: (Int) -> Unit,
    onDismissRotate: () -> Unit,
    onExecuteWatermark: (String) -> Unit,
    onDismissWatermark: () -> Unit,
    onExecuteProtect: (String) -> Unit,
    onDismissProtect: () -> Unit,
    onExecuteUnlock: (String) -> Unit,
    onDismissUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    val cols = when (layoutMode) {
        DeviceLayoutMode.TABLET_LANDSCAPE -> 4
        DeviceLayoutMode.PHONE_LANDSCAPE, DeviceLayoutMode.TABLET_PORTRAIT, DeviceLayoutMode.FOLDABLE_BOOK -> 3
        else -> 2
    }

    val convertTools = listOf(
        ToolTileSpec(Icons.Outlined.Image, R.string.t_img_pdf, Color(0xFF06ACFF), Color(0xFF004BE5), onImagesToPdfClick),
        ToolTileSpec(Icons.Outlined.PictureAsPdf, R.string.t_office_pdf, Color(0xFF3B82F6), Color(0xFF1D4ED8), onOfficeToPdfClick),
        ToolTileSpec(Icons.Outlined.Collections, R.string.t_pdf_png, Color(0xFFFB7185), Color(0xFFE11D48), onPdfOpenForPngClick),
        ToolTileSpec(Icons.Outlined.TextFields, R.string.t_pdf_txt, Color(0xFF8B5CF6), Color(0xFF6D28D9), onPdfToTxtClick),
        ToolTileSpec(Icons.Outlined.TableView, R.string.t_xls_csv, Color(0xFF10B981), Color(0xFF059669), onExcelToCsvClick),
        ToolTileSpec(Icons.Outlined.Description, R.string.t_xls_pdf, Color(0xFF14B8A6), Color(0xFF0F766E), onExcelToPdfClick)
    )

    val pdfProTools = listOf(
        ToolTileSpec(Icons.AutoMirrored.Outlined.MergeType, R.string.t_merge_pdf, Color(0xFFFB7185), Color(0xFFE11D48), onMergePdfsClick),
        ToolTileSpec(Icons.AutoMirrored.Outlined.CallSplit, R.string.t_split_pdf, Color(0xFFFB923C), Color(0xFFEA580C), onSplitPdfClick),
        ToolTileSpec(Icons.AutoMirrored.Outlined.RotateRight, R.string.t_rotate_pdf, Color(0xFF06ACFF), Color(0xFF0284C7), onRotatePdfClick),
        ToolTileSpec(Icons.AutoMirrored.Outlined.BrandingWatermark, R.string.t_watermark_pdf, Color(0xFFEC4899), Color(0xFFBE185D), onWatermarkPdfClick),
        ToolTileSpec(Icons.Outlined.FormatListNumbered, R.string.t_pagenum_pdf, Color(0xFF6366F1), Color(0xFF4338CA), onPageNumberPdfClick),
        ToolTileSpec(Icons.Outlined.Compress, R.string.t_compress_pdf, Color(0xFF10B981), Color(0xFF047857), onCompressPdfClick),
        ToolTileSpec(Icons.Outlined.Lock, R.string.t_protect_pdf, Color(0xFFF59E0B), Color(0xFFD97706), onProtectPdfClick),
        ToolTileSpec(Icons.Outlined.LockOpen, R.string.t_unlock_pdf, Color(0xFF22C55E), Color(0xFF15803D), onUnlockPdfClick)
    )

    val utilityTools = listOf(
        ToolTileSpec(Icons.Outlined.Collections, R.string.t_extract_media, Color(0xFF8B5CF6), Color(0xFF5B21B6), onExtractOfficeImagesClick),
        ToolTileSpec(Icons.AutoMirrored.Outlined.VolumeUp, R.string.t_tts, Color(0xFF0172FC), Color(0xFF002CCB), onOpenForTtsClick),
        ToolTileSpec(Icons.Outlined.Print, R.string.t_print, Color(0xFF64748B), Color(0xFF334155), onPrintFileClick)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
    ) {
        if (state.isProcessingTool) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = palette.brandCobalt)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "sec_convert") {
                ToolGroupSection(
                    title = stringResource(R.string.tools_group_convert),
                    accent = palette.brandCobalt,
                    tools = convertTools,
                    columns = cols
                )
            }
            item(key = "sec_pdf") {
                ToolGroupSection(
                    title = stringResource(R.string.tools_group_pdf),
                    accent = palette.badgePdf,
                    tools = pdfProTools,
                    columns = cols
                )
            }
            item(key = "sec_util") {
                ToolGroupSection(
                    title = stringResource(R.string.tools_group_util),
                    accent = palette.badgeExcel,
                    tools = utilityTools,
                    columns = cols
                )
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Split PDF Range Dialog
    state.pendingSplitRequest?.let { req ->
        var rangeText by remember(req) { mutableStateOf("1-${minOf(3, req.totalPages)}") }
        AlertDialog(
            onDismissRequest = onDismissSplit,
            title = { Text(stringResource(R.string.t_split_pdf), fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.split_dialog_range_info, req.totalPages), fontSize = 13.sp, color = palette.textSecondary)
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        singleLine = true,
                        placeholder = { Text("1-3, 5") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onExecuteSplit(rangeText) }) { Text(stringResource(R.string.t_apply)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissSplit) { Text(stringResource(R.string.close)) }
            }
        )
    }

    // Rotate PDF Dialog
    if (state.pendingRotatePdf != null) {
        var degrees by remember { mutableIntStateOf(90) }
        AlertDialog(
            onDismissRequest = onDismissRotate,
            title = { Text(stringResource(R.string.t_rotate_pdf), fontWeight = FontWeight.ExtraBold) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(90, 180, 270).forEach { deg ->
                        val active = degrees == deg
                        Surface(
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).clickable { degrees = deg },
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) palette.brandCobalt else palette.tonalButtonBg
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "$deg°",
                                    color = if (active) Color.White else palette.textPrimary,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { onExecuteRotate(degrees) }) { Text(stringResource(R.string.t_apply)) }
            },
            dismissButton = {
                TextButton(onClick = onDismissRotate) { Text(stringResource(R.string.close)) }
            }
        )
    }

    // Watermark Dialog
    if (state.pendingWatermarkPdf != null) {
        var wmText by remember { mutableStateOf("BẢN SAO") }
        AlertDialog(
            onDismissRequest = onDismissWatermark,
            title = { Text(stringResource(R.string.t_watermark_pdf), fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = wmText,
                    onValueChange = { wmText = it },
                    singleLine = true,
                    placeholder = { Text("BẢN SAO / NỘI BỘ") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onExecuteWatermark(wmText) }, enabled = wmText.isNotBlank()) {
                    Text(stringResource(R.string.t_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissWatermark) { Text(stringResource(R.string.close)) }
            }
        )
    }

    // Protect PDF Password Dialog
    if (state.pendingProtectPdf != null) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissProtect,
            title = { Text(stringResource(R.string.t_protect_pdf), fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text(stringResource(R.string.pdf_password_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onExecuteProtect(pwd) }, enabled = pwd.isNotEmpty()) {
                    Text(stringResource(R.string.t_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissProtect) { Text(stringResource(R.string.close)) }
            }
        )
    }

    // Permanent Unlock PDF Dialog
    if (state.pendingUnlockPdf != null) {
        var pwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismissUnlock,
            title = { Text(stringResource(R.string.t_unlock_pdf), fontWeight = FontWeight.ExtraBold) },
            text = {
                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    placeholder = { Text(stringResource(R.string.pdf_password_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = { onExecuteUnlock(pwd) }, enabled = pwd.isNotEmpty()) {
                    Text(stringResource(R.string.t_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUnlock) { Text(stringResource(R.string.close)) }
            }
        )
    }
}

@Composable
private fun ToolGroupSection(
    title: String,
    accent: Color,
    tools: List<ToolTileSpec>,
    columns: Int
) {
    val palette = LocalBrandPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 16.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(accent)
            )
            Text(
                text = title.uppercase(),
                color = palette.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.7.sp
            )
        }

        val rows = tools.chunked(columns)
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { item ->
                    CompactToolCard(item = item, modifier = Modifier.weight(1f))
                }
                repeat(columns - rowItems.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CompactToolCard(
    item: ToolTileSpec,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .clickable(onClick = item.onClick),
        shape = RoundedCornerShape(18.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(1.dp, palette.surfaceStroke),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(Brush.linearGradient(listOf(item.c1, item.c2))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }
            Text(
                text = stringResource(item.titleRes),
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
