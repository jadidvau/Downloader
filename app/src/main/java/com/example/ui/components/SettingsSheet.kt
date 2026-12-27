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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import android.app.TimePickerDialog
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Filter1
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.DownloadMode
import com.example.data.LifetimeDataUsage
import com.example.data.QuantumPreferences
import com.example.data.QuantumSettings
import com.example.engine.VideoEngineInitState
import com.example.scheduler.DownloadScheduler
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumBorderGlow
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumSurfaceElevated
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import com.example.updater.UpdateUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantumSettingsSheet(
    settings: QuantumSettings,
    lifetimeUsage: LifetimeDataUsage,
    videoEngineInitState: VideoEngineInitState,
    isUpdatingVideoEngine: Boolean,
    videoEngineStatusMessage: String?,
    schedulerStatusMessage: String?,
    updateState: UpdateUiState,
    onWifiToggle: (Boolean) -> Unit,
    onMobileToggle: (Boolean) -> Unit,
    onMaxThreadsChange: (Int) -> Unit,
    onDownloadModeChange: (DownloadMode) -> Unit,
    onAutoCheckToggle: (Boolean) -> Unit,
    onSchedulerToggle: (Boolean) -> Unit,
    onScheduleStartChange: (Int, Int) -> Unit,
    onScheduleEndChange: (Int, Int) -> Unit,
    onWifiOnlyScheduledToggle: (Boolean) -> Unit,
    onLowBatteryGuardToggle: (Boolean) -> Unit,
    onCheckForUpdates: () -> Unit,
    onUpdateVideoEngine: () -> Unit,
    onOpenDeveloperInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current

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
            Text(
                text = "Engine & Updates",
                style = MaterialTheme.typography.headlineSmall,
                color = QuantumTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Uncapped multi-threaded transport & GitHub Releases auto-updater",
                style = MaterialTheme.typography.bodyMedium,
                color = QuantumTextSecondary
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Thread slider card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(QuantumObsidian)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = ElectricVioletSoft,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Parallel Range Threads",
                                style = MaterialTheme.typography.titleSmall,
                                color = QuantumTextPrimary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(ElectricViolet.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "${settings.maxThreads}x",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFeatureSettings = "tnum"
                                ),
                                color = ElectricVioletSoft
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Slider(
                        value = settings.maxThreads.toFloat(),
                        onValueChange = { onMaxThreadsChange(it.roundToInt()) },
                        valueRange = QuantumPreferences.MIN_THREADS.toFloat()..QuantumPreferences.MAX_THREADS.toFloat(),
                        steps = 27,
                        modifier = Modifier.testTag("max_threads_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricVioletSoft,
                            activeTrackColor = ElectricViolet,
                            inactiveTrackColor = QuantumSurfaceElevated
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("4 threads", style = MaterialTheme.typography.labelSmall, color = QuantumTextMuted)
                        Text("Zero speed cap", style = MaterialTheme.typography.labelSmall, color = NeonEmerald)
                        Text("32 threads", style = MaterialTheme.typography.labelSmall, color = QuantumTextMuted)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Download Mode Selector (Turbo Parallel vs Focus Queue)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(QuantumObsidian)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Column {
                    Text(
                        text = "DOWNLOAD MODE",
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DownloadModeOption(
                            icon = Icons.Rounded.Bolt,
                            title = "Turbo Parallel",
                            subtitle = "All active at once",
                            accent = ElectricVioletSoft,
                            selected = settings.downloadMode == DownloadMode.TURBO_PARALLEL,
                            onClick = { onDownloadModeChange(DownloadMode.TURBO_PARALLEL) },
                            testTag = "settings_mode_turbo",
                            modifier = Modifier.weight(1f)
                        )
                        DownloadModeOption(
                            icon = Icons.Rounded.Filter1,
                            title = "Focus Queue",
                            subtitle = "100% on 1 file",
                            accent = NeonEmerald,
                            selected = settings.downloadMode == DownloadMode.FOCUS_QUEUE,
                            onClick = { onDownloadModeChange(DownloadMode.FOCUS_QUEUE) },
                            testTag = "settings_mode_focus",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            SettingsSwitchRow(
                icon = Icons.Rounded.Wifi,
                accent = NeonCyan,
                title = "Wi-Fi Acceleration",
                subtitle = "Bind dedicated OkHttp socket to TRANSPORT_WIFI",
                checked = settings.wifiEnabled,
                onCheckedChange = onWifiToggle,
                testTag = "settings_wifi_switch"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow(
                icon = Icons.Rounded.SignalCellularAlt,
                accent = NeonEmerald,
                title = "Mobile Data Aggregation",
                subtitle = "Parallelize segments over TRANSPORT_CELLULAR",
                checked = settings.mobileEnabled,
                onCheckedChange = onMobileToggle,
                testTag = "settings_mobile_switch"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow(
                icon = Icons.Rounded.SystemUpdate,
                accent = ElectricVioletSoft,
                title = "Auto-Check on Launch",
                subtitle = "Check GitHub Releases automatically for new builds",
                checked = settings.autoCheckUpdates,
                onCheckedChange = onAutoCheckToggle,
                testTag = "settings_autocheck_switch"
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Night Download Scheduler + Wi-Fi Only + Low Battery Guard
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(QuantumObsidian)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightlightRound,
                            contentDescription = null,
                            tint = ElectricVioletSoft,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Night Download Scheduler",
                                style = MaterialTheme.typography.titleSmall,
                                color = QuantumTextPrimary
                            )
                            Text(
                                text = "Auto-start queued files in off-peak hours",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                                color = QuantumTextMuted
                            )
                        }
                    }
                    Switch(
                        checked = settings.schedulerEnabled,
                        onCheckedChange = onSchedulerToggle,
                        modifier = Modifier.testTag("settings_scheduler_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = QuantumObsidian,
                            checkedTrackColor = ElectricVioletSoft,
                            uncheckedThumbColor = QuantumTextMuted,
                            uncheckedTrackColor = QuantumSurfaceElevated,
                            uncheckedBorderColor = QuantumBorder
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TimeWindowChip(
                        label = "START TIME",
                        value = DownloadScheduler.formatTime12h(
                            settings.scheduleStartHour,
                            settings.scheduleStartMinute
                        ),
                        accent = NeonCyan,
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onScheduleStartChange(h, m) },
                                settings.scheduleStartHour,
                                settings.scheduleStartMinute,
                                false
                            ).show()
                        },
                        testTag = "scheduler_start_time_chip",
                        modifier = Modifier.weight(1f)
                    )
                    TimeWindowChip(
                        label = "END TIME",
                        value = DownloadScheduler.formatTime12h(
                            settings.scheduleEndHour,
                            settings.scheduleEndMinute
                        ),
                        accent = ElectricVioletSoft,
                        onClick = {
                            TimePickerDialog(
                                context,
                                { _, h, m -> onScheduleEndChange(h, m) },
                                settings.scheduleEndHour,
                                settings.scheduleEndMinute,
                                false
                            ).show()
                        },
                        testTag = "scheduler_end_time_chip",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!schedulerStatusMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = schedulerStatusMessage,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = NeonEmerald
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow(
                icon = Icons.Rounded.Wifi,
                accent = NeonCyan,
                title = "Wi-Fi Only Scheduled Runs",
                subtitle = "Defer scheduled downloads while on Mobile Data",
                checked = settings.wifiOnlyScheduled,
                onCheckedChange = onWifiOnlyScheduledToggle,
                testTag = "settings_wifi_only_switch"
            )
            Spacer(modifier = Modifier.height(8.dp))
            SettingsSwitchRow(
                icon = Icons.Rounded.BatteryAlert,
                accent = NeonEmerald,
                title = "Low Battery Guard (< 15%)",
                subtitle = "Auto-pause downloads if battery drops below 15% unplugged",
                checked = settings.lowBatteryGuardEnabled,
                onCheckedChange = onLowBatteryGuardToggle,
                testTag = "settings_battery_guard_switch"
            )

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = QuantumBorder)
            Spacer(modifier = Modifier.height(14.dp))

            // Version & Repository metadata card
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = QuantumTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelLarge,
                            color = QuantumTextPrimary
                        )
                        Text(
                            text = BuildConfig.GITHUB_REPO.ifBlank { "Repo auto-bound on GitHub Actions CI" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp
                            ),
                            color = QuantumTextMuted
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Lifetime Data Usage Breakdown Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(QuantumObsidian)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.DataUsage,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "LIFETIME DATA",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                letterSpacing = 1.sp
                            ),
                            color = QuantumTextMuted
                        )
                    }
                    Text(
                        text = lifetimeUsage.formattedTotal,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = QuantumTextPrimary,
                        modifier = Modifier.testTag("settings_lifetime_total")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Wi-Fi",
                                style = MaterialTheme.typography.labelSmall,
                                color = QuantumTextSecondary
                            )
                        }
                        Text(
                            text = lifetimeUsage.formattedWifi,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = NeonCyan
                        )
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.SignalCellularAlt,
                                contentDescription = null,
                                tint = NeonEmerald,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Mobile",
                                style = MaterialTheme.typography.labelSmall,
                                color = QuantumTextSecondary
                            )
                        }
                        Text(
                            text = lifetimeUsage.formattedMobile,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = NeonEmerald
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val isChecking = updateState is UpdateUiState.Checking
            Button(
                onClick = onCheckForUpdates,
                enabled = !isChecking,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = QuantumTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("check_for_updates_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        color = QuantumTextPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Checking GitHub Releases...")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Check for Updates", fontWeight = FontWeight.SemiBold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Subtle yt-dlp Video Engine Updater Button
            OutlinedButton(
                onClick = onUpdateVideoEngine,
                enabled = !isUpdatingVideoEngine,
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(
                    width = 1.dp,
                    color = QuantumBorderGlow
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("update_video_engine_button")
            ) {
                if (isUpdatingVideoEngine) {
                    CircularProgressIndicator(
                        color = ElectricVioletSoft,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Updating Video Engine...",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricVioletSoft
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.HighQuality,
                        contentDescription = null,
                        tint = ElectricVioletSoft,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Update Video Engine (yt-dlp)",
                        style = MaterialTheme.typography.labelLarge,
                        color = QuantumTextPrimary
                    )
                }
            }

            val engineCaption = videoEngineStatusMessage ?: when (videoEngineInitState) {
                VideoEngineInitState.Ready -> "yt-dlp + FFmpeg ready for 4K / MP3 extraction"
                VideoEngineInitState.Initializing -> "Initializing yt-dlp + FFmpeg engine..."
                is VideoEngineInitState.Unavailable -> "Engine note: ${videoEngineInitState.reason}"
                VideoEngineInitState.Idle -> null
            }
            if (!engineCaption.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = engineCaption,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = QuantumTextMuted,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // About Developer navigation row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(QuantumObsidian)
                    .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenDeveloperInfo)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .testTag("settings_about_developer_row"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, QuantumBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = QuantumTextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "About Developer",
                            style = MaterialTheme.typography.titleSmall,
                            color = QuantumTextPrimary
                        )
                        Text(
                            text = "Jadid Mollik • Research & Source Links",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                            color = QuantumTextMuted
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = QuantumTextMuted
                )
            }
        }
    }
}

@Composable
private fun DownloadModeOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.12f) else QuantumSurfaceElevated)
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.45f) else QuantumBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else QuantumTextMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
            color = if (selected) QuantumTextPrimary else QuantumTextSecondary,
            maxLines = 1
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = if (selected) accent else QuantumTextMuted,
            maxLines = 1
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumObsidian)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) accent else QuantumTextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = QuantumTextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                    color = QuantumTextMuted
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = QuantumObsidian,
                checkedTrackColor = accent,
                uncheckedThumbColor = QuantumTextMuted,
                uncheckedTrackColor = QuantumSurfaceElevated,
                uncheckedBorderColor = QuantumBorder
            )
        )
    }
}

@Composable
private fun TimeWindowChip(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(QuantumSurfaceElevated)
            .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag(testTag)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 8.5.sp,
                    letterSpacing = 0.7.sp
                ),
                color = QuantumTextMuted
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = QuantumTextPrimary
        )
    }
}
