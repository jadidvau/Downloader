package com.example.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Filter1
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.R
import com.example.data.DownloadCategory
import com.example.data.DownloadEntity
import com.example.data.DownloadMode
import com.example.data.DownloadStatus
import com.example.data.LifetimeDataUsage
import com.example.network.SpeedHistory
import com.example.ui.components.ActiveDownloadCard
import com.example.ui.components.CompletedDownloadCard
import com.example.ui.components.NetworkInterfaceCard
import com.example.ui.components.QualityPickerSheet
import com.example.ui.components.QuantumSettingsSheet
import com.example.ui.components.QuantumSpeedGauge
import com.example.ui.components.RefreshLinkDialog
import com.example.ui.components.UpdateDialog
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumBorderGlow
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumObsidianDeep
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumSurfaceElevated
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import com.example.ui.stream.StreamColors
import com.example.ui.stream.StreamViewModel
import com.example.updater.UpdateUiState

@Composable
fun QuantumDashboardScreen(
    viewModel: QuantumViewModel,
    isInPipMode: Boolean = false
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val pendingBrowserUrl by viewModel.pendingBrowserUrl.collectAsStateWithLifecycle()
    val showDeveloperInfo by viewModel.showDeveloperInfo.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val lifetimeUsage by viewModel.lifetimeDataUsage.collectAsStateWithLifecycle()
    val speedHistory by viewModel.speedHistory.collectAsStateWithLifecycle()
    val schedulerStatusMessage by viewModel.schedulerStatusMessage.collectAsStateWithLifecycle()
    val qualityPickerState by viewModel.qualityPickerState.collectAsStateWithLifecycle()
    val videoEngineInitState by viewModel.videoEngineInitState.collectAsStateWithLifecycle()
    val isUpdatingVideoEngine by viewModel.isUpdatingVideoEngine.collectAsStateWithLifecycle()
    val videoEngineStatusMessage by viewModel.videoEngineStatusMessage.collectAsStateWithLifecycle()
    val clipboardSuggestion by viewModel.clipboardSuggestion.collectAsStateWithLifecycle()
    val refreshLinkTarget by viewModel.refreshLinkTarget.collectAsStateWithLifecycle()
    val activeMediaState by viewModel.activeMediaState.collectAsStateWithLifecycle()
    val streamViewModel: StreamViewModel = viewModel()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Lazily mount WebView once the user visits Browser tab and keep it alive across tab switches
    var browserEverOpened by remember { mutableStateOf(false) }
    var streamEverOpened by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab, pendingBrowserUrl) {
        if (selectedTab == AppTab.BROWSER || !pendingBrowserUrl.isNullOrBlank()) {
            browserEverOpened = true
        }
        if (selectedTab == AppTab.STREAM) {
            streamEverOpened = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(streamViewModel) {
        streamViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Fullscreen / PiP built-in Media3 player overlay (handles both local downloads & Stream Hub)
    if (activeMediaState != null) {
        val currentMedia = activeMediaState!!
        val streamReq = currentMedia.streamRequest
        QuantumPlayerScreen(
            item = currentMedia.item,
            mediaUri = currentMedia.uri,
            isInPipMode = isInPipMode,
            onOpenExternally = viewModel::openMediaExternally,
            onClose = viewModel::closePlayer,
            initialPositionMs = streamReq?.initialPositionMs ?: 0L,
            streamMimeTypeHint = streamReq?.streamType?.mimeType,
            streamHeaders = streamReq?.headers.orEmpty(),
            onSaveWatchProgress = if (streamReq != null) {
                { pos, dur ->
                    streamViewModel.saveWatchProgress(
                        item = streamReq.item,
                        resolvedUrl = streamReq.resolvedUrl,
                        positionMs = pos,
                        durationMs = dur
                    )
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxSize()
        )
        return
    }

    val hasUpdateBadge = updateState is UpdateUiState.Available ||
        updateState is UpdateUiState.ReadyToInstall ||
        updateState is UpdateUiState.PermissionRequired

    Scaffold(
        containerColor = if (selectedTab == AppTab.STREAM) StreamColors.Canvas else QuantumObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = QuantumSurfaceElevated,
                    contentColor = QuantumTextPrimary,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .border(1.dp, QuantumBorderGlow, RoundedCornerShape(12.dp))
                )
            }
        },
        bottomBar = {
            if (!showDeveloperInfo) {
                QuantumBottomNavBar(
                    selectedTab = selectedTab,
                    activeDownloadCount = state.runningDownloadsCount,
                    onSelectTab = viewModel::selectTab
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Downloads Tab Pane
            val downloadsVisible = selectedTab == AppTab.DOWNLOADS
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (downloadsVisible) 1f else 0f)
                    .alpha(if (downloadsVisible) 1f else 0f)
                    .drawBehind {
                        drawRect(color = QuantumObsidian)
                        // Whisper-soft top zenith tint for subtle OLED depth without rainbow glow
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(ElectricViolet.copy(alpha = 0.06f), Color.Transparent),
                                center = Offset(size.width * 0.5f, 0f),
                                radius = size.width * 0.9f
                            ),
                            radius = size.width * 0.9f,
                            center = Offset(size.width * 0.5f, 0f)
                        )
                    }
            ) {
                val isWide = maxWidth >= 700.dp

                val onPasteClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim()
                    if (!pasted.isNullOrBlank()) {
                        viewModel.onUrlChanged(pasted)
                    }
                }
                val onStartClick = {
                    keyboard?.hide()
                    viewModel.startDownloadFromInput()
                }

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                QuantumTopBar(
                                    hasUpdateBadge = hasUpdateBadge,
                                    onAboutClick = { viewModel.setDeveloperInfoVisible(true) },
                                    onUpdateClick = viewModel::checkForUpdatesManually,
                                    onSettingsClick = { viewModel.setSettingsVisible(true) }
                                )
                            }
                            item {
                                TelemetrySection(
                                    state = state,
                                    lifetimeUsage = lifetimeUsage,
                                    speedHistory = speedHistory,
                                    schedulerStatusMessage = schedulerStatusMessage,
                                    onWifiToggle = viewModel::setWifiEnabled,
                                    onMobileToggle = viewModel::setMobileEnabled,
                                    onDownloadModeChange = viewModel::setDownloadMode
                                )
                            }
                            item {
                                UrlInputCard(
                                    url = state.urlInput,
                                    onUrlChange = viewModel::onUrlChanged,
                                    onPaste = onPasteClick,
                                    onClear = { viewModel.onUrlChanged("") },
                                    onStart = onStartClick
                                )
                            }
                        }

                        DownloadsListPane(
                            state = state,
                            viewModel = viewModel,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            QuantumTopBar(
                                hasUpdateBadge = hasUpdateBadge,
                                onAboutClick = { viewModel.setDeveloperInfoVisible(true) },
                                onUpdateClick = viewModel::checkForUpdatesManually,
                                onSettingsClick = { viewModel.setSettingsVisible(true) }
                            )
                        }
                        item {
                            TelemetrySection(
                                state = state,
                                lifetimeUsage = lifetimeUsage,
                                speedHistory = speedHistory,
                                schedulerStatusMessage = schedulerStatusMessage,
                                onWifiToggle = viewModel::setWifiEnabled,
                                onMobileToggle = viewModel::setMobileEnabled,
                                onDownloadModeChange = viewModel::setDownloadMode
                            )
                        }
                        item {
                            UrlInputCard(
                                url = state.urlInput,
                                onUrlChange = viewModel::onUrlChanged,
                                onPaste = onPasteClick,
                                onClear = { viewModel.onUrlChanged("") },
                                onStart = onStartClick
                            )
                        }
                        item {
                            FilterTabBar(
                                selected = state.selectedFilter,
                                allCount = state.downloads.size,
                                activeCount = state.activeDownloads.size,
                                doneCount = state.completedDownloads.size,
                                onSelect = viewModel::onFilterSelected
                            )
                        }
                        if (state.selectedFilter == DownloadFilter.COMPLETED) {
                            item {
                                CategoryFilterChipsRow(
                                    selected = state.selectedCategory,
                                    completedItems = state.completedDownloads,
                                    onSelect = viewModel::onCategorySelected
                                )
                            }
                        }

                        val listItems = state.filteredDownloads
                        if (listItems.isEmpty()) {
                            item {
                                EmptyDownloadsState(filter = state.selectedFilter)
                            }
                        } else {
                            items(
                                items = listItems,
                                key = { it.id }
                            ) { item ->
                                DownloadRowItem(item = item, state = state, viewModel = viewModel)
                            }
                        }

                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }
            }

            // Netflix-Inspired Quantum Stream Hub Tab
            if (streamEverOpened) {
                val streamVisible = selectedTab == AppTab.STREAM
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (streamVisible) 1f else 0f)
                        .alpha(if (streamVisible) 1f else 0f)
                ) {
                    QuantumStreamScreen(
                        streamViewModel = streamViewModel,
                        downloadsCount = state.downloads.size,
                        onOpenDownloads = { viewModel.selectTab(AppTab.DOWNLOADS) },
                        onCheckForUpdates = viewModel::checkForUpdatesManually,
                        onSearchInBrowser = { query ->
                            val encoded = android.net.Uri.encode("$query stream")
                            viewModel.openInBrowser("https://www.google.com/search?q=$encoded")
                        },
                        onPlayStream = { item, url, type, resumePos, headers ->
                            viewModel.openStreamPlayer(item, url, type, resumePos, headers)
                        },
                        onDownloadOffline = { item, url ->
                            viewModel.downloadStreamOffline(item, url)
                        },
                        onShareStream = { item, url ->
                            viewModel.shareStreamLink(item, url)
                        },
                        onOpenSettings = { viewModel.setSettingsVisible(true) },
                        onShowMessage = { msg ->
                            snackbarHostState.currentSnackbarData?.dismiss()
                            viewModel.onStreamInfoHint(msg)
                        }
                    )
                }
            }

            // Built-in Google-Powered Quantum Browser Tab (kept alive in memory across switches)
            if (browserEverOpened) {
                val browserVisible = selectedTab == AppTab.BROWSER
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (browserVisible) 1f else 0f)
                        .alpha(if (browserVisible) 1f else 0f)
                ) {
                    QuantumBrowserScreen(
                        isActiveTab = browserVisible,
                        pendingUrl = pendingBrowserUrl,
                        onPendingUrlConsumed = viewModel::consumePendingBrowserUrl,
                        onInterceptDownload = viewModel::onBrowserInterceptDownload,
                        onGrabVideo = viewModel::resolveVideoUrl,
                        onExitBrowser = { viewModel.selectTab(AppTab.DOWNLOADS) }
                    )
                }
            }
            // About Developer Full-Screen View
            if (showDeveloperInfo) {
                DeveloperInfoScreen(
                    updateState = updateState,
                    onBack = { viewModel.setDeveloperInfoVisible(false) },
                    onOpenLink = viewModel::openProfileLink,
                    onCheckForUpdates = viewModel::checkForUpdatesManually,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                )
            }
            // Floating Clipboard Auto-Detect Banner
            androidx.compose.animation.AnimatedVisibility(
                visible = clipboardSuggestion != null && !showDeveloperInfo && selectedTab == AppTab.DOWNLOADS,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .zIndex(3f)
            ) {
                clipboardSuggestion?.let { suggestion ->
                    ClipboardDetectBanner(
                        domain = suggestion.domain,
                        onDownload = viewModel::downloadClipboardSuggestion,
                        onDismiss = viewModel::dismissClipboardSuggestion
                    )
                }
            }
        }
    }

    if (refreshLinkTarget != null) {
        RefreshLinkDialog(
            target = refreshLinkTarget!!,
            onSubmit = viewModel::submitRefreshedLink,
            onOpenInBrowser = viewModel::openRefreshInBrowser,
            onDismiss = viewModel::dismissRefreshLinkDialog
        )
    }

    if (state.showSettings) {
        QuantumSettingsSheet(
            settings = state.settings,
            lifetimeUsage = lifetimeUsage,
            videoEngineInitState = videoEngineInitState,
            isUpdatingVideoEngine = isUpdatingVideoEngine,
            videoEngineStatusMessage = videoEngineStatusMessage,
            schedulerStatusMessage = schedulerStatusMessage,
            updateState = updateState,
            onWifiToggle = viewModel::setWifiEnabled,
            onMobileToggle = viewModel::setMobileEnabled,
            onMaxThreadsChange = viewModel::setMaxThreads,
            onDownloadModeChange = viewModel::setDownloadMode,
            onAutoCheckToggle = viewModel::setAutoCheckUpdates,
            onSchedulerToggle = viewModel::setSchedulerEnabled,
            onScheduleStartChange = viewModel::setScheduleStartTime,
            onScheduleEndChange = viewModel::setScheduleEndTime,
            onWifiOnlyScheduledToggle = viewModel::setWifiOnlyScheduled,
            onLowBatteryGuardToggle = viewModel::setLowBatteryGuardEnabled,
            onCheckForUpdates = viewModel::checkForUpdatesManually,
            onUpdateVideoEngine = viewModel::updateVideoEngine,
            onOpenDeveloperInfo = {
                viewModel.setSettingsVisible(false)
                viewModel.setDeveloperInfoVisible(true)
            },
            onDismiss = { viewModel.setSettingsVisible(false) }
        )
    }

    QualityPickerSheet(
        state = qualityPickerState,
        onSelectQuality = viewModel::startVideoQualityDownload,
        onSelectPlaylist = viewModel::startPlaylistDownload,
        onOpenInBrowser = { url ->
            viewModel.openInBrowser(url, "Opened in Quantum Browser")
        },
        onDismiss = viewModel::dismissQualityPicker
    )

    UpdateDialog(
        state = updateState,
        onUpdateNow = viewModel::downloadAndInstallUpdate,
        onGrantPermission = viewModel::openInstallPermissionSettings,
        onInstallNow = viewModel::launchInstaller,
        onDismiss = viewModel::dismissUpdateDialog
    )
}

@Composable
private fun QuantumBottomNavBar(
    selectedTab: AppTab,
    activeDownloadCount: Int,
    onSelectTab: (AppTab) -> Unit
) {
    val isStreamActive = selectedTab == AppTab.STREAM
    val barBg = if (isStreamActive) StreamColors.Canvas else QuantumObsidian
    val dividerColor = if (isStreamActive) StreamColors.HairlineBorder else QuantumBorder
    val activeIndicator = if (isStreamActive) StreamColors.Crimson.copy(alpha = 0.22f) else ElectricViolet.copy(alpha = 0.24f)
    val inactiveTint = if (isStreamActive) StreamColors.TextSecondary else QuantumTextMuted

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(dividerColor)
        )
        NavigationBar(
            containerColor = barBg,
            contentColor = QuantumTextPrimary,
            tonalElevation = 0.dp
        ) {
            NavigationBarItem(
                selected = selectedTab == AppTab.DOWNLOADS,
                onClick = { onSelectTab(AppTab.DOWNLOADS) },
                icon = {
                    if (activeDownloadCount > 0) {
                        BadgedBox(
                            badge = {
                                Badge(
                                    containerColor = if (isStreamActive) StreamColors.Crimson else ElectricViolet,
                                    contentColor = QuantumTextPrimary
                                ) {
                                    Text(
                                        text = activeDownloadCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.nav_downloads)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.nav_downloads)
                        )
                    }
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_downloads),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = QuantumTextPrimary,
                    selectedTextColor = QuantumTextPrimary,
                    indicatorColor = activeIndicator,
                    unselectedIconColor = inactiveTint,
                    unselectedTextColor = inactiveTint
                ),
                modifier = Modifier.testTag("nav_tab_downloads")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.STREAM,
                onClick = { onSelectTab(AppTab.STREAM) },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = stringResource(R.string.nav_stream)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_stream),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = QuantumTextPrimary,
                    selectedTextColor = QuantumTextPrimary,
                    indicatorColor = activeIndicator,
                    unselectedIconColor = inactiveTint,
                    unselectedTextColor = inactiveTint
                ),
                modifier = Modifier.testTag("nav_tab_stream")
            )

            NavigationBarItem(
                selected = selectedTab == AppTab.BROWSER,
                onClick = { onSelectTab(AppTab.BROWSER) },
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = stringResource(R.string.nav_browser)
                    )
                },
                label = {
                    Text(
                        text = stringResource(R.string.nav_browser),
                        style = MaterialTheme.typography.labelMedium
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = QuantumTextPrimary,
                    selectedTextColor = QuantumTextPrimary,
                    indicatorColor = activeIndicator,
                    unselectedIconColor = inactiveTint,
                    unselectedTextColor = inactiveTint
                ),
                modifier = Modifier.testTag("nav_tab_browser")
            )
        }
    }
}

@Composable
private fun DownloadsListPane(
    state: DashboardUiState,
    viewModel: QuantumViewModel,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FilterTabBar(
                selected = state.selectedFilter,
                allCount = state.downloads.size,
                activeCount = state.activeDownloads.size,
                doneCount = state.completedDownloads.size,
                onSelect = viewModel::onFilterSelected
            )
        }
        if (state.selectedFilter == DownloadFilter.COMPLETED) {
            item {
                CategoryFilterChipsRow(
                    selected = state.selectedCategory,
                    completedItems = state.completedDownloads,
                    onSelect = viewModel::onCategorySelected
                )
            }
        }
        val listItems = state.filteredDownloads
        if (listItems.isEmpty()) {
            item { EmptyDownloadsState(filter = state.selectedFilter) }
        } else {
            items(items = listItems, key = { it.id }) { item ->
                DownloadRowItem(item = item, state = state, viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun DownloadRowItem(
    item: DownloadEntity,
    state: DashboardUiState,
    viewModel: QuantumViewModel
) {
    if (item.downloadStatus == DownloadStatus.COMPLETED) {
        CompletedDownloadCard(
            item = item,
            onOpen = { viewModel.openDownloadedFile(item) },
            onShare = { viewModel.shareDownloadedFile(item) },
            onDelete = { viewModel.deleteDownload(item.id) }
        )
    } else {
        ActiveDownloadCard(
            item = item,
            segments = state.segmentsByDownload[item.id].orEmpty(),
            onPause = { viewModel.pauseDownload(item.id) },
            onResume = { viewModel.resumeDownload(item.id) },
            onRefreshLink = { viewModel.openRefreshLinkDialog(item) },
            onCancel = { viewModel.cancelDownload(item.id) },
            onDelete = { viewModel.deleteDownload(item.id) }
        )
    }
}

@Composable
private fun QuantumTopBar(
    hasUpdateBadge: Boolean,
    onAboutClick: () -> Unit,
    onUpdateClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(QuantumSurfaceElevated)
                    .border(1.dp, QuantumBorderGlow, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Quantum",
                    style = MaterialTheme.typography.titleLarge.copy(
                        letterSpacing = (-0.2).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = QuantumTextPrimary
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME} • Multi-thread",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.2.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = QuantumTextMuted
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onAboutClick,
                modifier = Modifier.testTag("top_about_developer_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = stringResource(R.string.cd_about_developer),
                    tint = QuantumTextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(
                    onClick = onUpdateClick,
                    modifier = Modifier.testTag("top_check_updates_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = stringResource(R.string.cd_check_updates),
                        tint = if (hasUpdateBadge) NeonEmerald else QuantumTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (hasUpdateBadge) {
                    Box(
                        modifier = Modifier
                            .padding(top = 10.dp, end = 10.dp)
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(NeonEmerald)
                    )
                }
            }
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier.testTag("top_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.cd_open_settings),
                    tint = QuantumTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun TelemetrySection(
    state: DashboardUiState,
    lifetimeUsage: LifetimeDataUsage,
    speedHistory: SpeedHistory,
    schedulerStatusMessage: String?,
    onWifiToggle: (Boolean) -> Unit,
    onMobileToggle: (Boolean) -> Unit,
    onDownloadModeChange: (DownloadMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuantumSpeedGauge(
            totalSpeedBps = state.telemetry.totalSpeedBytesPerSec,
            wifiSpeedBps = state.telemetry.wifiSpeedBytesPerSec,
            mobileSpeedBps = state.telemetry.mobileSpeedBytesPerSec,
            peakSpeedBps = state.telemetry.peakSpeedBytesPerSec,
            activeThreads = state.activeThreads,
            maxThreads = state.settings.maxThreads,
            isAggregating = state.telemetry.isAggregating,
            speedHistory = speedHistory
        )

        if (!schedulerStatusMessage.isNullOrBlank() && schedulerStatusMessage.startsWith("Paused — Battery")) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFFA726).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFFFFA726).copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BatteryAlert,
                    contentDescription = null,
                    tint = Color(0xFFFFB74D),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = schedulerStatusMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = Color(0xFFFFCC80)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NetworkInterfaceCard(
                title = "Wi-Fi",
                icon = Icons.Rounded.Wifi,
                accent = NeonCyan,
                speedBps = state.telemetry.wifiSpeedBytesPerSec,
                linkMbps = state.telemetry.wifiLinkDownMbps,
                sessionBytes = state.telemetry.wifiSessionBytes,
                available = state.telemetry.wifiAvailable,
                enabled = state.settings.wifiEnabled,
                onToggle = onWifiToggle,
                testTag = "wifi_toggle_switch",
                toggleContentDescription = stringResource(R.string.cd_wifi_toggle),
                modifier = Modifier.weight(1f)
            )
            NetworkInterfaceCard(
                title = "Mobile",
                icon = Icons.Rounded.SignalCellularAlt,
                accent = NeonEmerald,
                speedBps = state.telemetry.mobileSpeedBytesPerSec,
                linkMbps = state.telemetry.mobileLinkDownMbps,
                sessionBytes = state.telemetry.mobileSessionBytes,
                available = state.telemetry.mobileAvailable,
                enabled = state.settings.mobileEnabled,
                onToggle = onMobileToggle,
                testTag = "mobile_toggle_switch",
                toggleContentDescription = stringResource(R.string.cd_mobile_toggle),
                modifier = Modifier.weight(1f)
            )
        }

        // Glowing Real-Time Lifetime Data Counter (MB -> GB -> TB)
        LifetimeDataCounterPill(usage = lifetimeUsage)

        // Compact 2-Mode Engine Toggle (Turbo Parallel vs Full-Speed Focus Queue)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(QuantumSurface)
                .border(1.dp, QuantumBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val isTurbo = state.settings.downloadMode == DownloadMode.TURBO_PARALLEL
            DownloadModePill(
                icon = Icons.Rounded.Bolt,
                label = "Turbo Parallel",
                accent = ElectricVioletSoft,
                selected = isTurbo,
                onClick = { onDownloadModeChange(DownloadMode.TURBO_PARALLEL) },
                testTag = "dashboard_mode_turbo",
                modifier = Modifier.weight(1f)
            )
            DownloadModePill(
                icon = Icons.Rounded.Filter1,
                label = "Focus Queue",
                accent = ElectricVioletSoft,
                selected = !isTurbo,
                onClick = { onDownloadModeChange(DownloadMode.FOCUS_QUEUE) },
                testTag = "dashboard_mode_focus",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LifetimeDataCounterPill(usage: LifetimeDataUsage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumSurface)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("lifetime_data_counter_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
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
                    imageVector = Icons.Rounded.DataUsage,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.wrapContentHeight()) {
                Text(
                    text = "TOTAL DOWNLOADED",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.8.sp
                    ),
                    color = QuantumTextMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Wi-Fi ${usage.formattedWifi}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = NeonCyan,
                        maxLines = 1
                    )
                    Text(
                        text = "Mobile ${usage.formattedMobile}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = NeonEmerald,
                        maxLines = 1
                    )
                }
            }
        }
        Text(
            text = usage.formattedTotal,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontFeatureSettings = "tnum"
            ),
            color = QuantumTextPrimary,
            maxLines = 1,
            modifier = Modifier.testTag("lifetime_data_total_value")
        )
    }
}

@Composable
private fun DownloadModePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) QuantumSurfaceElevated else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) QuantumBorderGlow else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) accent else QuantumTextMuted,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp),
            color = if (selected) QuantumTextPrimary else QuantumTextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun UrlInputCard(
    url: String,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onStart: () -> Unit
) {
    val detectedBatchCount = remember(url) {
        DownloadCategory.extractHttpUrls(url).size
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumSurface)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            placeholder = {
                Text(
                    text = "Paste URL, multiple lines, or search...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QuantumTextMuted
                )
            },
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go
            ),
            keyboardActions = KeyboardActions(onGo = { onStart() }),
            trailingIcon = {
                if (url.isNotEmpty()) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier.testTag("clear_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_clear_url),
                            tint = QuantumTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onPaste,
                        modifier = Modifier.testTag("paste_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = stringResource(R.string.cd_paste_url),
                            tint = ElectricVioletSoft,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = QuantumSurfaceElevated,
                unfocusedContainerColor = QuantumObsidianDeep,
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = QuantumBorder,
                focusedTextColor = QuantumTextPrimary,
                unfocusedTextColor = QuantumTextPrimary,
                cursorColor = ElectricVioletSoft
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("url_input_field")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Button(
            onClick = onStart,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricViolet,
                contentColor = QuantumTextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("start_download_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = stringResource(R.string.cd_start_download),
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (detectedBatchCount > 1) {
                    "Queue All ($detectedBatchCount links)"
                } else {
                    "Quantum Download"
                },
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}

@Composable
private fun CategoryFilterChipsRow(
    selected: DownloadCategory,
    completedItems: List<DownloadEntity>,
    onSelect: (DownloadCategory) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DownloadCategory.filterChips.forEach { category ->
            val count = if (category == DownloadCategory.ALL) {
                completedItems.size
            } else {
                completedItems.count { DownloadCategory.classifyFile(it.fileName, it.mimeType) == category }
            }
            val isSelected = selected == category
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (isSelected) ElectricViolet.copy(alpha = 0.2f) else QuantumSurface
                    )
                    .border(
                        1.dp,
                        if (isSelected) ElectricViolet.copy(alpha = 0.55f) else QuantumBorder,
                        RoundedCornerShape(999.dp)
                    )
                    .clickable { onSelect(category) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("category_chip_${category.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (count > 0) "${category.label} ($count)" else category.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (isSelected) ElectricVioletSoft else QuantumTextSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ClipboardDetectBanner(
    domain: String,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(QuantumSurfaceElevated)
            .border(1.dp, QuantumBorderGlow, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("clipboard_detect_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ElectricViolet.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = "Link detected",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp
                    ),
                    color = ElectricVioletSoft
                )
                Text(
                    text = domain,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.5.sp),
                    color = QuantumTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Button(
                onClick = onDownload,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = QuantumTextPrimary
                ),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("clipboard_download_button")
            ) {
                Text(
                    text = "Download",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("clipboard_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clipboard_dismiss),
                    tint = QuantumTextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun FilterTabBar(
    selected: DownloadFilter,
    allCount: Int,
    activeCount: Int,
    doneCount: Int,
    onSelect: (DownloadFilter) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(QuantumSurface)
            .border(1.dp, QuantumBorder, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        DownloadFilter.entries.forEach { filter ->
            val count = when (filter) {
                DownloadFilter.ALL -> allCount
                DownloadFilter.ACTIVE -> activeCount
                DownloadFilter.COMPLETED -> doneCount
            }
            val isSelected = selected == filter
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (isSelected) QuantumSurfaceElevated else Color.Transparent
                    )
                    .border(
                        width = if (isSelected) 1.dp else 0.dp,
                        color = if (isSelected) QuantumBorderGlow else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelect(filter) }
                    .testTag("filter_tab_${filter.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${filter.label} ($count)",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (isSelected) QuantumTextPrimary else QuantumTextMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun EmptyDownloadsState(filter: DownloadFilter) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(QuantumSurface)
            .border(1.dp, QuantumBorder, RoundedCornerShape(18.dp))
            .padding(vertical = 36.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(ElectricViolet.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Inbox,
                contentDescription = null,
                tint = ElectricVioletSoft,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = when (filter) {
                DownloadFilter.ALL -> "No Downloads Yet"
                DownloadFilter.ACTIVE -> "No Active Downloads"
                DownloadFilter.COMPLETED -> "No Completed Files"
            },
            style = MaterialTheme.typography.titleMedium,
            color = QuantumTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Paste a direct link above or switch to the Browser tab to search Google and intercept downloads automatically.",
            style = MaterialTheme.typography.bodyMedium,
            color = QuantumTextMuted
        )
    }
}
