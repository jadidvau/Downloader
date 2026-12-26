package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private val Context.quantumDataUsageStore: DataStore<Preferences> by preferencesDataStore(
    name = "quantum_data_usage"
)

data class LifetimeDataUsage(
    val totalBytesDownloaded: Long = 0L,
    val wifiBytesDownloaded: Long = 0L,
    val mobileBytesDownloaded: Long = 0L
) {
    val formattedTotal: String get() = formatLifetimeData(totalBytesDownloaded)
    val formattedWifi: String get() = formatLifetimeData(wifiBytesDownloaded)
    val formattedMobile: String get() = formatLifetimeData(mobileBytesDownloaded)
}

/**
 * Auto-scales lifetime byte totals seamlessly:
 *  - < 1 GB        -> MB (e.g., 842.5 MB)
 *  - 1..999.99 GB  -> GB (e.g., 14.82 GB)
 *  - >= 1000 GB    -> TB (e.g., 1.04 TB)
 */
fun formatLifetimeData(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    val mb = safe / (1024.0 * 1024.0)
    if (mb < 1024.0) {
        return String.format(Locale.US, "%.1f MB", mb)
    }
    val gb = mb / 1024.0
    if (gb < 1000.0) {
        return String.format(Locale.US, "%.2f GB", gb)
    }
    val tb = gb / 1024.0
    return String.format(Locale.US, "%.2f TB", tb)
}

/**
 * Real-time lifetime data counter backed by Jetpack DataStore Preferences.
 * Persists across app restarts, process kills, and in-place APK upgrades.
 *
 * Uses lock-free AtomicLong accumulators so high-throughput download threads
 * never wait on disk I/O, flushing every ~500ms and immediately on lifecycle transitions.
 */
class DataUsageTracker(context: Context) {
    private val dataStore = context.applicationContext.quantumDataUsageStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val flushMutex = Mutex()
    private val initialized = AtomicBoolean(false)

    private val baseTotalBytes = AtomicLong(0L)
    private val baseWifiBytes = AtomicLong(0L)
    private val baseMobileBytes = AtomicLong(0L)

    private val pendingWifiBytes = AtomicLong(0L)
    private val pendingMobileBytes = AtomicLong(0L)

    private val _usage = MutableStateFlow(LifetimeDataUsage())
    val usage: StateFlow<LifetimeDataUsage> = _usage.asStateFlow()

    private var flusherJob: Job? = null

    init {
        scope.launch {
            runCatching {
                val prefs = dataStore.data.first()
                val persistedWifi = prefs[KEY_WIFI_BYTES] ?: 0L
                val persistedMobile = prefs[KEY_MOBILE_BYTES] ?: 0L
                val persistedTotal = prefs[KEY_TOTAL_BYTES] ?: (persistedWifi + persistedMobile)

                baseTotalBytes.set(maxOf(persistedTotal, persistedWifi + persistedMobile))
                baseWifiBytes.set(persistedWifi)
                baseMobileBytes.set(persistedMobile)
                initialized.set(true)
                publishSnapshot()
            }.onFailure {
                initialized.set(true)
            }
        }
        startFlusherLoop()
    }

    /**
     * Lock-free recording invoked on every read chunk from both SegmentedDownloadEngine
     * and yt-dlp progress deltas. Safe to call from 32+ concurrent threads.
     */
    fun recordBytes(source: NetworkSource, byteCount: Long, preferWifiForDefault: Boolean = true) {
        if (byteCount <= 0L) return
        when (source) {
            NetworkSource.WIFI -> pendingWifiBytes.addAndGet(byteCount)
            NetworkSource.MOBILE -> pendingMobileBytes.addAndGet(byteCount)
            NetworkSource.DEFAULT -> {
                if (preferWifiForDefault) {
                    pendingWifiBytes.addAndGet(byteCount)
                } else {
                    pendingMobileBytes.addAndGet(byteCount)
                }
            }
        }
    }

    /**
     * Schedules an immediate background flush (used on pause, cancel, failure, or completion).
     */
    fun flushAsync() {
        scope.launch {
            flushNow()
        }
    }

    /**
     * Persists any pending byte deltas to DataStore immediately.
     */
    suspend fun flushNow() {
        if (!initialized.get()) {
            publishSnapshot()
            return
        }
        flushMutex.withLock {
            val deltaWifi = pendingWifiBytes.getAndSet(0L)
            val deltaMobile = pendingMobileBytes.getAndSet(0L)
            val deltaTotal = deltaWifi + deltaMobile
            if (deltaTotal <= 0L) {
                publishSnapshot()
                return
            }

            val newWifi = baseWifiBytes.addAndGet(deltaWifi)
            val newMobile = baseMobileBytes.addAndGet(deltaMobile)
            val newTotal = baseTotalBytes.addAndGet(deltaTotal)
            publishSnapshot()

            runCatching {
                dataStore.edit { prefs ->
                    prefs[KEY_WIFI_BYTES] = newWifi
                    prefs[KEY_MOBILE_BYTES] = newMobile
                    prefs[KEY_TOTAL_BYTES] = newTotal
                }
            }
        }
    }

    fun stop() {
        flusherJob?.cancel()
        flusherJob = null
        flushAsync()
    }

    private fun startFlusherLoop() {
        flusherJob?.cancel()
        flusherJob = scope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flushNow()
            }
        }
    }

    private fun publishSnapshot() {
        val wifi = baseWifiBytes.get() + pendingWifiBytes.get()
        val mobile = baseMobileBytes.get() + pendingMobileBytes.get()
        val total = maxOf(
            baseTotalBytes.get() + pendingWifiBytes.get() + pendingMobileBytes.get(),
            wifi + mobile
        )
        _usage.value = LifetimeDataUsage(
            totalBytesDownloaded = total,
            wifiBytesDownloaded = wifi,
            mobileBytesDownloaded = mobile
        )
    }

    companion object {
        private const val FLUSH_INTERVAL_MS = 500L
        private val KEY_TOTAL_BYTES = longPreferencesKey("total_bytes_downloaded")
        private val KEY_WIFI_BYTES = longPreferencesKey("wifi_bytes_downloaded")
        private val KEY_MOBILE_BYTES = longPreferencesKey("mobile_bytes_downloaded")
    }
}
