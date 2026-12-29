package vn.connectopen.doc.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.BuildConfig
import vn.connectopen.doc.R
import vn.connectopen.doc.data.DocFormat
import vn.connectopen.doc.ui.theme.LocalBrandPalette

@Composable
fun DocConnectLogoImage(
    size: Dp = 42.dp,
    cornerRadius: Dp = 11.dp,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.brand_logo_mark),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
    )
}

@Composable
fun FormatBadgePill(
    format: DocFormat,
    modifier: Modifier = Modifier
) {
    val (c1, c2, shortTag) = when (format) {
        DocFormat.PDF -> Triple(Color(0xFFFB7185), Color(0xFFE11D48), "PDF")
        DocFormat.DOCX -> Triple(Color(0xFF3B82F6), Color(0xFF004BE5), "DOC")
        DocFormat.ODT -> Triple(Color(0xFF3B82F6), Color(0xFF1D4ED8), "ODT")
        DocFormat.RTF -> Triple(Color(0xFF38BDF8), Color(0xFF0284C7), "RTF")
        DocFormat.XLSX, DocFormat.XLS, DocFormat.ODS, DocFormat.CSV -> Triple(
            Color(0xFF10B981),
            Color(0xFF059669),
            when (format) {
                DocFormat.CSV -> "CSV"
                DocFormat.ODS -> "ODS"
                else -> "XLS"
            }
        )
        DocFormat.PPTX -> Triple(Color(0xFFFB923C), Color(0xFFEA580C), "PPT")
        DocFormat.XML -> Triple(Color(0xFF06B6D4), Color(0xFF0E7490), "XML")
        DocFormat.JSON -> Triple(Color(0xFFF59E0B), Color(0xFFB45309), "JSON")
        DocFormat.HTML -> Triple(Color(0xFFF97316), Color(0xFFC2410C), "HTML")
        DocFormat.EPUB -> Triple(Color(0xFF14B8A6), Color(0xFF0F766E), "EPUB")
        DocFormat.EMAIL -> Triple(Color(0xFF6366F1), Color(0xFF4338CA), "EML")
        DocFormat.SVG -> Triple(Color(0xFFF43F5E), Color(0xFFBE123C), "SVG")
        DocFormat.XPS -> Triple(Color(0xFF64748B), Color(0xFF334155), "XPS")
        DocFormat.SQLITE -> Triple(Color(0xFF0D9488), Color(0xFF115E59), "DB")
        DocFormat.ARCHIVE -> Triple(Color(0xFFD97706), Color(0xFFB45309), "ZIP")
        DocFormat.CODE -> Triple(Color(0xFF475569), Color(0xFF1E293B), "CODE")
        DocFormat.MARKDOWN -> Triple(Color(0xFF8B5CF6), Color(0xFF6D28D9), "MD")
        DocFormat.TEXT -> Triple(Color(0xFF8B5CF6), Color(0xFF6D28D9), "TXT")
        else -> Triple(Color(0xFF64748B), Color(0xFF334155), format.badge.take(4))
    }

    // Commercial gradient folded-corner document thumbnail icon
    Box(
        modifier = modifier.size(width = 38.dp, height = 43.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val fold = w * 0.28f
            val r = w * 0.14f

            val sheet = Path().apply {
                moveTo(r, 0f)
                lineTo(w - fold, 0f)
                lineTo(w, fold)
                lineTo(w, h - r)
                quadraticTo(w, h, w - r, h)
                lineTo(r, h)
                quadraticTo(0f, h, 0f, h - r)
                lineTo(0f, r)
                quadraticTo(0f, 0f, r, 0f)
                close()
            }
            drawPath(
                path = sheet,
                brush = Brush.linearGradient(colors = listOf(c1, c2))
            )

            val corner = Path().apply {
                moveTo(w - fold, 0f)
                lineTo(w - fold, fold)
                lineTo(w, fold)
                close()
            }
            drawPath(
                path = corner,
                color = Color.White.copy(alpha = 0.42f)
            )
        }
        Text(
            text = shortTag,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            modifier = Modifier.padding(bottom = 7.dp)
        )
    }
}

/**
 * Original Doc Connect Folder Icon (Mẫu 3):
 * Warm amber-gold folder silhouette with peeking Doc Connect document sheet when open
 * and a crisp Cobalt Doc Lens magnifier badge at the bottom-right corner.
 */
@Composable
fun DocLensFolderIcon(
    isOpen: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    Canvas(modifier = modifier.size(width = size, height = size * 0.92f)) {
        val w = this.size.width
        val h = this.size.height

        // Back warm amber tab
        val backPath = Path().apply {
            moveTo(w * 0.06f, h * 0.18f)
            quadraticTo(w * 0.06f, h * 0.07f, w * 0.17f, h * 0.07f)
            lineTo(w * 0.39f, h * 0.07f)
            lineTo(w * 0.48f, h * 0.19f)
            lineTo(w * 0.86f, h * 0.19f)
            quadraticTo(w * 0.95f, h * 0.19f, w * 0.95f, h * 0.30f)
            lineTo(w * 0.95f, h * 0.82f)
            quadraticTo(w * 0.95f, h * 0.93f, w * 0.84f, h * 0.93f)
            lineTo(w * 0.17f, h * 0.93f)
            quadraticTo(w * 0.06f, h * 0.93f, w * 0.06f, h * 0.82f)
            close()
        }
        drawPath(
            path = backPath,
            brush = Brush.linearGradient(listOf(Color(0xFFF59E0B), Color(0xFFB45309)))
        )

        // When expanded: show a crisp Cobalt Doc Connect page peeking higher from inside
        if (isOpen) {
            drawRoundRect(
                brush = Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF004BE5))),
                topLeft = Offset(w * 0.18f, h * 0.17f),
                size = Size(w * 0.62f, h * 0.36f),
                cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
            )
            drawLine(
                color = Color.White,
                start = Offset(w * 0.28f, h * 0.28f),
                end = Offset(w * 0.66f, h * 0.28f),
                strokeWidth = w * 0.045f,
                cap = StrokeCap.Round
            )
        }

        // Front rounded golden pocket (tilts slightly down when open)
        val frontTop = if (isOpen) h * 0.42f else h * 0.32f
        val leftSkew = if (isOpen) w * 0.02f else w * 0.06f
        val rightTopX = if (isOpen) w * 0.98f else w * 0.95f
        val frontPath = Path().apply {
            moveTo(leftSkew, frontTop + h * 0.08f)
            quadraticTo(leftSkew, frontTop, leftSkew + w * 0.10f, frontTop)
            lineTo(rightTopX - w * 0.10f, frontTop)
            quadraticTo(rightTopX, frontTop, rightTopX, frontTop + h * 0.09f)
            lineTo(w * 0.93f, h * 0.84f)
            quadraticTo(w * 0.92f, h * 0.93f, w * 0.82f, h * 0.93f)
            lineTo(w * 0.17f, h * 0.93f)
            quadraticTo(w * 0.08f, h * 0.93f, w * 0.07f, h * 0.84f)
            close()
        }
        drawPath(
            path = frontPath,
            brush = Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFF59E0B)))
        )

        // Original Doc Lens Magnifier Badge (Cobalt ring + crisp white border)
        val badgeCenter = Offset(w * 0.74f, h * 0.71f)
        val badgeRadius = w * 0.22f
        drawCircle(color = Color.White, radius = badgeRadius + w * 0.038f, center = badgeCenter)
        drawCircle(
            brush = Brush.linearGradient(listOf(Color(0xFF06ACFF), Color(0xFF004BE5))),
            radius = badgeRadius,
            center = badgeCenter
        )
        val lensCenter = Offset(badgeCenter.x - badgeRadius * 0.14f, badgeCenter.y - badgeRadius * 0.14f)
        val lensR = badgeRadius * 0.36f
        drawCircle(
            color = Color.White,
            radius = lensR,
            center = lensCenter,
            style = Stroke(width = w * 0.048f)
        )
        drawLine(
            color = Color.White,
            start = Offset(lensCenter.x + lensR * 0.72f, lensCenter.y + lensR * 0.72f),
            end = Offset(badgeCenter.x + badgeRadius * 0.50f, badgeCenter.y + badgeRadius * 0.50f),
            strokeWidth = w * 0.052f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun ConciseBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = palette.bannerSuccessBg,
        border = BorderStroke(1.dp, palette.bannerSuccessBorder)
    ) {
        Text(
            text = text,
            color = palette.bannerSuccessText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

/**
 * Unified Brand, Commitment, Cache & Update Footer Card (zero duplicate "Doc Connect" blocks).
 */
@Composable
fun BrandFooterAndStorageCard(
    cacheFileCount: Int,
    cacheSummaryText: String,
    latestFoundTag: String?,
    isChecking: Boolean,
    onClearCache: () -> Unit,
    onCheckUpdates: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.brandContainer.copy(alpha = 0.55f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                DocConnectLogoImage(size = 42.dp, cornerRadius = 11.dp)

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            color = palette.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = palette.brandCobalt.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                color = palette.brandCobalt,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = palette.brandCobalt,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.manifesto_commitment),
                            color = palette.brandCobalt,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${stringResource(R.string.author_name)} · ${BuildConfig.BUILD_DATE}",
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (latestFoundTag != null) {
                    Button(
                        onClick = onCheckUpdates,
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.update_button_tag, latestFoundTag),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                } else {
                    FilledTonalButton(
                        onClick = onCheckUpdates,
                        enabled = !isChecking,
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandCobalt,
                            contentColor = Color.White
                        )
                    ) {
                        Text(
                            text = if (isChecking) stringResource(R.string.checking_updates)
                            else stringResource(R.string.check_button),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            HorizontalDivider(color = palette.dividerSep)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cacheSummaryText,
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = onClearCache,
                    enabled = cacheFileCount > 0,
                    modifier = Modifier.defaultMinSize(minHeight = 38.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.tonalButtonBg,
                        contentColor = palette.textPrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.clear_cache_short),
                        modifier = Modifier.padding(start = 5.dp),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
