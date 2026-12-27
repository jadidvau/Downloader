package com.example.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QuantumApp
import com.example.data.DownloadCategory
import com.example.data.DownloadEntity
import com.example.data.DownloadMode
import com.example.data.DownloadStatus
import com.example.data.FormatUtils
import com.example.data.LifetimeDataUsage
import com.example.data.QuantumSettings
import com.example.data.SegmentEntity
import com.example.engine.DownloadRequestHeaders
import com.example.engine.PlaylistEntryItem
import com.example.engine.ResolvedVideoInfo
import com.example.engine.VideoEngineInitState
import com.example.engine.VideoQualityOption
import com.example.engine.VideoResolver
import com.example.network.NetworkTelemetry
import com.example.network.SpeedHistory
import com.example.service.DownloadService
import com.example.stream.StreamCacheProvider
import com.example.stream.StreamItem
import com.example.stream.StreamPlaybackRequest
import com.example.stream.StreamType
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
    STREAM("Stream"),
    BROWSER("Browser")
}

enum class DownloadFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Done")
}

data class ClipboardSuggestion(
    val url: String,
    val domain: String
)

data class ActiveMediaState(
    val item: DownloadEntity,
    val uri: Uri,
    val streamRequest: StreamPlaybackRequest? = null
)

data class DashboardUiState(
    val downloads: List<DownloadEntity> = emptyList(),
    val segmentsByDownload: Map<Long, List<SegmentEntity>> = emptyMap(),
    val telemetry: NetworkTelemetry = NetworkTelemetry(),
    val settings: QuantumSettings = QuantumSettings(),
    val activeThreads: Int = 0,
    val selectedFilter: DownloadFilter = DownloadFilter.ALL,
    val selectedCategory: DownloadCategory = DownloadCategory.ALL,
    val urlInput: String = "",
    val showSettings: Boolean = false
) {
    val activeDownloads: List<DownloadEntity>
        get() = downloads.filter { it.downloadStatus != DownloadStatus.COMPLETED }

    val runningDownloadsCount: Int
        get() = downloads.count { it.downloadStatus.isActive }

    val completedDownloads: List<DownloadEntity>
        get() = downloads.filter { it.downloadStatus == DownloadStatus.COMPLETED }

    val filteredCompletedDownloads: List<DownloadEntity>
        get() = if (selectedCategory == DownloadCategory.ALL) {
            completedDownloads
        } else {
            completedDownloads.filter {
                DownloadCategory.classifyFile(it.fileName, it.mimeType) == selectedCategory
            }
        }

    val filteredDownloads: List<DownloadEntity>
        get() = when (selectedFilter) {
            DownloadFilter.ALL -> downloads
            DownloadFilter.ACTIVE -> activeDownloads
            DownloadFilter.COMPLETED -> filteredCompletedDownloads
        }
}

class QuantumViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuantumApp
    private val repository = app.repository
    private val networkManager = app.networkManager
    private val downloadEngine = app.downloadEngine
    private val videoResolver = app.videoResolver
    private val dataUsageTracker = app.dataUsageTracker
    private val downloadScheduler = app.downloadScheduler
    private val preferences = app.preferences
    private val updateManager = app.updateManager

    private val _urlInput = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(DownloadFilter.ALL)
    private val _selectedCategory = MutableStateFlow(DownloadCategory.ALL)
    private val _showSettings = MutableStateFlow(false)
    private val _showDeveloperInfo = MutableStateFlow(false)
    private val _selectedTab = MutableStateFlow(AppTab.DOWNLOADS)
    private val _pendingBrowserUrl = MutableStateFlow<String?>(null)
    private val _qualityPickerState = MutableStateFlow<QualityPickerUiState>(QualityPickerUiState.Hidden)
    private val _isUpdatingVideoEngine = MutableStateFlow(false)
    private val _videoEngineStatusMessage = MutableStateFlow<String?>(null)
    private val _clipboardSuggestion = MutableStateFlow<ClipboardSuggestion?>(null)
    private val _refreshLinkTarget = MutableStateFlow<DownloadEntity?>(null)
    private val _activeMediaState = MutableStateFlow<ActiveMediaState?>(null)

    private var lastDismissedClipboardUrl: String? = null
    private var activeResolveJob: Job? = null

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val showDeveloperInfo: StateFlow<Boolean> = _showDeveloperInfo.asStateFlow()
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()
    val pendingBrowserUrl: StateFlow<String?> = _pendingBrowserUrl.asStateFlow()
    val updateState: StateFlow<UpdateUiState> = updateManager.state
    val lifetimeDataUsage: StateFlow<LifetimeDataUsage> = dataUsageTracker.usage
    val speedHistory: StateFlow<SpeedHistory> = networkManager.speedHistory
    val schedulerStatusMessage: StateFlow<String?> = downloadScheduler.statusMessage
    val qualityPickerState: StateFlow<QualityPickerUiState> = _qualityPickerState.asStateFlow()
    val videoEngineInitState: StateFlow<VideoEngineInitState> = videoResolver.initState
    val isUpdatingVideoEngine: StateFlow<Boolean> = _isUpdatingVideoEngine.asStateFlow()
    val videoEngineStatusMessage: StateFlow<String?> = _videoEngineStatusMessage.asStateFlow()
    val clipboardSuggestion: StateFlow<ClipboardSuggestion?> = _clipboardSuggestion.asStateFlow()
    val refreshLinkTarget: StateFlow<DownloadEntity?> = _refreshLinkTarget.asStateFlow()
    val activeMediaState: StateFlow<ActiveMediaState?> = _activeMediaState.asStateFlow()

    init {
        // When direct HTTP Range hits an HTML page, try yt-dlp first; fall back to Quantum Browser if no video found
        viewModelScope.launch {
            downloadEngine.browserRedirectEvents.collect { event ->
                val result = videoResolver.fetchVideoInfo(event.url)
                val info = result.getOrNull()
                if (info != null && info.qualities.isNotEmpty()) {
                    val directOption = info.qualities.firstOrNull { !it.directUrl.isNullOrBlank() }
                    if (info.autoStartDirect && directOption != null) {
                        startDirectOptionDownload(info, directOption)
                    } else {
                        _qualityPickerState.value = QualityPickerUiState.Ready(info)
                        _events.tryEmit("Video detected on page — choose your quality")
                    }
                } else {
                    _pendingBrowserUrl.value = event.url
                    _selectedTab.value = AppTab.BROWSER
                    _events.tryEmit(event.reason)
                }
            }
        }
        viewModelScope.launch {
            downloadScheduler.guardEvents.collect { message ->
                _events.tryEmit(message)
            }
        }
    }

    private data class LocalUiSlice(
        val url: String,
        val filter: DownloadFilter,
        val category: DownloadCategory,
        val showSettings: Boolean
    )

    private val localUiFlow = combine(
        _urlInput,
        _selectedFilter,
        _selectedCategory,
        _showSettings
    ) { url, filter, category, settings ->
        LocalUiSlice(url, filter, category, settings)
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
        val local = values[5] as LocalUiSlice

        DashboardUiState(
            downloads = downloads,
            segmentsByDownload = segments.groupBy { it.downloadId },
            telemetry = telemetry,
            settings = settings,
            activeThreads = activeThreads,
            selectedFilter = local.filter,
            selectedCategory = local.category,
            urlInput = local.url,
            showSettings = local.showSettings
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

    fun onCategorySelected(category: DownloadCategory) {
        _selectedCategory.value = category
    }

    fun setSettingsVisible(visible: Boolean) {
        _showSettings.value = visible
    }

    fun checkClipboardForLink() {
        runCatching {
            val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            if (!cm.hasPrimaryClip()) return
            val text = cm.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
            val url = DownloadCategory.extractHttpUrls(text).firstOrNull() ?: return
            if (url == lastDismissedClipboardUrl) return
            val domain = Uri.parse(url).host?.removePrefix("www.").orEmpty().ifBlank { "Link" }
            _clipboardSuggestion.value = ClipboardSuggestion(url = url, domain = domain)
        }
    }

    fun dismissClipboardSuggestion() {
        lastDismissedClipboardUrl = _clipboardSuggestion.value?.url
        _clipboardSuggestion.value = null
    }

    fun downloadClipboardSuggestion() {
        val suggestion = _clipboardSuggestion.value ?: return
        lastDismissedClipboardUrl = suggestion.url
        _clipboardSuggestion.value = null
        handleIncomingExternalLink(suggestion.url, isViewAction = false)
    }

    fun openRefreshLinkDialog(item: DownloadEntity) {
        _refreshLinkTarget.value = item
    }

    fun dismissRefreshLinkDialog() {
        _refreshLinkTarget.value = null
    }

    fun submitRefreshedLink(
        newUrl: String,
        cookie: String?,
        userAgent: String?,
        referer: String?
    ) {
        val target = _refreshLinkTarget.value ?: return
        _refreshLinkTarget.value = null
        viewModelScope.launch {
            downloadEngine.refreshDownloadLink(
                downloadId = target.id,
                newUrl = newUrl,
                cookie = cookie,
                userAgent = userAgent,
                referer = referer
            )
            _events.tryEmit("Link refreshed — resuming ${target.fileName} from saved progress")
        }
    }

    fun openRefreshInBrowser(url: String) {
        _refreshLinkTarget.value = null
        openInBrowser(url, "Grab the fresh download link to resume without restarting")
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

    fun setSchedulerEnabled(enabled: Boolean) {
        preferences.setSchedulerEnabled(enabled)
        downloadScheduler.syncSchedule()
    }

    fun setScheduleStartTime(hour: Int, minute: Int) {
        preferences.setScheduleStartTime(hour, minute)
        downloadScheduler.syncSchedule()
    }

    fun setScheduleEndTime(hour: Int, minute: Int) {
        preferences.setScheduleEndTime(hour, minute)
        downloadScheduler.syncSchedule()
    }

    fun setWifiOnlyScheduled(enabled: Boolean) {
        preferences.setWifiOnlyScheduled(enabled)
        downloadScheduler.syncSchedule()
    }

    fun setLowBatteryGuardEnabled(enabled: Boolean) {
        preferences.setLowBatteryGuardEnabled(enabled)
        downloadScheduler.syncSchedule()
    }

    fun startDownloadFromInput() {
        val raw = _urlInput.value.trim()
        val batchUrls = DownloadCategory.extractHttpUrls(raw)
        if (batchUrls.size > 1) {
            _urlInput.value = ""
            enqueueBatchUrls(batchUrls)
            return
        }
        val candidate = batchUrls.firstOrNull() ?: raw
        if (!isValidDirectUrl(candidate)) {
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
        if (VideoResolver.isSupportedVideoPlatform(candidate)) {
            resolveVideoUrl(candidate)
            return
        }
        DownloadService.startDownload(app, candidate)
        _events.tryEmit("Quantum engine started (${preferences.settings.value.maxThreads} max threads)")
    }

    fun enqueueBatchUrls(urls: List<String>) {
        if (urls.isEmpty()) return
        viewModelScope.launch {
            var queuedCount = 0
            urls.forEach { url ->
                if (isValidDirectUrl(url)) {
                    if (VideoResolver.isSupportedVideoPlatform(url) && urls.size == 1) {
                        resolveVideoUrl(url)
                    } else {
                        DownloadService.startDownload(app, url)
                        queuedCount++
                    }
                }
            }
            if (queuedCount > 0) {
                _events.tryEmit("Queued $queuedCount links in Quantum engine")
            }
        }
    }

    fun resolveVideoUrl(url: String) {
        val trimmed = url.trim()
        if (!isValidDirectUrl(trimmed)) return
        activeResolveJob?.cancel()
        _qualityPickerState.value = QualityPickerUiState.Loading(trimmed)
        activeResolveJob = viewModelScope.launch {
            val result = videoResolver.fetchVideoInfo(
                url = trimmed,
                onStageChanged = { stage ->
                    val current = _qualityPickerState.value
                    if (current is QualityPickerUiState.Loading && current.url == trimmed) {
                        _qualityPickerState.value = current.copy(stageMessage = stage)
                    }
                }
            )
            result.onSuccess { info ->
                val directOption = info.qualities.firstOrNull { !it.directUrl.isNullOrBlank() }
                if (info.autoStartDirect && directOption != null) {
                    startDirectOptionDownload(info, directOption)
                } else {
                    _qualityPickerState.value = QualityPickerUiState.Ready(info)
                }
            }.onFailure { err ->
                _qualityPickerState.value = QualityPickerUiState.Error(
                    url = trimmed,
                    message = err.message ?: "Unable to extract video formats from this link"
                )
            }
        }
    }

    private fun startDirectOptionDownload(info: ResolvedVideoInfo, option: VideoQualityOption) {
        val directUrl = option.directUrl?.let { VideoResolver.unescapeExtractedUrl(it) }?.takeIf { it.isNotBlank() } ?: return
        _qualityPickerState.value = QualityPickerUiState.Hidden
        val baseTitle = FormatUtils.sanitizeFileName(info.title).take(75)
            .ifBlank { "Instagram_Video" }
        val fileName = if (baseTitle.endsWith(".${option.targetExt}", ignoreCase = true)) {
            baseTitle
        } else {
            "${baseTitle}.${option.targetExt}"
        }
        DownloadService.startDownload(
            context = app,
            url = directUrl,
            fileName = fileName,
            headers = DownloadRequestHeaders(
                cookie = option.cookie,
                userAgent = option.userAgent,
                referer = option.referer,
                origin = option.origin,
                mimeType = "video/mp4"
            )
        )
        _selectedTab.value = AppTab.DOWNLOADS
        _selectedFilter.value = DownloadFilter.ALL
        _events.tryEmit("${info.platformName} HD found — downloading via Quantum engine")
    }

    fun startVideoQualityDownload(info: ResolvedVideoInfo, option: VideoQualityOption) {
        if (!option.directUrl.isNullOrBlank()) {
            startDirectOptionDownload(info, option)
            return
        }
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

    fun startPlaylistDownload(
        info: ResolvedVideoInfo,
        option: VideoQualityOption,
        selectedEntries: List<PlaylistEntryItem>
    ) {
        _qualityPickerState.value = QualityPickerUiState.Hidden
        if (selectedEntries.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                videoResolver.startPlaylistDownload(info, selectedEntries, option)
            }.onSuccess {
                _selectedTab.value = AppTab.DOWNLOADS
                _selectedFilter.value = DownloadFilter.ALL
                val label = if (option.isAudioOnly) "MP3" else option.label
                _events.tryEmit("Queued ${selectedEntries.size} playlist items ($label)")
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Failed to queue playlist")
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
        // Play video/audio inside the built-in Media3 QuantumPlayerScreen
        if (DownloadCategory.isPlayableMedia(item.fileName, item.mimeType)) {
            _activeMediaState.value = ActiveMediaState(item = item, uri = uri)
            return
        }
        openMediaExternally(item)
    }

    fun openMediaExternally(item: DownloadEntity) {
        val rawUrl = item.url.trim()
        val isRemote = rawUrl.startsWith("http://", ignoreCase = true) ||
            rawUrl.startsWith("https://", ignoreCase = true)
        if (isRemote) {
            val remoteUri = runCatching { Uri.parse(rawUrl) }.getOrNull()
            if (remoteUri != null) {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(remoteUri, item.mimeType.ifBlank { "video/*" })
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { app.startActivity(intent) }
                    .onFailure {
                        _events.tryEmit("No app installed to open ${item.fileName}")
                    }
                return
            }
        }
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

    fun openStreamPlayer(
        item: StreamItem,
        resolvedUrl: String,
        streamType: StreamType,
        initialPositionMs: Long = 0L,
        headers: Map<String, String> = emptyMap()
    ) {
        val invalidReason = StreamCacheProvider.validatePlayableUrlReason(resolvedUrl)
        if (invalidReason != null) {
            _events.tryEmit("No direct stream source is linked for this title yet.")
            return
        }
        val uri = runCatching { Uri.parse(resolvedUrl) }.getOrNull() ?: return
        val fakeEntity = DownloadEntity(
            id = -(item.id.hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) }),
            url = resolvedUrl,
            fileName = item.title,
            mimeType = streamType.mimeType ?: "video/mp4",
            status = DownloadStatus.COMPLETED.name
        )
        _activeMediaState.value = ActiveMediaState(
            item = fakeEntity,
            uri = uri,
            streamRequest = StreamPlaybackRequest(
                item = item,
                resolvedUrl = resolvedUrl,
                streamType = streamType,
                initialPositionMs = initialPositionMs,
                headers = headers
            )
        )
    }

    fun downloadStreamOffline(item: StreamItem, resolvedUrl: String) {
        val ext = when (StreamType.inferFromUrl(resolvedUrl)) {
            StreamType.HLS -> "m3u8"
            StreamType.DASH -> "mpd"
            StreamType.MP4 -> "mp4"
        }
        if (ext != "mp4") {
            // Route HLS/DASH adaptive streams through the yt-dlp + FFmpeg resolver when available
            resolveVideoUrl(resolvedUrl)
            _events.tryEmit("Opening ${item.title} in Video Resolver for offline muxing")
            return
        }
        val safeTitle = item.title
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim()
            .take(80)
            .ifBlank { "quantum_stream" }
        val fileName = if (safeTitle.endsWith(".mp4", ignoreCase = true)) safeTitle else "$safeTitle.mp4"
        DownloadService.startDownload(
            context = app,
            url = resolvedUrl,
            headers = DownloadRequestHeaders(
                contentDisposition = "attachment; filename=\"$fileName\"",
                mimeType = "video/mp4"
            )
        )
        _events.tryEmit("Downloading ${item.title} for offline playback")
    }

    fun shareStreamLink(item: StreamItem, url: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, item.title)
            putExtra(Intent.EXTRA_TEXT, "${item.title}\n$url")
        }
        val chooser = Intent.createChooser(intent, "Share ${item.title}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { app.startActivity(chooser) }
            .onFailure { _events.tryEmit("Unable to share link") }
    }

    fun onStreamInfoHint(message: String) {
        _events.tryEmit(message)
    }

    fun closePlayer() {
        _activeMediaState.value = null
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
