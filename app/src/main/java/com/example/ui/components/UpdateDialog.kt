package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.data.FormatUtils
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumAmber
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumCoral
import com.example.ui.theme.QuantumObsidianDeep
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import com.example.updater.ReleaseInfo
import com.example.updater.UpdateUiState

@Composable
fun UpdateDialog(
    state: UpdateUiState,
    onUpdateNow: (ReleaseInfo) -> Unit,
    onGrantPermission: () -> Unit,
    onInstallNow: () -> Unit,
    onDismiss: () -> Unit
) {
    if (state is UpdateUiState.Idle || state is UpdateUiState.Checking) return

    Dialog(
        onDismissRequest = {
            if (state !is UpdateUiState.Downloading) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = state !is UpdateUiState.Downloading,
            dismissOnClickOutside = state !is UpdateUiState.Downloading,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF171D2B), QuantumSurface)
                    )
                )
                .border(
                    1.dp,
                    when (state) {
                        is UpdateUiState.Available,
                        is UpdateUiState.Downloading,
                        is UpdateUiState.ReadyToInstall -> ElectricViolet.copy(alpha = 0.65f)
                        is UpdateUiState.PermissionRequired -> QuantumAmber.copy(alpha = 0.65f)
                        is UpdateUiState.Error -> QuantumCoral.copy(alpha = 0.65f)
                        is UpdateUiState.UpToDate -> NeonEmerald.copy(alpha = 0.5f)
                        else -> QuantumBorder
                    },
                    RoundedCornerShape(26.dp)
                )
                .padding(22.dp)
                .testTag("update_dialog")
        ) {
            when (state) {
                is UpdateUiState.Available -> AvailableContent(
                    release = state.release,
                    onUpdateNow = { onUpdateNow(state.release) },
                    onDismiss = onDismiss
                )
                is UpdateUiState.Downloading -> DownloadingContent(state = state)
                is UpdateUiState.PermissionRequired -> PermissionContent(
                    release = state.release,
                    onGrantPermission = onGrantPermission,
                    onDismiss = onDismiss
                )
                is UpdateUiState.ReadyToInstall -> ReadyContent(
                    release = state.release,
                    onInstallNow = onInstallNow,
                    onDismiss = onDismiss
                )
                is UpdateUiState.UpToDate -> InfoContent(
                    icon = Icons.Rounded.CheckCircle,
                    accent = NeonEmerald,
                    title = "You're Up to Date",
                    message = "Quantum Downloader v${state.currentVersion} is the latest GitHub Release.",
                    onDismiss = onDismiss
                )
                is UpdateUiState.NotConfigured -> InfoContent(
                    icon = Icons.Rounded.Info,
                    accent = NeonCyan,
                    title = "GitHub Auto-Updater Ready",
                    message = state.message,
                    onDismiss = onDismiss
                )
                is UpdateUiState.Error -> ErrorContent(
                    state = state,
                    onRetry = { state.release?.let(onUpdateNow) },
                    onDismiss = onDismiss
                )
                else -> Unit
            }
        }
    }
}

@Composable
private fun AvailableContent(
    release: ReleaseInfo,
    onUpdateNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ElectricViolet.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = ElectricVioletSoft,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Update Available",
                        style = MaterialTheme.typography.headlineSmall,
                        color = QuantumTextPrimary
                    )
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} → v${release.versionName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("update_dialog_close")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_close_dialog),
                    tint = QuantumTextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetaChip(label = release.tagName, color = ElectricVioletSoft)
            if (release.apkSizeBytes > 0L) {
                MetaChip(label = FormatUtils.formatBytes(release.apkSizeBytes), color = NeonEmerald)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "RELEASE NOTES",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                letterSpacing = 1.sp
            ),
            color = QuantumTextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp, max = 180.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(QuantumObsidianDeep)
                .border(1.dp, QuantumBorder, RoundedCornerShape(14.dp))
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            Text(
                text = release.releaseNotes,
                style = MaterialTheme.typography.bodyMedium,
                color = QuantumTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("update_later_button")
            ) {
                Text("Later", color = QuantumTextSecondary)
            }
            Button(
                onClick = onUpdateNow,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = QuantumTextPrimary
                ),
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("update_now_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Update Now", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DownloadingContent(state: UpdateUiState.Downloading) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Downloading Update",
            style = MaterialTheme.typography.headlineSmall,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = state.release.apkFileName,
            style = MaterialTheme.typography.labelMedium,
            color = NeonCyan
        )
        Spacer(modifier = Modifier.height(18.dp))

        LinearProgressIndicator(
            progress = { state.progress },
            color = ElectricViolet,
            trackColor = Color(0xFF1F2839),
            strokeCap = StrokeCap.Round,
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (state.totalBytes > 0L) {
                    "${FormatUtils.formatBytes(state.downloadedBytes)} / ${FormatUtils.formatBytes(state.totalBytes)}"
                } else {
                    FormatUtils.formatBytes(state.downloadedBytes)
                },
                style = MaterialTheme.typography.labelMedium,
                color = QuantumTextSecondary
            )
            Text(
                text = "${(state.progress * 100).toInt()}% • ${FormatUtils.formatSpeedLabel(state.speedBytesPerSec)}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = ElectricVioletSoft
            )
        }
    }
}

@Composable
private fun PermissionContent(
    release: ReleaseInfo,
    onGrantPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(QuantumAmber.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = QuantumAmber,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Allow App Installs",
                style = MaterialTheme.typography.headlineSmall,
                color = QuantumTextPrimary
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "v${release.versionName} is downloaded and ready. Enable \"Install unknown apps\" for Quantum Downloader so Android can apply the update in-place without losing your downloads.",
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Cancel", color = QuantumTextSecondary)
            }
            Button(
                onClick = onGrantPermission,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = QuantumAmber,
                    contentColor = QuantumObsidianDeep
                ),
                modifier = Modifier
                    .weight(1.3f)
                    .height(48.dp)
                    .testTag("grant_install_permission_button")
            ) {
                Text("Open Settings", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ReadyContent(
    release: ReleaseInfo,
    onInstallNow: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Ready to Install",
            style = MaterialTheme.typography.headlineSmall,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Quantum Downloader v${release.versionName} verified. Tap Install Now to upgrade seamlessly while preserving all saved files and settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Later", color = QuantumTextSecondary)
            }
            Button(
                onClick = onInstallNow,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonEmerald,
                    contentColor = QuantumObsidianDeep
                ),
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
                    .testTag("install_update_button")
            ) {
                Text("Install Now", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun InfoContent(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    message: String,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("Done")
        }
    }
}

@Composable
private fun ErrorContent(
    state: UpdateUiState.Error,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = QuantumCoral,
                modifier = Modifier.size(28.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Update Check Failed",
                style = MaterialTheme.typography.headlineSmall,
                color = QuantumTextPrimary
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = state.message,
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextSecondary
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Text("Close", color = QuantumTextSecondary)
            }
            if (state.release != null) {
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
private fun MetaChip(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}
