package vn.connectopen.doc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallSplit
import androidx.compose.material.icons.automirrored.outlined.MergeType
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableView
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.theme.LocalBrandPalette

private enum class ToolChoiceDialog {
    NONE,
    CONVERT_TO_PDF,
    PDF_EXTRACT,
    EXCEL_CONVERT,
    TTS_OR_PRINT
}

@Composable
fun ToolsHubScreen(
    state: DocUiState,
    onImagesToPdfClick: () -> Unit,
    onOfficeToPdfClick: () -> Unit,
    onMergePdfsClick: () -> Unit,
    onSplitPdfClick: () -> Unit,
    onPdfToTxtClick: () -> Unit,
    onPdfOpenForPngClick: () -> Unit,
    onExcelToCsvClick: () -> Unit,
    onExcelToPdfClick: () -> Unit,
    onOpenForTtsClick: () -> Unit,
    onPrintFileClick: () -> Unit,
    onExecuteSplit: (String) -> Unit,
    onDismissSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    var activeChoiceDialog by remember { mutableStateOf(ToolChoiceDialog.NONE) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
    ) {
        if (state.isProcessingTool) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = palette.brandCobalt
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ToolBigCard(
                            icon = Icons.Outlined.PictureAsPdf,
                            title = stringResource(R.string.tool_office_img_pdf_title),
                            subtitle = stringResource(R.string.tool_office_img_pdf_sub),
                            accent = palette.badgeWord,
                            containerBg = palette.badgeWordBg,
                            onClick = { activeChoiceDialog = ToolChoiceDialog.CONVERT_TO_PDF },
                            modifier = Modifier.weight(1f)
                        )
                        ToolBigCard(
                            icon = Icons.AutoMirrored.Outlined.MergeType,
                            title = stringResource(R.string.tool_merge_pdf_title),
                            subtitle = stringResource(R.string.tool_merge_pdf_sub),
                            accent = palette.badgePdf,
                            containerBg = palette.badgePdfBg,
                            onClick = onMergePdfsClick,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ToolBigCard(
                            icon = Icons.AutoMirrored.Outlined.CallSplit,
                            title = stringResource(R.string.tool_split_pdf_title),
                            subtitle = stringResource(R.string.tool_split_pdf_sub),
                            accent = palette.brandBright,
                            containerBg = palette.brandContainer,
                            onClick = onSplitPdfClick,
                            modifier = Modifier.weight(1f)
                        )
                        ToolBigCard(
                            icon = Icons.Outlined.Image,
                            title = stringResource(R.string.tool_pdf_png_txt_title),
                            subtitle = stringResource(R.string.tool_pdf_png_txt_sub),
                            accent = palette.badgeOther,
                            containerBg = palette.badgeOtherBg,
                            onClick = { activeChoiceDialog = ToolChoiceDialog.PDF_EXTRACT },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ToolBigCard(
                            icon = Icons.Outlined.TableView,
                            title = stringResource(R.string.tool_excel_csv_title),
                            subtitle = stringResource(R.string.tool_excel_csv_sub),
                            accent = palette.badgeExcel,
                            containerBg = palette.badgeExcelBg,
                            onClick = { activeChoiceDialog = ToolChoiceDialog.EXCEL_CONVERT },
                            modifier = Modifier.weight(1f)
                        )
                        ToolBigCard(
                            icon = Icons.AutoMirrored.Outlined.VolumeUp,
                            title = stringResource(R.string.tool_tts_print_title),
                            subtitle = stringResource(R.string.tool_tts_print_sub),
                            accent = palette.badgeSlides,
                            containerBg = palette.badgeSlidesBg,
                            onClick = { activeChoiceDialog = ToolChoiceDialog.TTS_OR_PRINT },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surfaceLowest,
                        border = BorderStroke(1.dp, palette.surfaceStroke)
                    ) {
                        Text(
                            text = stringResource(R.string.oss_engine_footer),
                            color = palette.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }

    if (activeChoiceDialog != ToolChoiceDialog.NONE) {
        val (opt1Text, opt1Action, opt2Text, opt2Action) = when (activeChoiceDialog) {
            ToolChoiceDialog.CONVERT_TO_PDF -> Quad(
                stringResource(R.string.convert_images_to_pdf_option),
                onImagesToPdfClick,
                stringResource(R.string.convert_office_to_pdf_option),
                onOfficeToPdfClick
            )
            ToolChoiceDialog.PDF_EXTRACT -> Quad(
                stringResource(R.string.extract_pdf_txt_option),
                onPdfToTxtClick,
                stringResource(R.string.open_pdf_export_png_option),
                onPdfOpenForPngClick
            )
            ToolChoiceDialog.EXCEL_CONVERT -> Quad(
                stringResource(R.string.export_excel_csv_option),
                onExcelToCsvClick,
                stringResource(R.string.export_excel_pdf_option),
                onExcelToPdfClick
            )
            ToolChoiceDialog.TTS_OR_PRINT -> Quad(
                stringResource(R.string.open_for_tts_option),
                onOpenForTtsClick,
                stringResource(R.string.print_file_option),
                onPrintFileClick
            )
            ToolChoiceDialog.NONE -> Quad("", {}, "", {})
        }

        AlertDialog(
            onDismissRequest = { activeChoiceDialog = ToolChoiceDialog.NONE },
            title = {
                Text(
                    text = stringResource(R.string.choose_convert_mode_title),
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp)
                            .clickable {
                                activeChoiceDialog = ToolChoiceDialog.NONE
                                opt1Action()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.brandContainer
                    ) {
                        Box(modifier = Modifier.padding(14.dp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                text = opt1Text,
                                color = palette.onBrandContainer,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp)
                            .clickable {
                                activeChoiceDialog = ToolChoiceDialog.NONE
                                opt2Action()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.surface
                    ) {
                        Box(modifier = Modifier.padding(14.dp), contentAlignment = Alignment.CenterStart) {
                            Text(
                                text = opt2Text,
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { activeChoiceDialog = ToolChoiceDialog.NONE }) {
                    Text(text = stringResource(R.string.close))
                }
            }
        )
    }

    state.pendingSplitRequest?.let { req ->
        var rangeText by remember(req) { mutableStateOf("1-${minOf(3, req.totalPages)}") }
        AlertDialog(
            onDismissRequest = onDismissSplit,
            title = {
                Text(text = stringResource(R.string.split_dialog_title), fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${req.displayName}\n${stringResource(R.string.split_dialog_range_info, req.totalPages)}",
                        fontSize = 13.5.sp
                    )
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = { rangeText = it },
                        singleLine = true,
                        label = { Text(text = stringResource(R.string.split_dialog_hint)) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = { onExecuteSplit(rangeText) }) {
                    Text(text = stringResource(R.string.split_action))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissSplit) {
                    Text(text = stringResource(R.string.close))
                }
            }
        )
    }
}

private data class Quad(
    val t1: String,
    val a1: () -> Unit,
    val t2: String,
    val a2: () -> Unit
)

@Composable
private fun ToolBigCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    containerBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 134.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = containerBg,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accent),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = title,
                color = palette.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                color = palette.textSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}
