package vn.connectopen.doc.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.ui.components.DocConnectLogoImage
import vn.connectopen.doc.ui.theme.LocalBrandPalette

@Composable
fun OnboardingScreen(
    supportsFullDeviceScan: Boolean,
    onRequestFullDeviceScan: () -> Unit,
    onQuickScanDownload: () -> Unit,
    onQuickScanDocuments: () -> Unit,
    onPickSingleFile: () -> Unit,
    onSkipToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrandPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.bgPrimary)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .background(Brush.linearGradient(listOf(palette.brandSky, palette.brandBright, palette.brandDeep)))
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DocConnectLogoImage(size = 84.dp, cornerRadius = 22.dp)
                Text(
                    text = stringResource(R.string.app_name),
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = stringResource(R.string.no_login_badge),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "PDF" to Color(0xFFE11D48),
                    "Word" to Color(0xFF004BE5),
                    "Excel" to Color(0xFF059669),
                    "Slide" to Color(0xFFEA580C)
                ).forEach { (label, color) ->
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = color.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = label,
                            color = color,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (supportsFullDeviceScan) {
                Button(
                    onClick = onRequestFullDeviceScan,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.brandCobalt, contentColor = Color.White)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.ManageSearch, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(stringResource(R.string.scan_all_device_cta), fontSize = 15.5.sp, fontWeight = FontWeight.ExtraBold)
                }
            } else {
                Button(
                    onClick = onQuickScanDownload,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.brandCobalt, contentColor = Color.White)
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(stringResource(R.string.quick_folder_download), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                }
                FilledTonalButton(
                    onClick = onQuickScanDocuments,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = palette.brandContainer,
                        contentColor = palette.onBrandContainer
                    )
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.size(10.dp))
                    Text(stringResource(R.string.quick_folder_documents), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            FilledTonalButton(
                onClick = onPickSingleFile,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = palette.tonalButtonBg,
                    contentColor = palette.textPrimary
                )
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.size(10.dp))
                Text(stringResource(R.string.pick_single_file_cta), fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            }

            TextButton(
                onClick = onSkipToLibrary,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(stringResource(R.string.skip_to_library), color = palette.textSecondary, fontWeight = FontWeight.Bold)
            }
        }
    }
}
