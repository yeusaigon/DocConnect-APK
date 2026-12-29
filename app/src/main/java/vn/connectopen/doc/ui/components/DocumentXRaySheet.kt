package vn.connectopen.doc.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocumentXRayReport
import vn.connectopen.doc.ui.theme.LocalBrandPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentXRaySheet(
    docTitle: String,
    report: DocumentXRayReport,
    onDismiss: () -> Unit
) {
    val palette = LocalBrandPalette.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.xray_sheet_title),
                        color = palette.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = docTitle,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                XRayMetricCard(
                    label = stringResource(R.string.xray_words),
                    value = "%,d".format(report.wordCount),
                    accent = palette.brandCobalt,
                    modifier = Modifier.weight(1f)
                )
                XRayMetricCard(
                    label = stringResource(R.string.xray_read_time),
                    value = stringResource(R.string.xray_minutes_fmt, report.estimatedReadMinutes),
                    accent = palette.badgeExcel,
                    modifier = Modifier.weight(1f)
                )
                XRayMetricCard(
                    label = stringResource(R.string.xray_listen_time),
                    value = stringResource(R.string.xray_minutes_fmt, report.estimatedListenMinutes),
                    accent = palette.badgeOther,
                    modifier = Modifier.weight(1f)
                )
            }

            if (report.phoneNumbers.isEmpty() && report.emails.isEmpty() && report.links.isEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = palette.surface,
                    border = BorderStroke(1.dp, palette.surfaceStroke)
                ) {
                    Text(
                        text = stringResource(R.string.xray_empty_contacts),
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (report.phoneNumbers.isNotEmpty()) {
                        XRaySectionLabel(stringResource(R.string.xray_phones, report.phoneNumbers.size))
                        report.phoneNumbers.forEach { phone ->
                            XRayEntityRow(
                                icon = Icons.Outlined.Call,
                                value = phone,
                                actionLabel = stringResource(R.string.xray_dial),
                                accent = palette.badgeExcel,
                                onAction = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                onCopy = { clipboard.setText(AnnotatedString(phone)) }
                            )
                        }
                    }

                    if (report.emails.isNotEmpty()) {
                        XRaySectionLabel(stringResource(R.string.xray_emails, report.emails.size))
                        report.emails.forEach { mail ->
                            XRayEntityRow(
                                icon = Icons.Outlined.Email,
                                value = mail,
                                actionLabel = stringResource(R.string.xray_mail),
                                accent = palette.brandCobalt,
                                onAction = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$mail")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                onCopy = { clipboard.setText(AnnotatedString(mail)) }
                            )
                        }
                    }

                    if (report.links.isNotEmpty()) {
                        XRaySectionLabel(stringResource(R.string.xray_links, report.links.size))
                        report.links.forEach { link ->
                            XRayEntityRow(
                                icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                value = link,
                                actionLabel = stringResource(R.string.open_link_action),
                                accent = palette.badgeSlides,
                                onAction = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                onCopy = { clipboard.setText(AnnotatedString(link)) }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun XRayMetricCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = label, color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun XRaySectionLabel(text: String) {
    val palette = LocalBrandPalette.current
    HorizontalDivider(color = palette.dividerSep)
    Text(
        text = text.uppercase(),
        color = palette.textSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.6.sp
    )
}

@Composable
private fun XRayEntityRow(
    icon: ImageVector,
    value: String,
    actionLabel: String,
    accent: Color,
    onAction: () -> Unit,
    onCopy: () -> Unit
) {
    val palette = LocalBrandPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = palette.surface,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            Text(
                text = value,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction),
                shape = RoundedCornerShape(8.dp),
                color = accent.copy(alpha = 0.14f)
            ) {
                Text(
                    text = actionLabel,
                    color = accent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                )
            }
            IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.copy_text),
                    tint = palette.textSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}
