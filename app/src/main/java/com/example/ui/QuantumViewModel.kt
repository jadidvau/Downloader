package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QuantumApp
import com.example.data.DownloadEntity
import com.example.data.DownloadMode
import com.example.data.DownloadStatus
import com.example.data.FormatUtils
import com.example.data.LifetimeDataUsage
import com.example.data.QuantumSettings
import com.example.data.SegmentEntity
import com.example.engine.DownloadRequestHeaders
import com.example.engine.ResolvedVideoInfo
import com.example.engine.VideoEngineInitState
import com.example.engine.VideoQualityOption
import com.example.engine.VideoResolver
import com.example.network.NetworkTelemetry
import com.example.service.DownloadService
import com.example.ui.components.QualityPickerUiState
import com.example.updater.ReleaseInfo
import com.example.updater.UpdateUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class AppTab(val label: String) {
    DOWNLOADS("Downloads"),
    BROWSER("Browser")
}

enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Done")
}

data class DashboardUiState(
    val downloads: List<DownloadEntity> = emptyList(),
    val segmentsByDownload: Map<Long, List<SegmentEntity>> = emptyMap(),
    val telemetry: NetworkTelemetry = NetworkTelemetry(),
    val settings: QuantumSettings = QuantumSettings(),
    val activeThreads: Int = 0,
    val selectedFilter: DownloadFilter = DownloadFilter.ALL,
    val urlInput: String = "",
    val showSettings: Boolean = false
) {
    val activeDownloads: List<DownloadEntity>
        get() = downloads.filter { it.downloadStatus != DownloadStatus.COMPLETED }

    val runningDownloadsCount: Int
        get() = downloads.count { it.downloadStatus.isActive }

    val completedDownloads: List<DownloadEntity>
        get() = downloads.filter { it.downloadStatus == DownloadStatus.COMPLETED }

    val filteredDownloads: List<DownloadEntity>
        get() = when (selectedFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> activeDownloads
            DownloadFilter.COMPLETED -> completedDownloads
        }
}

class QuantumViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuantumApp
    private val repository = app.repository
    private val networkManager = app.networkManager
    private val downloadEngine = app.downloadEngine
    private val videoResolver = app.videoResolver
    private val dataUsageTracker = app.dataUsageTracker
    private val preferences = app.preferences
    private val updateManager = app.updateManager

    private val _urlInput = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(DownloadFilter.ALL)
    private val _showSettings = MutableStateFlow(false)
    private val _showDeveloperInfo = MutableStateFlow(false)
    private val _selectedTab = MutableStateFlow(AppTab.DOWNLOADS)
    private val _pendingBrowserUrl = MutableStateFlow<String?>(null)
    private val _qualityPickerState = MutableStateFlow<QualityPickerUiState>(QualityPickerUiState.Hidden)
    private val _isUpdatingVideoEngine = MutableStateFlow(false)
    private val _videoEngineStatusMessage = MutableStateFlow<String?>(null)

    private var activeResolveJob: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val showDeveloperInfo: StateFlow<Boolean> = _showDeveloperInfo.asStateFlow()
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()
    val pendingBrowserUrl: StateFlow<String?> = _pendingBrowserUrl.asStateFlow()
    val updateState: StateFlow<UpdateUiState> = updateManager.state
    val lifetimeDataUsage: StateFlow<LifetimeDataUsage> = dataUsageTracker.usage
    val qualityPickerState: StateFlow<QualityPickerUiState> = _qualityPickerState.asStateFlow()
    val videoEngineInitState: StateFlow<VideoEngineInitState> = videoResolver.initState
    val isUpdatingVideoEngine: StateFlow<Boolean> = _isUpdatingVideoEngine.asStateFlow()
    val videoEngineStatusMessage: StateFlow<String?> = _videoEngineStatusMessage.asStateFlow()

    init {
        // When direct HTTP Range hits an HTML page, try yt-dlp first; fall back to Quantum Browser if no video found
        viewModelScope.launch {
            downloadEngine.browserRedirectEvents.collect { event ->
                val result = videoResolver.fetchVideoInfo(event.url)
                val info = result.getOrNull()
                if (info != null && info.qualities.isNotEmpty()) {
                    _qualityPickerState.value = QualityPickerUiState.Ready(info)
                    _events.tryEmit("Video detected on page — choose your quality")
                } else {
                    _pendingBrowserUrl.value = event.url
                    _selectedTab.value = AppTab.BROWSER
                    _events.tryEmit(event.reason)
                }
            }
        }
    }

    private val localUiFlow = combine(_urlInput, _selectedFilter, _showSettings) { url, filter, settings ->
        Triple(url, filter, settings)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.allDownloads,
        repository.allSegments,
        networkManager.telemetry,
        preferences.settings,
        downloadEngine.totalActiveThreads,
        localUiFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val downloads = values[0] as List<DownloadEntity>
        @Suppress("UNCHECKED_CAST")
        val segments = values[1] as List<SegmentEntity>
        val telemetry = values[2] as NetworkTelemetry
        val settings = values[3] as QuantumSettings
        val activeThreads = values[4] as Int
        @Suppress("UNCHECKED_CAST")
        val (url, filter, showSettings) = values[5] as Triple<String, DownloadFilter, Boolean>

        DashboardUiState(
            downloads = downloads,
            segmentsByDownload = segments.groupBy { it.downloadId },
            telemetry = telemetry,
            settings = settings,
            activeThreads = activeThreads,
            selectedFilter = filter,
            urlInput = url,
            showSettings = showSettings
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState(
            telemetry = networkManager.telemetry.value,
            settings = preferences.settings.value
        )
    )

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun openInBrowser(url: String, bannerMessage: String? = null) {
        _pendingBrowserUrl.value = url
        _selectedTab.value = AppTab.BROWSER
        if (!bannerMessage.isNullOrBlank()) {
            _events.tryEmit(bannerMessage)
        }
    }

    fun consumePendingBrowserUrl() {
        _pendingBrowserUrl.value = null
    }

    fun onUrlChanged(value: String) {
        _urlInput.value = value
    }

    fun onFilterSelected(filter: DownloadFilter) {
        _selectedFilter.value = filter
    }

    fun setSettingsVisible(visible: Boolean) {
        _showSettings.value = visible
    }

    fun setDeveloperInfoVisible(visible: Boolean) {
        _showDeveloperInfo.value = visible
    }

    fun openProfileLink(url: String, label: String) {
        if (url.isBlank()) {
            _events.tryEmit("$label URL will auto-populate when built by GitHub Actions")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure {
                // Fallback seamlessly to the built-in Quantum Browser
                _showDeveloperInfo.value = false
                openInBrowser(url, "Opening $label in Quantum Browser")
            }
    }

    fun setWifiEnabled(enabled: Boolean) {
        preferences.setWifiEnabled(enabled)
        networkManager.setWifiEnabled(enabled)
    }

    fun setMobileEnabled(enabled: Boolean) {
        preferences.setMobileEnabled(enabled)
        networkManager.setMobileEnabled(enabled)
    }

    fun setMaxThreads(threads: Int) {
        preferences.setMaxThreads(threads)
    }

    fun setDownloadMode(mode: DownloadMode) {
        preferences.setDownloadMode(mode)
        downloadEngine.onDownloadModeChanged(mode)
        val message = when (mode) {
            DownloadMode.TURBO_PARALLEL -> "Turbo Parallel enabled — all downloads run simultaneously"
            DownloadMode.FOCUS_QUEUE -> "Focus Queue enabled — 100% bandwidth on 1 file at a time"
        }
        _events.tryEmit(message)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        preferences.setAutoCheckUpdates(enabled)
    }

    fun startDownloadFromInput() {
        val raw = _urlInput.value.trim()
        if (!isValidDirectUrl(raw)) {
            // If user typed plain search terms or a domain without scheme, jump straight to Browser!
            if (raw.isNotBlank()) {
                _urlInput.value = ""
                openInBrowser(raw, "Opening in Quantum Browser")
            } else {
                _events.tryEmit("Enter a valid http:// or https:// download URL")
            }
            return
        }
        _urlInput.value = ""
        if (VideoResolver.isSupportedVideoPlatform(raw)) {
            resolveVideoUrl(raw)
            return
        }
        DownloadService.startDownload(app, raw)
        _events.tryEmit("Quantum engine started (${preferences.settings.value.maxThreads} max threads)")
    }

    fun resolveVideoUrl(url: String) {
        val trimmed = url.trim()
        if (!isValidDirectUrl(trimmed)) return
        activeResolveJob?.cancel()
        _qualityPickerState.value = QualityPickerUiState.Loading(trimmed)
        activeResolveJob = viewModelScope.launch {
            val result = videoResolver.fetchVideoInfo(trimmed)
            result.onSuccess { info ->
                _qualityPickerState.value = QualityPickerUiState.Ready(info)
            }.onFailure { err ->
                _qualityPickerState.value = QualityPickerUiState.Error(
                    url = trimmed,
                    message = err.message ?: "Unable to extract video formats from this link"
                )
            }
        }
    }

    fun startVideoQualityDownload(info: ResolvedVideoInfo, option: VideoQualityOption) {
        _qualityPickerState.value = QualityPickerUiState.Hidden
        viewModelScope.launch {
            runCatching {
                videoResolver.startVideoDownload(info, option)
            }.onSuccess {
                _selectedTab.value = AppTab.DOWNLOADS
                _selectedFilter.value = DownloadFilter.ALL
                val label = if (option.isAudioOnly) "Audio (MP3)" else option.label
                _events.tryEmit("Downloading ${info.platformName} • $label")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to start video download")
            }
        }
    }

    fun dismissQualityPicker() {
        activeResolveJob?.cancel()
        activeResolveJob = null
        _qualityPickerState.value = QualityPickerUiState.Hidden
    }

    fun updateVideoEngine() {
        if (_isUpdatingVideoEngine.value) return
        _isUpdatingVideoEngine.value = true
        _videoEngineStatusMessage.value = "Checking for latest yt-dlp release..."
        viewModelScope.launch {
            val result = videoResolver.updateVideoEngine()
            result.onSuccess { message ->
                _videoEngineStatusMessage.value = message
                _events.tryEmit(message)
            }.onFailure { err ->
                val msg = err.message ?: "Could not update video engine"
                _videoEngineStatusMessage.value = msg
                _events.tryEmit(msg)
            }
            _isUpdatingVideoEngine.value = false
        }
    }

    /**
     * Triggered by QuantumBrowserScreen's WebView DownloadListener.
     * Hands over exact URL, cookies, User-Agent, Referer, Content-Disposition, and MIME type.
     */
    fun onBrowserInterceptDownload(
        url: String,
        fileName: String,
        headers: DownloadRequestHeaders
    ) {
        DownloadService.startDownload(
            context = app,
            url = url,
            fileName = fileName,
            headers = headers
        )
        _selectedTab.value = AppTab.DOWNLOADS
        _selectedFilter.value = DownloadFilter.ALL
        _events.tryEmit("Intercepted $fileName — downloading with ${preferences.settings.value.maxThreads} max threads")
    }

    /**
     * Smart router for links arriving from Chrome / other apps via ACTION_SEND or ACTION_VIEW.
     */
    fun handleIncomingExternalLink(rawText: String, mimeType: String? = null, isViewAction: Boolean = false) {
        val extracted = Regex("https?://\\S+").find(rawText)?.value?.trimEnd('.', ',', ')') ?: rawText.trim()
        if (!isValidDirectUrl(extracted)) return

        if (VideoResolver.isSupportedVideoPlatform(extracted)) {
            _selectedTab.value = AppTab.DOWNLOADS
            resolveVideoUrl(extracted)
            return
        }

        val isDirectFile = FormatUtils.looksLikeDirectDownloadUrl(extracted, mimeType) ||
            (isViewAction && !mimeType.isNullOrBlank() && !mimeType.startsWith("text/html", ignoreCase = true))

        if (isDirectFile) {
            DownloadService.startDownload(
                context = app,
                url = extracted,
                headers = DownloadRequestHeaders(mimeType = mimeType)
            )
            _selectedTab.value = AppTab.DOWNLOADS
            _events.tryEmit("External link captured — starting Quantum download")
        } else {
            openInBrowser(
                url = extracted,
                bannerMessage = "Opened in Quantum Browser — tap Download to intercept"
            )
        }
    }

    fun pauseDownload(id: Long) {
        if (videoResolver.isActiveVideoDownload(id)) {
            videoResolver.cancelVideoDownload(id)
            return
        }
        DownloadService.pauseDownload(app, id)
    }

    fun resumeDownload(id: Long) {
        DownloadService.resumeDownload(app, id)
    }

    fun cancelDownload(id: Long) {
        if (videoResolver.cancelVideoDownload(id)) {
            _events.tryEmit("Video download cancelled")
            return
        }
        DownloadService.cancelDownload(app, id)
    }

    fun deleteDownload(id: Long) {
        videoResolver.cancelVideoDownload(id)
        downloadEngine.deleteDownload(id, removeTempFiles = true)
    }

    fun openDownloadedFile(item: DownloadEntity) {
        val uri = resolveShareableUri(item)
        if (uri == null) {
            _events.tryEmit("File not found in Downloads/")
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(intent) }
            .onFailure {
                _events.tryEmit("No app installed to open ${item.fileName}")
            }
    }

    fun shareDownloadedFile(item: DownloadEntity) {
        val uri = resolveShareableUri(item)
        if (uri == null) {
            _events.tryEmit("File not found in Downloads/")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Share ${item.fileName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(chooser) }
            .onFailure { _events.tryEmit("Unable to share file") }
    }

    fun checkForUpdatesOnLaunch() {
        if (preferences.settings.value.autoCheckUpdates) {
            viewModelScope.launch {
                updateManager.checkForUpdates(silentIfUpToDate = true)
            }
        }
    }

    fun checkForUpdatesManually() {
        viewModelScope.launch {
            updateManager.checkForUpdates(silentIfUpToDate = false)
        }
    }

    fun downloadAndInstallUpdate(release: ReleaseInfo) {
        viewModelScope.launch {
            updateManager.downloadAndInstall(release)
        }
    }

    fun openInstallPermissionSettings() {
        updateManager.openInstallPermissionSettings()
    }

    fun retryInstallIfPending() {
        updateManager.retryInstallIfPending()
    }

    fun launchInstaller() {
        updateManager.launchPackageInstaller()
    }

    fun dismissUpdateDialog() {
        updateManager.dismiss()
    }

    private fun resolveShareableUri(item: DownloadEntity): Uri? {
        if (!item.contentUri.isNullOrBlank()) {
            return runCatching { Uri.parse(item.contentUri) }.getOrNull()
        }
        val path = item.savedPath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        }.getOrNull()
    }

    private fun isValidDirectUrl(url: String): Boolean {
        if (url.isBlank()) return false
        val lower = url.lowercase()
        return (lower.startsWith("http://") || lower.startsWith("https://")) && url.length > 10
    }
}
