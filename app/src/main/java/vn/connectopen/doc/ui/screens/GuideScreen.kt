package vn.connectopen.doc.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import vn.connectopen.doc.R
import vn.connectopen.doc.data.AuthorizedFolder
import vn.connectopen.doc.ui.DocUiState
import vn.connectopen.doc.ui.components.AuthorAndUpdateCard
import vn.connectopen.doc.ui.components.CommunityManifestoCard
import vn.connectopen.doc.ui.theme.LocalBrandPalette

@Composable
fun GuideScreen(
    state: DocUiState,
    onAddFolder: () -> Unit,
    onRemoveFolder: (AuthorizedFolder) -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.guide_gestures_section).uppercase(),
                    color = palette.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )

                GestureCard(
                    icon = Icons.Outlined.TouchApp,
                    title = stringResource(R.string.gesture_1_title),
                    desc = stringResource(R.string.gesture_1_desc)
                )
                GestureCard(
                    icon = Icons.Outlined.Pinch,
                    title = stringResource(R.string.gesture_2_title),
                    desc = stringResource(R.string.gesture_2_desc)
                )
                GestureCard(
                    icon = Icons.Outlined.Swipe,
                    title = stringResource(R.string.gesture_3_title),
                    desc = stringResource(R.string.gesture_3_desc)
                )
                GestureCard(
                    icon = Icons.Outlined.LockOpen,
                    title = stringResource(R.string.gesture_4_title),
                    desc = stringResource(R.string.gesture_4_desc)
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.authorized_folders_section, state.authorizedFolders.size).uppercase(),
                        color = palette.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp
                    )
                    FilledTonalButton(
                        onClick = onAddFolder,
                        modifier = Modifier.defaultMinSize(minHeight = 40.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = palette.brandContainer,
                            contentColor = palette.brandCobalt
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.add_folder_button),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (state.authorizedFolders.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = palette.surfaceLowest,
                        border = BorderStroke(1.dp, palette.surfaceStroke)
                    ) {
                        Text(
                            text = stringResource(R.string.no_folder_granted),
                            color = palette.textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    state.authorizedFolders.forEach { folder ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = palette.surfaceLowest,
                            border = BorderStroke(1.dp, palette.surfaceStroke)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = palette.brandCobalt
                                )
                                Text(
                                    text = folder.displayName,
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onRemoveFolder(folder) },
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = stringResource(R.string.remove_folder),
                                        tint = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.padding(top = 4.dp))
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
private fun GestureCard(
    icon: ImageVector,
    title: String,
    desc: String
) {
    val palette = LocalBrandPalette.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = palette.surfaceLowest,
        border = BorderStroke(1.dp, palette.surfaceStroke)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.brandContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = palette.brandCobalt,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = desc,
                    color = palette.textSecondary,
                    fontSize = 12.5.sp
                )
            }
        }
    }
}
