package vn.connectopen.doc.ui.screens

import android.os.Build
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FontDownload
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.ReaderCanvasTheme
import vn.connectopen.doc.data.ReaderFontPreset
import vn.connectopen.doc.data.TextNormalizeUtils
import vn.connectopen.doc.data.ThemeMode
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.AuthorAndUpdateCard
import vn.connectopen.doc.ui.components.CommunityManifestoCard
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    state: DocUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onCanvasThemeChange: (ReaderCanvasTheme) -> Unit,
    onFontPresetChange: (ReaderFontPreset) -> Unit,
    onImportCustomFonts: () -> Unit,
    onDeleteCustomFont: (String) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onPdfNightInvertChange: (Boolean) -> Unit,
    onFreezeHeaderChange: (Boolean) -> Unit,
    onFitWidthDefaultChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SettingsGroupCard(title = stringResource(R.string.settings_appearance)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                Triple(ThemeMode.SYSTEM, R.string.theme_system, Icons.Outlined.BrightnessAuto),
                                Triple(ThemeMode.LIGHT, R.string.theme_light, Icons.Outlined.LightMode),
                                Triple(ThemeMode.DARK, R.string.theme_dark, Icons.Outlined.DarkMode)
                            ).forEach { (mode, labelRes, icon) ->
                                val selected = state.themeMode == mode
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 56.dp)
                                        .clickable { onThemeModeChange(mode) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) palette.brandContainer else palette.tonalButtonBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) palette.brandCobalt else palette.surfaceStroke
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (selected) palette.brandCobalt else palette.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = stringResource(labelRes),
                                            color = if (selected) palette.brandCobalt else palette.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.brand_color_label),
                                    color = palette.textSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clickable { onDynamicColorChange(false) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (!state.dynamicColorEnabled) palette.brandContainer else palette.tonalButtonBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (!state.dynamicColorEnabled) palette.brandCobalt else palette.surfaceStroke
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(palette.brandCobalt)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(start = 3.dp, end = 6.dp)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(palette.brandSky)
                                        )
                                        Text(
                                            text = stringResource(R.string.color_brand_cobalt),
                                            color = if (!state.dynamicColorEnabled) palette.brandCobalt else palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clickable { onDynamicColorChange(true) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (state.dynamicColorEnabled) palette.brandContainer else palette.tonalButtonBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (state.dynamicColorEnabled) palette.brandCobalt else palette.surfaceStroke
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(R.string.color_material_you),
                                            color = if (state.dynamicColorEnabled) palette.brandCobalt else palette.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsGroupCard(title = stringResource(R.string.settings_reading_defaults)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.canvas_theme_label),
                            color = palette.textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ReaderCanvasTheme.FOLLOW_APP to R.string.canvas_follow_app,
                                ReaderCanvasTheme.PAPER_LIGHT to R.string.canvas_paper,
                                ReaderCanvasTheme.SEPIA to R.string.canvas_sepia,
                                ReaderCanvasTheme.OLED_NIGHT to R.string.canvas_oled
                            ).forEach { (theme, labelRes) ->
                                val selected = state.readerCanvasTheme == theme
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 44.dp)
                                        .clickable { onCanvasThemeChange(theme) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) palette.brandContainer else palette.tonalButtonBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) palette.brandCobalt else palette.surfaceStroke
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            color = if (selected) palette.brandCobalt else palette.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = palette.dividerSep)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.font_size_label),
                                color = palette.textPrimary,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${state.fontSizeSp.roundToInt()} sp",
                                color = palette.brandCobalt,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                        Slider(
                            value = state.fontSizeSp,
                            onValueChange = onFontSizeChange,
                            valueRange = 13f..24f,
                            steps = 10,
                            colors = SliderDefaults.colors(
                                thumbColor = palette.brandCobalt,
                                activeTrackColor = palette.brandCobalt
                            )
                        )

                        HorizontalDivider(color = palette.dividerSep)

                        SettingSwitchRow(
                            label = stringResource(R.string.fit_width_default),
                            checked = state.fitWidthLocked,
                            onCheckedChange = onFitWidthDefaultChange
                        )
                        SettingSwitchRow(
                            label = stringResource(R.string.pdf_night_invert),
                            checked = state.pdfNightInvert,
                            onCheckedChange = onPdfNightInvertChange
                        )
                        SettingSwitchRow(
                            label = stringResource(R.string.freeze_header_row),
                            checked = state.freezeHeaderRow,
                            onCheckedChange = onFreezeHeaderChange
                        )
                    }
                }

                SettingsGroupCard(title = stringResource(R.string.settings_fonts_section)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                ReaderFontPreset.DOCUMENT_DEFAULT to R.string.font_preset_default,
                                ReaderFontPreset.SYSTEM_ANDROID to R.string.font_preset_system,
                                ReaderFontPreset.BE_VIETNAM_PRO to R.string.font_preset_bevietnam,
                                ReaderFontPreset.CLASSIC_SERIF to R.string.font_preset_serif
                            ).forEach { (preset, labelRes) ->
                                val selected = state.readerFontPreset == preset
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 42.dp)
                                        .clickable { onFontPresetChange(preset) },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) palette.brandContainer else palette.tonalButtonBg,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) palette.brandCobalt else palette.surfaceStroke
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            color = if (selected) palette.brandCobalt else palette.textPrimary,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = stringResource(R.string.builtin_fonts_summary),
                            color = palette.textSecondary,
                            fontSize = 12.sp
                        )

                        HorizontalDivider(color = palette.dividerSep)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.custom_fonts_count, state.customFonts.size),
                                color = palette.textPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = onImportCustomFonts,
                                modifier = Modifier.defaultMinSize(minHeight = 42.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = palette.brandContainer,
                                    contentColor = palette.brandCobalt
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FontDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = stringResource(R.string.import_custom_fonts_cta),
                                    modifier = Modifier.padding(start = 6.dp),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        state.customFonts.forEach { font ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(11.dp),
                                color = palette.surface
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = font.familyName,
                                            color = palette.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val styleTag = buildString {
                                            append(if (font.weight >= 700) "Bold" else "Regular")
                                            if (font.isItalic) append(" Italic")
                                            append(" · ")
                                            append(TextNormalizeUtils.formatFileSize(font.sizeBytes))
                                        }
                                        Text(
                                            text = styleTag,
                                            color = palette.textSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCustomFont(font.fileName) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = stringResource(R.string.remove_font),
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsGroupCard(title = stringResource(R.string.settings_storage)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.cache_summary_format,
                                state.cacheFileCount,
                                TextNormalizeUtils.formatFileSize(state.cacheSizeBytes)
                            ),
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onClearCache,
                            modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = palette.tonalButtonBg,
                                contentColor = palette.textPrimary
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.clear_cache),
                                modifier = Modifier.padding(start = 6.dp),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                CommunityManifestoCard()

                AuthorAndUpdateCard(
                    latestFoundTag = state.latestFoundUpdate?.tagName,
                    isChecking = state.isCheckingUpdate,
                    onActionClick = onCheckUpdates
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalBrandPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.textPrimary,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    content: @Composable () -> Unit
) {
    val palette = LocalBrandPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title.uppercase(),
            color = palette.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = palette.surfaceLowest,
            border = BorderStroke(1.dp, palette.surfaceStroke)
        ) {
            content()
        }
    }
}
