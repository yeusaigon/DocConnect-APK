package vn.connectopen.doc.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.SystemVoiceOption
import vn.connectopen.doc.data.TtsUiState
import vn.connectopen.doc.ui.theme.LocalBrandPalette
import java.util.Locale

/**
 * Floating Karaoke & TTS Control Dock (replaces passive "playing" banner).
 * Shows real-time word-flash prompter box + sentence prev/pause/next + speed + sleep timer + voice selector.
 */
@Composable
fun TtsFloatingKaraokeDock(
    ttsState: TtsUiState,
    showKaraokePrompterBox: Boolean,
    accentColor: Color,
    onTogglePauseResume: () -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onCycleSpeed: () -> Unit,
    onSelectSleepTimer: (Int) -> Unit,
    onOpenVoicePicker: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!ttsState.isDockVisible) return

    var showTimerMenu by remember { mutableStateOf(false) }
    val total = ttsState.segments.size.coerceAtLeast(1)
    val curIdx = ttsState.currentSegmentIndex.coerceIn(0, total - 1)
    val activeSeg = ttsState.activeSegment
    val progress = ((curIdx + 1).toFloat() / total.toFloat()).coerceIn(0f, 1f)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0F172A),
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(99.dp)),
                color = Color(0xFF38BDF8),
                trackColor = Color.White.copy(alpha = 0.16f)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pageTag = activeSeg?.pageOrSlideIndex?.takeIf { it >= 0 }?.let { idx ->
                    " · ${stringResource(R.string.page_label, idx + 1)}"
                }.orEmpty()
                Text(
                    text = "${stringResource(R.string.tts_karaoke_banner, curIdx + 1, total)}$pageTag",
                    color = Color(0xFF93C5FD),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (ttsState.sleepRemainingSeconds > 0) {
                    val m = ttsState.sleepRemainingSeconds / 60
                    val s = ttsState.sleepRemainingSeconds % 60
                    Text(
                        text = String.format(Locale.US, "⏱ %d:%02d", m, s),
                        color = Color(0xFFFDE047),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (showKaraokePrompterBox && activeSeg != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    val text = activeSeg.text
                    val wStart = ttsState.wordStart.coerceIn(0, text.length)
                    val wEnd = ttsState.wordEnd.coerceIn(wStart, text.length)
                    val annotated = buildAnnotatedString {
                        if (wEnd > wStart) {
                            withStyle(SpanStyle(color = Color.White)) {
                                append(text.substring(0, wStart))
                            }
                            withStyle(
                                SpanStyle(
                                    background = Color(0xFFFDE047),
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold
                                )
                            ) {
                                append(text.substring(wStart, wEnd))
                            }
                            withStyle(SpanStyle(color = Color(0xFFCBD5E1))) {
                                append(text.substring(wEnd))
                            }
                        } else {
                            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                                append(text)
                            }
                        }
                    }
                    Text(
                        text = annotated,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockSquareButton(
                    icon = Icons.Outlined.SkipPrevious,
                    contentDesc = stringResource(R.string.tts_prev_sentence),
                    onClick = onPrevSentence
                )
                Surface(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .clickable(onClick = onTogglePauseResume),
                    shape = RoundedCornerShape(13.dp),
                    color = accentColor
                ) {
                    Box(
                        modifier = Modifier.background(Brush.linearGradient(listOf(Color(0xFF06ACFF), accentColor))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (ttsState.isSpeaking) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = stringResource(if (ttsState.isSpeaking) R.string.tts_pause else R.string.tts_resume),
                            tint = Color.White,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
                DockSquareButton(
                    icon = Icons.Outlined.SkipNext,
                    contentDesc = stringResource(R.string.tts_next_sentence),
                    onClick = onNextSentence
                )

                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCycleSpeed),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
                        Text(
                            text = String.format(Locale.US, "%.2gx", ttsState.speechRate),
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                Box {
                    Surface(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showTimerMenu = true },
                        shape = RoundedCornerShape(10.dp),
                        color = if (ttsState.sleepTimerMinutes > 0) Color(0xFFFDE047).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.12f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = stringResource(R.string.tts_sleep_timer),
                                tint = if (ttsState.sleepTimerMinutes > 0) Color(0xFFFDE047) else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    DropdownMenu(expanded = showTimerMenu, onDismissRequest = { showTimerMenu = false }) {
                        listOf(0, 15, 30, 60).forEach { mins ->
                            val label = if (mins == 0) stringResource(R.string.tts_sleep_off) else stringResource(R.string.tts_sleep_mins, mins)
                            DropdownMenuItem(
                                text = { Text(label, fontWeight = if (ttsState.sleepTimerMinutes == mins) FontWeight.ExtraBold else FontWeight.Normal) },
                                onClick = {
                                    showTimerMenu = false
                                    onSelectSleepTimer(mins)
                                },
                                trailingIcon = if (ttsState.sleepTimerMinutes == mins) {
                                    { Icon(Icons.Outlined.Check, contentDescription = null) }
                                } else null
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenVoicePicker),
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RecordVoiceOver,
                            contentDescription = null,
                            tint = Color(0xFF7DD3FC),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = ttsState.activeVoiceLabel.ifBlank { stringResource(R.string.tts_voice_choose) },
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(64.dp)
                        )
                    }
                }

                DockSquareButton(
                    icon = Icons.Outlined.Close,
                    contentDesc = stringResource(R.string.tts_stop),
                    tint = Color(0xFFCBD5E1),
                    onClick = onStop
                )
            }
        }
    }
}

@Composable
private fun DockSquareButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDesc: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.10f)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDesc, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemVoicePickerSheet(
    voices: List<SystemVoiceOption>,
    autoDetectLanguage: Boolean,
    selectedViVoiceName: String,
    selectedEnVoiceName: String,
    selectedDefaultVoiceName: String,
    previewingVoiceName: String?,
    speechRate: Float,
    onDismiss: () -> Unit,
    onAutoDetectChange: (Boolean) -> Unit,
    onSelectVoice: (SystemVoiceOption) -> Unit,
    onPreviewVoice: (SystemVoiceOption) -> Unit,
    onSpeechRateChange: (Float) -> Unit
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current

    val viVoices = remember(voices) { voices.filter { it.isVietnamese } }
    val enVoices = remember(voices) { voices.filter { it.isEnglish } }
    val otherVoices = remember(voices) { voices.filter { !it.isVietnamese && !it.isEnglish } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.tts_voice_sheet_title),
                    color = palette.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.close),
                    color = palette.brandCobalt,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.brandContainer.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, palette.brandCobalt.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAutoDetectChange(!autoDetectLanguage) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.tts_auto_lang_title),
                            color = palette.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.tts_auto_lang_sub),
                            color = palette.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                    Switch(checked = autoDetectLanguage, onCheckedChange = onAutoDetectChange)
                }
            }

            if (voices.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.surfaceStroke)
                ) {
                    Text(
                        text = stringResource(R.string.tts_no_voices_found),
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 290.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (viVoices.isNotEmpty()) {
                        item(key = "hdr_vi") {
                            Text(
                                text = stringResource(R.string.tts_voices_vi_header).uppercase(),
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp
                            )
                        }
                        items(viVoices, key = { it.name }) { voice ->
                            val isSelected = if (autoDetectLanguage) {
                                voice.name == selectedViVoiceName || (selectedViVoiceName.isBlank() && voice == viVoices.first())
                            } else {
                                voice.name == selectedDefaultVoiceName
                            }
                            VoiceOptionRow(
                                voice = voice,
                                selected = isSelected,
                                isPreviewing = previewingVoiceName == voice.name,
                                onSelect = { onSelectVoice(voice) },
                                onPreview = { onPreviewVoice(voice) }
                            )
                        }
                    }

                    if (enVoices.isNotEmpty()) {
                        item(key = "hdr_en") {
                            Text(
                                text = stringResource(R.string.tts_voices_en_header).uppercase(),
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(enVoices, key = { it.name }) { voice ->
                            val isSelected = if (autoDetectLanguage) {
                                voice.name == selectedEnVoiceName || (selectedEnVoiceName.isBlank() && voice == enVoices.first())
                            } else {
                                voice.name == selectedDefaultVoiceName
                            }
                            VoiceOptionRow(
                                voice = voice,
                                selected = isSelected,
                                isPreviewing = previewingVoiceName == voice.name,
                                onSelect = { onSelectVoice(voice) },
                                onPreview = { onPreviewVoice(voice) }
                            )
                        }
                    }

                    if (otherVoices.isNotEmpty()) {
                        item(key = "hdr_other") {
                            Text(
                                text = stringResource(R.string.tts_voices_other_header).uppercase(),
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        items(otherVoices.take(20), key = { it.name }) { voice ->
                            val isSelected = !autoDetectLanguage && voice.name == selectedDefaultVoiceName
                            VoiceOptionRow(
                                voice = voice,
                                selected = isSelected,
                                isPreviewing = previewingVoiceName == voice.name,
                                onSelect = { onSelectVoice(voice) },
                                onPreview = { onPreviewVoice(voice) }
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.surfaceStroke)
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.tts_default_rate), color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(String.format(Locale.US, "%.2fx", speechRate), color = palette.brandCobalt, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Slider(
                        value = speechRate,
                        onValueChange = onSpeechRateChange,
                        valueRange = 0.75f..1.75f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = palette.brandCobalt,
                            activeTrackColor = palette.brandCobalt
                        )
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    val primary = Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(primary) }.onFailure {
                        runCatching {
                            context.startActivity(
                                Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 46.dp)
            ) {
                Text(
                    text = stringResource(R.string.tts_open_android_settings),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun VoiceOptionRow(
    voice: SystemVoiceOption,
    selected: Boolean,
    isPreviewing: Boolean,
    onSelect: () -> Unit,
    onPreview: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) palette.brandContainer.copy(alpha = 0.75f) else palette.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) palette.brandCobalt else palette.surfaceStroke
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = voice.displayName,
                        color = palette.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (voice.isNetworkRequired) Color(0xFFFEF3C7) else Color(0xFFD1FAE5)
                    ) {
                        Text(
                            text = stringResource(if (voice.isNetworkRequired) R.string.tts_badge_network else R.string.tts_badge_offline),
                            color = if (voice.isNetworkRequired) Color(0xFF92400E) else Color(0xFF047857),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = voice.localeTag,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            Surface(
                modifier = Modifier
                    .defaultMinSize(minHeight = 34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .clickable(onClick = onPreview),
                shape = RoundedCornerShape(9.dp),
                color = palette.brandContainer
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(
                        text = stringResource(if (isPreviewing) R.string.tts_voice_previewing else R.string.tts_voice_preview),
                        color = palette.brandCobalt,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}
