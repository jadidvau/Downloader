package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QuantumApp
import com.example.data.DownloadEntity
import com.example.data.DownloadStatus
import com.example.data.QuantumSettings
import com.example.data.SegmentEntity
import com.example.network.NetworkTelemetry
import com.example.service.DownloadService
import com.example.updater.ReleaseInfo
import com.example.updater.UpdateUiState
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
    private val preferences = app.preferences
    private val updateManager = app.updateManager

    private val _urlInput = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(DownloadFilter.ALL)
    private val _showSettings = MutableStateFlow(false)

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val updateState: StateFlow<UpdateUiState> = updateManager.state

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

    fun onUrlChanged(value: String) {
        _urlInput.value = value
    }

    fun onFilterSelected(filter: DownloadFilter) {
        _selectedFilter.value = filter
    }

    fun setSettingsVisible(visible: Boolean) {
        _showSettings.value = visible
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

    fun setAutoCheckUpdates(enabled: Boolean) {
        preferences.setAutoCheckUpdates(enabled)
    }

    fun startDownloadFromInput() {
        val raw = _urlInput.value.trim()
        if (!isValidDirectUrl(raw)) {
            _events.tryEmit("Enter a valid http:// or https:// direct download URL")
            return
        }
        _urlInput.value = ""
        DownloadService.startDownload(app, raw)
        _events.tryEmit("Quantum engine started (${preferences.settings.value.maxThreads} max threads)")
    }

    fun enqueueSharedUrl(rawUrl: String) {
        val extracted = Regex("https?://\\S+").find(rawUrl)?.value ?: rawUrl.trim()
        if (isValidDirectUrl(extracted)) {
            _urlInput.value = extracted
            _events.tryEmit("URL captured from Share menu — tap Download to start")
        }
    }

    fun pauseDownload(id: Long) {
        DownloadService.pauseDownload(app, id)
    }

    fun resumeDownload(id: Long) {
        DownloadService.resumeDownload(app, id)
    }

    fun cancelDownload(id: Long) {
        DownloadService.cancelDownload(app, id)
    }

    fun deleteDownload(id: Long) {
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
