package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.PlaylistEntryItem
import com.example.engine.ResolvedVideoInfo
import com.example.engine.VideoQualityOption
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary

sealed interface QualityPickerUiState {
    data object Hidden : QualityPickerUiState
    data class Loading(val url: String, val stageMessage: String? = null) : QualityPickerUiState
    data class Ready(val info: ResolvedVideoInfo) : QualityPickerUiState
    data class Error(val url: String, val message: String) : QualityPickerUiState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QualityPickerSheet(
    state: QualityPickerUiState,
    onSelectQuality: (ResolvedVideoInfo, VideoQualityOption) -> Unit,
    onSelectPlaylist: (ResolvedVideoInfo, VideoQualityOption, List<PlaylistEntryItem>) -> Unit = { info, opt, _ ->
        onSelectQuality(info, opt)
    },
    onOpenInBrowser: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (state is QualityPickerUiState.Hidden) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = QuantumSurface,
        contentColor = QuantumTextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricViolet.copy(alpha = 0.2f))
                            .border(1.dp, ElectricViolet.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = ElectricVioletSoft,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Select Quality",
                        style = MaterialTheme.typography.titleLarge,
                        color = QuantumTextPrimary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("quality_picker_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_quality_picker),
                        tint = QuantumTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            when (state) {
                is QualityPickerUiState.Loading -> LoadingSection(
                    url = state.url,
                    stageMessage = state.stageMessage
                )
                is QualityPickerUiState.Error -> ErrorSection(
                    url = state.url,
                    message = state.message,
                    onOpenInBrowser = {
                        onDismiss()
                        onOpenInBrowser(state.url)
                    },
                    onDismiss = onDismiss
                )
                is QualityPickerUiState.Ready -> ReadySection(
                    info = state.info,
                    onSelect = { option -> onSelectQuality(state.info, option) },
                    onSelectPlaylist = { option, entries -> onSelectPlaylist(state.info, option, entries) }
                )
                QualityPickerUiState.Hidden -> Unit
            }
        }
    }
}

@Composable
private fun LoadingSection(
    url: String,
    stageMessage: String? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumObsidian)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(vertical = 28.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = NeonCyan,
            trackColor = QuantumBorder,
            strokeWidth = 3.dp,
            modifier = Modifier.size(38.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Resolving Video Streams...",
            style = MaterialTheme.typography.titleMedium,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = url,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp
            ),
            color = QuantumTextMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stageMessage ?: "Powered by Quantum Direct + yt-dlp",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricVioletSoft
        )
    }
}

@Composable
private fun ErrorSection(
    url: String,
    message: String,
    onOpenInBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumObsidian)
            .border(1.dp, Color(0xFFFF5252).copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(Color(0xFFFF5252).copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = Color(0xFFFF6E6E),
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Could Not Resolve Formats",
            style = MaterialTheme.typography.titleMedium,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextSecondary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onOpenInBrowser,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = NeonCyan,
                contentColor = Color(0xFF07090D)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("quality_picker_open_browser_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Language,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Open in Quantum Browser", fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onDismiss,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Close", color = QuantumTextSecondary)
        }
    }
}

@Composable
private fun ReadySection(
    info: ResolvedVideoInfo,
    onSelect: (VideoQualityOption) -> Unit,
    onSelectPlaylist: (VideoQualityOption, List<PlaylistEntryItem>) -> Unit
) {
    var selectedIds by remember(info.sourceUrl) {
        mutableStateOf(info.playlistEntries.map { it.id }.toSet())
    }
    var selectedPlaylistQuality by remember(info.sourceUrl) {
        mutableStateOf(info.qualities.firstOrNull())
    }

    // Video Metadata Header Card
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        QuantumObsidian,
                        ElectricViolet.copy(alpha = 0.14f)
                    )
                )
            )
            .border(1.dp, ElectricViolet.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(NeonCyan.copy(alpha = 0.16f))
                    .border(1.dp, NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = info.platformName.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.5.sp
                    ),
                    color = NeonCyan
                )
            }
            if (info.isPlaylist) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ElectricViolet.copy(alpha = 0.24f))
                        .border(1.dp, ElectricVioletSoft.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = ElectricVioletSoft,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "PLAYLIST • ${info.playlistEntries.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp
                        ),
                        color = ElectricVioletSoft
                    )
                }
            }
            if (info.formattedDuration.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = QuantumTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = info.formattedDuration,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp
                        ),
                        color = QuantumTextSecondary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = info.title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = QuantumTextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }

    Spacer(modifier = Modifier.height(14.dp))

    if (info.isPlaylist) {
        Text(
            text = "PLAYLIST QUALITY",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            ),
            color = QuantumTextMuted
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            info.qualities.forEach { opt ->
                val isSelected = selectedPlaylistQuality?.id == opt.id
                val accent = if (opt.isAudioOnly) NeonEmerald else NeonCyan
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) accent.copy(alpha = 0.2f) else QuantumObsidian)
                        .border(
                            1.dp,
                            if (isSelected) accent else QuantumBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedPlaylistQuality = opt }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (opt.isAudioOnly) "MP3" else opt.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        ),
                        color = if (isSelected) accent else QuantumTextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val chosenEntries = info.playlistEntries.filter { it.id in selectedIds }
        val chosenQuality = selectedPlaylistQuality ?: info.qualities.first()
        Button(
            onClick = { onSelectPlaylist(chosenQuality, chosenEntries) },
            enabled = chosenEntries.isNotEmpty(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricViolet,
                contentColor = QuantumTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("download_playlist_all_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (chosenEntries.size == info.playlistEntries.size) {
                    "Download All in Playlist (${chosenEntries.size})"
                } else {
                    "Download Selected (${chosenEntries.size})"
                },
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ITEMS (${chosenEntries.size}/${info.playlistEntries.size})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                ),
                color = QuantumTextMuted
            )
            Text(
                text = if (chosenEntries.size == info.playlistEntries.size) "Clear All" else "Select All",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = NeonCyan,
                modifier = Modifier
                    .clickable {
                        selectedIds = if (chosenEntries.size == info.playlistEntries.size) {
                            emptySet()
                        } else {
                            info.playlistEntries.map { it.id }.toSet()
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            info.playlistEntries.forEachIndexed { idx, entry ->
                val checked = entry.id in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(QuantumObsidian)
                        .border(
                            1.dp,
                            if (checked) ElectricViolet.copy(alpha = 0.45f) else QuantumBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            selectedIds = if (checked) selectedIds - entry.id else selectedIds + entry.id
                        }
                        .padding(end = 12.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedIds = if (isChecked) selectedIds + entry.id else selectedIds - entry.id
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = ElectricViolet,
                            checkmarkColor = QuantumTextPrimary,
                            uncheckedColor = QuantumTextMuted
                        )
                    )
                    Text(
                        text = "${idx + 1}. ${entry.title}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                        color = QuantumTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    } else {
        Text(
            text = "AVAILABLE FORMATS",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            ),
            color = QuantumTextMuted
        )

        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            info.qualities.forEach { option ->
                QualityOptionRow(
                    option = option,
                    onClick = { onSelect(option) }
                )
            }
        }
    }
}

@Composable
private fun QualityOptionRow(
    option: VideoQualityOption,
    onClick: () -> Unit
) {
    val accent = when {
        option.isAudioOnly -> NeonEmerald
        option.height >= 1440 -> ElectricVioletSoft
        option.height >= 1080 -> NeonCyan
        else -> QuantumTextSecondary
    }
    val borderColor = if (option.isAudioOnly || option.height >= 1080) {
        accent.copy(alpha = 0.45f)
    } else {
        QuantumBorder
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(QuantumObsidian)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("quality_option_${option.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (option.isAudioOnly) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = QuantumTextPrimary
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(accent.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = option.resolutionBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp
                            ),
                            color = accent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = option.detailLine,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp
                    ),
                    color = QuantumTextSecondary
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
