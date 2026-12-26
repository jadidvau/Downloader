package com.example.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DownloadMode(val label: String, val shortLabel: String) {
    TURBO_PARALLEL("Turbo Parallel", "Turbo Parallel"),
    FOCUS_QUEUE("Full-Speed Focus Queue", "Focus Queue")
}

data class QuantumSettings(
    val wifiEnabled: Boolean = true,
    val mobileEnabled: Boolean = true,
    val maxThreads: Int = 16,
    val autoCheckUpdates: Boolean = true,
    val skippedVersion: String = "",
    val downloadMode: DownloadMode = DownloadMode.TURBO_PARALLEL
)

class QuantumPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<QuantumSettings> = _settings.asStateFlow()

    private fun loadSettings(): QuantumSettings {
        val rawMode = prefs.getString(KEY_DOWNLOAD_MODE, DownloadMode.TURBO_PARALLEL.name)
        val mode = runCatching { DownloadMode.valueOf(rawMode ?: DownloadMode.TURBO_PARALLEL.name) }
            .getOrDefault(DownloadMode.TURBO_PARALLEL)
        return QuantumSettings(
            wifiEnabled = prefs.getBoolean(KEY_WIFI_ENABLED, true),
            mobileEnabled = prefs.getBoolean(KEY_MOBILE_ENABLED, true),
            maxThreads = prefs.getInt(KEY_MAX_THREADS, 16).coerceIn(MIN_THREADS, MAX_THREADS),
            autoCheckUpdates = prefs.getBoolean(KEY_AUTO_CHECK_UPDATES, true),
            skippedVersion = prefs.getString(KEY_SKIPPED_VERSION, "").orEmpty(),
            downloadMode = mode
        )
    }

    fun setWifiEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_WIFI_ENABLED, enabled) }
        _settings.value = _settings.value.copy(wifiEnabled = enabled)
    }

    fun setMobileEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_MOBILE_ENABLED, enabled) }
        _settings.value = _settings.value.copy(mobileEnabled = enabled)
    }

    fun setMaxThreads(threads: Int) {
        val clamped = threads.coerceIn(MIN_THREADS, MAX_THREADS)
        prefs.edit { putInt(KEY_MAX_THREADS, clamped) }
        _settings.value = _settings.value.copy(maxThreads = clamped)
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_CHECK_UPDATES, enabled) }
        _settings.value = _settings.value.copy(autoCheckUpdates = enabled)
    }

    fun setSkippedVersion(version: String) {
        prefs.edit { putString(KEY_SKIPPED_VERSION, version) }
        _settings.value = _settings.value.copy(skippedVersion = version)
    }

    fun setDownloadMode(mode: DownloadMode) {
        prefs.edit { putString(KEY_DOWNLOAD_MODE, mode.name) }
        _settings.value = _settings.value.copy(downloadMode = mode)
    }

    companion object {
        const val MIN_THREADS = 4
        const val MAX_THREADS = 32
        private const val PREFS_NAME = "quantum_downloader_prefs"
        private const val KEY_WIFI_ENABLED = "wifi_enabled"
        private const val KEY_MOBILE_ENABLED = "mobile_enabled"
        private const val KEY_MAX_THREADS = "max_threads"
        private const val KEY_AUTO_CHECK_UPDATES = "auto_check_updates"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
        private const val KEY_DOWNLOAD_MODE = "download_mode"
    }
}
