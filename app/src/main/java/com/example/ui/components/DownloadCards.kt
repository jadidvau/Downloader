package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DownloadCategory
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.data.FormatUtils
import com.example.data.NetworkSource
import com.example.data.SegmentEntity
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumAmber
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumCoral
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary

@Composable
fun NetworkInterfaceCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    speedBps: Long,
    linkMbps: Int,
    sessionBytes: Long,
    available: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    testTag: String,
    toggleContentDescription: String,
    modifier: Modifier = Modifier
) {
    val active = available && enabled
    val borderColor by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.55f) else QuantumBorder,
        label = "net_border"
    )
    val statusText = when {
        !enabled -> "DISABLED"
        !available -> "NO SIGNAL"
        linkMbps > 0 -> "LINK $linkMbps Mbps"
        else -> "CONNECTED"
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        if (active) accent.copy(alpha = 0.09f) else QuantumSurface,
                        QuantumSurface
                    )
                )
            )
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent.copy(alpha = 0.16f) else Color(0xFF1D2534)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (active) accent else QuantumTextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp),
                        color = if (active) QuantumTextPrimary else QuantumTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    modifier = Modifier
                        .scale(0.85f)
                        .testTag(testTag),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF07090D),
                        checkedTrackColor = accent,
                        uncheckedThumbColor = QuantumTextMuted,
                        uncheckedTrackColor = Color(0xFF1E2636),
                        uncheckedBorderColor = QuantumBorder
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = FormatUtils.formatSpeedMBps(if (enabled) speedBps else 0L),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (active) accent else QuantumTextMuted,
                    maxLines = 1
                )
                Text(
                    text = "MB/s",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = QuantumTextSecondary,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp
                    ),
                    color = if (active) accent.copy(alpha = 0.85f) else QuantumTextMuted,
                    maxLines = 1
                )
                Text(
                    text = FormatUtils.formatBytes(sessionBytes),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp
                    ),
                    color = QuantumTextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ActiveDownloadCard(
    item: DownloadEntity,
    segments: List<SegmentEntity>,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRefreshLink: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = item.downloadStatus
    val animatedProgress by animateFloatAsState(
        targetValue = item.progressFraction,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 200f),
        label = "dl_progress"
    )
    val statusColor = when (status) {
        DownloadStatus.DOWNLOADING -> ElectricVioletSoft
        DownloadStatus.PROBING, DownloadStatus.QUEUED -> NeonCyan
        DownloadStatus.MERGING -> NeonEmerald
        DownloadStatus.PAUSED -> QuantumAmber
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> QuantumCoral
        DownloadStatus.COMPLETED -> NeonEmerald
    }
    val statusLabel = when (status) {
        DownloadStatus.QUEUED -> "QUEUED"
        DownloadStatus.PROBING -> "PROBING"
        DownloadStatus.DOWNLOADING -> "${item.activeThreads.coerceAtLeast(1)}T ACTIVE"
        DownloadStatus.MERGING -> "VERIFYING & MERGING"
        DownloadStatus.PAUSED -> "PAUSED"
        DownloadStatus.FAILED -> "FAILED"
        DownloadStatus.CANCELLED -> "CANCELLED"
        DownloadStatus.COMPLETED -> "COMPLETED"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumSurface)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(14.dp)
            .testTag("active_download_card_${item.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileTypeBadge(fileName = item.fileName, mimeType = item.mimeType, accent = statusColor)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                        color = QuantumTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp
                            ),
                            color = statusColor
                        )
                        if (item.supportsRanges) {
                            Text(
                                text = "• ${item.threadCount}x RANGE",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.5.sp
                                ),
                                color = QuantumTextMuted
                            )
                        }
                    }
                }
                Text(
                    text = if (item.totalBytes > 0L) "${(animatedProgress * 100).toInt()}%" else "--",
                    style = MaterialTheme.typography.labelLarge,
                    color = QuantumTextPrimary
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Multi-threaded segment visualizer strip (shows live parallel chunks colored by interface)
            SegmentHeatStrip(
                segments = segments,
                fallbackProgress = animatedProgress,
                fallbackColor = if (status == DownloadStatus.PAUSED) QuantumAmber else ElectricViolet
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Size + Speed + ETA metrics row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (item.totalBytes > 0L) {
                        "${FormatUtils.formatBytes(item.downloadedBytes)} / ${FormatUtils.formatBytes(item.totalBytes)}"
                    } else {
                        FormatUtils.formatBytes(item.downloadedBytes)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = QuantumTextSecondary
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (status == DownloadStatus.DOWNLOADING) {
                        Text(
                            text = FormatUtils.formatSpeedLabel(item.speedBytesPerSec),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ElectricVioletSoft
                        )
                        Text(
                            text = "ETA ${FormatUtils.formatEta(item.etaSeconds)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = QuantumTextMuted
                        )
                    }
                }
            }

            // Per-interface byte split when downloading across Wi-Fi & Mobile
            if (item.wifiBytes > 0L || item.mobileBytes > 0L) {
                Spacer(modifier = Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (item.wifiBytes > 0L) {
                        Text(
                            text = "Wi-Fi ${FormatUtils.formatBytes(item.wifiBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = NeonCyan
                        )
                    }
                    if (item.mobileBytes > 0L) {
                        Text(
                            text = "Mobile ${FormatUtils.formatBytes(item.mobileBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = NeonEmerald
                        )
                    }
                }
            }

            if (!item.errorMessage.isNullOrBlank() && status == DownloadStatus.FAILED) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(QuantumCoral.copy(alpha = 0.12f))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = QuantumCoral,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.errorMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                        color = QuantumCoral,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Action row (all IconButtons preserve full 48dp minimum touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status.isActive && status != DownloadStatus.MERGING) {
                    IconButton(
                        onClick = onPause,
                        modifier = Modifier.testTag("pause_download_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = stringResource(R.string.cd_pause_download),
                            tint = NeonCyan,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("cancel_download_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_cancel_download),
                            tint = QuantumCoral,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                } else if (status.isResumable) {
                    if (status == DownloadStatus.FAILED || status == DownloadStatus.PAUSED) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(NeonCyan.copy(alpha = 0.12f))
                                .border(1.dp, NeonCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onRefreshLink)
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .testTag("refresh_link_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Sync,
                                contentDescription = stringResource(R.string.cd_refresh_expired_link),
                                tint = NeonCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Refresh Link",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                ),
                                color = NeonCyan
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onResume,
                        modifier = Modifier.testTag("resume_download_${item.id}")
                    ) {
                        Icon(
                            imageVector = if (status == DownloadStatus.FAILED) Icons.Rounded.Refresh else Icons.Rounded.PlayArrow,
                            contentDescription = if (status == DownloadStatus.FAILED) {
                                stringResource(R.string.cd_retry_download)
                            } else {
                                stringResource(R.string.cd_resume_download)
                            },
                            tint = NeonEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_download_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = QuantumTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CompletedDownloadCard(
    item: DownloadEntity,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumSurface)
            .border(1.dp, NeonEmerald.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .clickable(onClick = onOpen)
            .padding(14.dp)
            .testTag("completed_download_card_${item.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FileTypeBadge(fileName = item.fileName, mimeType = item.mimeType, accent = NeonEmerald)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                        color = QuantumTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = NeonEmerald,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        val folderLabel = DownloadCategory.displaySubfolder(item.fileName, item.mimeType)
                        Text(
                            text = "${FormatUtils.formatBytes(item.totalBytes)} • $folderLabel",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = NeonEmerald,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onOpen,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = NeonEmerald.copy(alpha = 0.16f),
                        contentColor = NeonEmerald
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("open_download_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_open_file),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Open / Play",
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.testTag("share_download_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = stringResource(R.string.cd_share_file),
                            tint = QuantumTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_completed_${item.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_item),
                            tint = QuantumTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SegmentHeatStrip(
    segments: List<SegmentEntity>,
    fallbackProgress: Float,
    fallbackColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
    ) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(h / 2f, h / 2f)

        drawRoundRect(
            color = Color(0xFF1F2839),
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = corner
        )

        if (segments.isEmpty()) {
            if (fallbackProgress > 0f) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(NeonCyan, fallbackColor, NeonEmerald)),
                    topLeft = Offset.Zero,
                    size = Size(w * fallbackProgress.coerceIn(0f, 1f), h),
                    cornerRadius = corner
                )
            }
            return@Canvas
        }

        val count = segments.size
        val gap = if (count > 16) 1.5.dp.toPx() else 2.5.dp.toPx()
        val cellWidth = ((w - gap * (count - 1)) / count).coerceAtLeast(2f)

        segments.forEachIndexed { idx, seg ->
            val x = idx * (cellWidth + gap)
            drawRoundRect(
                color = Color(0xFF232E42),
                topLeft = Offset(x, 0f),
                size = Size(cellWidth, h),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
            val fillFrac = seg.progressFraction
            if (fillFrac > 0.01f) {
                val color = when (seg.networkSource) {
                    NetworkSource.WIFI -> NeonCyan
                    NetworkSource.MOBILE -> NeonEmerald
                    NetworkSource.DEFAULT -> ElectricVioletSoft
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, 0f),
                    size = Size(cellWidth * fillFrac, h),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun FileTypeBadge(fileName: String, mimeType: String, accent: Color) {
    val ext = fileName.substringAfterLast('.', "").lowercase()
    val icon = when {
        mimeType.startsWith("video/") || ext in listOf("mp4", "mkv", "webm", "mov", "avi") -> Icons.Rounded.VideoFile
        mimeType.startsWith("audio/") || ext in listOf("mp3", "flac", "wav", "m4a", "ogg") -> Icons.Rounded.AudioFile
        ext == "apk" -> Icons.Rounded.Android
        ext in listOf("zip", "rar", "7z", "tar", "gz") -> Icons.Rounded.FolderZip
        ext in listOf("pdf", "doc", "docx", "txt", "csv") -> Icons.Rounded.Description
        else -> Icons.Rounded.InsertDriveFile
    }
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
    }
}
