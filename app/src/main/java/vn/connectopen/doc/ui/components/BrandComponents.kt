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
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
 * Connect Open Standard: Community Manifesto Card.
 */
@Composable
fun CommunityManifestoCard(modifier: Modifier = Modifier) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.brandContainer,
        border = BorderStroke(1.dp, palette.brandCobalt.copy(alpha = 0.25f))
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.brandCobalt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.manifesto_title),
                    color = palette.onBrandContainer,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.manifesto_commitment),
                    color = palette.brandCobalt,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.manifesto_offline_note),
                    color = palette.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        }
    }
}

/**
 * Connect Open Standard: 2-line · 1-action-button Author & Update Card.
 */
@Composable
fun AuthorAndUpdateCard(
    latestFoundTag: String?,
    isChecking: Boolean,
    onActionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                        color = palette.brandContainer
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
                Text(
                    text = "${stringResource(R.string.author_name)} · ${BuildConfig.BUILD_DATE}",
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (latestFoundTag != null) {
                Button(
                    onClick = onActionClick,
                    modifier = Modifier.defaultMinSize(minHeight = 42.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.brandCobalt,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = stringResource(R.string.update_button_tag, latestFoundTag),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            } else {
                FilledTonalButton(
                    onClick = onActionClick,
                    enabled = !isChecking,
                    modifier = Modifier.defaultMinSize(minHeight = 42.dp),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.brandCobalt,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isChecking) stringResource(R.string.checking_updates)
                        else stringResource(R.string.check_button),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
