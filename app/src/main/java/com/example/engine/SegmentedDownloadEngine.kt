package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.example.data.DataUsageTracker
import com.example.data.DownloadCategory
import com.example.data.DownloadEntity
import com.example.data.DownloadMode
import com.example.data.DownloadRepository
import com.example.data.DownloadStatus
import com.example.data.FormatUtils
import com.example.data.NetworkSource
import com.example.data.QuantumPreferences
import com.example.data.SegmentEntity
import com.example.network.NetworkInterfaceManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.Response
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class DownloadRequestHeaders(
    val cookie: String? = null,
    val userAgent: String? = null,
    val referer: String? = null,
    val origin: String? = null,
    val contentDisposition: String? = null,
    val mimeType: String? = null,
    val contentLength: Long = -1L
)

data class BrowserRedirectEvent(
    val url: String,
    val reason: String
)

enum class DownloadFetchStrategy {
    FULL_RANGE,
    SINGLE_GET_REFERER,
    SINGLE_GET_BARE,
    HTTP_URL_CONNECTION
}

data class ProbeResult(
    val finalUrl: String,
    val fileName: String,
    val mimeType: String,
    val contentLength: Long,
    val supportsRanges: Boolean,
    val etag: String?,
    val lastModified: String?,
    val contentDisposition: String?,
    val isHtmlPage: Boolean,
    val preferredStrategy: DownloadFetchStrategy = DownloadFetchStrategy.FULL_RANGE,
    val headRejectedCode: Int? = null,
    val initialRejectionCode: Int? = null
)

private data class SegmentProgressSnapshot(
    val segmentIndex: Int,
    val downloadedBytes: Long,
    val network: NetworkSource,
    val isComplete: Boolean,
    val speedBytesPerSec: Long
)

class HtmlLandingPageException(val landingUrl: String) :
    IOException("Webpage detected instead of a downloadable file")

class RangeRejectedException(val httpCode: Int) :
    IOException("Range request rejected with HTTP $httpCode")

class SegmentedDownloadEngine(
    context: Context,
    private val repository: DownloadRepository,
    private val networkManager: NetworkInterfaceManager,
    private val preferences: QuantumPreferences,
    private val dataUsageTracker: DataUsageTracker? = null
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val partsRootDir = File(appContext.filesDir, "quantum_parts").apply { mkdirs() }

    private val queueLock = Any()
    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val activeThreadCounters = ConcurrentHashMap<Long, AtomicInteger>()
    private val focusPendingQueue = ConcurrentLinkedQueue<Long>()

    private val _totalActiveThreads = MutableStateFlow(0)
    val totalActiveThreads: StateFlow<Int> = _totalActiveThreads.asStateFlow()

    private val _activeDownloadCount = MutableStateFlow(0)
    val activeDownloadCount: StateFlow<Int> = _activeDownloadCount.asStateFlow()

    private val _queuedDownloadCount = MutableStateFlow(0)
    val queuedDownloadCount: StateFlow<Int> = _queuedDownloadCount.asStateFlow()

    // Emits when a pasted URL returns text/html so the UI opens it in Quantum Browser automatically
    private val _browserRedirectEvents = MutableSharedFlow<BrowserRedirectEvent>(extraBufferCapacity = 8)
    val browserRedirectEvents: SharedFlow<BrowserRedirectEvent> = _browserRedirectEvents.asSharedFlow()

    var onEngineStateChanged: ((activeCount: Int, totalThreads: Int, totalSpeedBps: Long) -> Unit)? = null

    fun isRunning(downloadId: Long): Boolean = activeJobs[downloadId]?.isActive == true

    suspend fun enqueueDownload(
        url: String,
        customFileName: String? = null,
        headers: DownloadRequestHeaders = DownloadRequestHeaders()
    ): Long {
        val trimmedUrl = VideoResolver.unescapeExtractedUrl(url.trim())
        val initialName = customFileName?.takeIf { it.isNotBlank() }
            ?: FormatUtils.extractSmartFileName(
                url = trimmedUrl,
                contentDisposition = headers.contentDisposition,
                mimeType = headers.mimeType
            )
        val mime = headers.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeType(initialName)

        val entity = DownloadEntity(
            url = trimmedUrl,
            finalUrl = trimmedUrl,
            fileName = FormatUtils.sanitizeFileName(initialName),
            mimeType = mime,
            totalBytes = headers.contentLength.takeIf { it > 0L } ?: -1L,
            status = DownloadStatus.QUEUED.name,
            threadCount = preferences.settings.value.maxThreads,
            cookieHeader = headers.cookie?.takeIf { it.isNotBlank() },
            userAgentHeader = headers.userAgent?.takeIf { it.isNotBlank() },
            refererHeader = headers.referer?.takeIf { it.isNotBlank() },
            originHeader = headers.origin?.takeIf { it.isNotBlank() },
            contentDispositionHeader = headers.contentDisposition?.takeIf { it.isNotBlank() }
        )
        val id = repository.insertDownload(entity)
        startOrResume(id)
        return id
    }

    /**
     * Dynamically applies DownloadMode switches while downloads are active or queued.
     * - TURBO_PARALLEL: starts all queued downloads immediately so they share full unlocked bandwidth.
     * - FOCUS_QUEUE: keeps strictly 1 active download running and queues extras to run automatically next.
     */
    fun onDownloadModeChanged(newMode: DownloadMode) {
        when (newMode) {
            DownloadMode.TURBO_PARALLEL -> {
                val toStart = mutableListOf<Long>()
                synchronized(queueLock) {
                    while (focusPendingQueue.isNotEmpty()) {
                        focusPendingQueue.poll()?.let(toStart::add)
                    }
                }
                toStart.forEach { startJobInternal(it) }
                scope.launch {
                    val waiting = repository.getActiveDownloads()
                        .filter { it.downloadStatus == DownloadStatus.QUEUED && !isRunning(it.id) }
                    waiting.forEach { startJobInternal(it.id) }
                    updateCounters()
                }
            }
            DownloadMode.FOCUS_QUEUE -> {
                val extraToRequeue = mutableListOf<Long>()
                synchronized(queueLock) {
                    val runningIds = activeJobs.entries
                        .filter { it.value.isActive }
                        .map { it.key }
                        .sorted()
                    if (runningIds.size > 1) {
                        val extras = runningIds.drop(1)
                        extras.forEach { id ->
                            activeJobs.remove(id)?.cancel()
                            if (!focusPendingQueue.contains(id)) {
                                focusPendingQueue.offer(id)
                            }
                            extraToRequeue.add(id)
                        }
                    }
                }
                if (extraToRequeue.isNotEmpty()) {
                    scope.launch {
                        extraToRequeue.forEach { id ->
                            val current = repository.getDownload(id)
                            if (current != null && current.downloadStatus != DownloadStatus.COMPLETED) {
                                repository.updateStatus(id, DownloadStatus.QUEUED)
                            }
                        }
                        updateCounters()
                    }
                } else {
                    updateCounters()
                }
            }
        }
    }

    fun startOrResume(downloadId: Long) {
        val mode = preferences.settings.value.downloadMode
        var shouldMarkQueued = false

        synchronized(queueLock) {
            if (activeJobs[downloadId]?.isActive == true) return

            if (mode == DownloadMode.FOCUS_QUEUE && activeJobs.values.any { it.isActive }) {
                if (!focusPendingQueue.contains(downloadId)) {
                    focusPendingQueue.offer(downloadId)
                }
                shouldMarkQueued = true
            } else {
                focusPendingQueue.remove(downloadId)
                startJobInternal(downloadId)
            }
        }

        if (shouldMarkQueued) {
            scope.launch {
                repository.updateStatus(downloadId, DownloadStatus.QUEUED)
                updateCounters()
            }
        } else {
            updateCounters()
        }
    }

    private fun startJobInternal(downloadId: Long) {
        if (activeJobs[downloadId]?.isActive == true) return
        val job = scope.launch {
            val threadCounter = AtomicInteger(0)
            activeThreadCounters[downloadId] = threadCounter
            updateCounters()
            try {
                executeDownload(downloadId, threadCounter)
            } catch (_: CancellationException) {
                // Caller updated status to PAUSED, CANCELLED, or QUEUED
            } catch (html: HtmlLandingPageException) {
                // Do NOT save an HTML landing page as a completed file!
                cleanupParts(downloadId)
                repository.deleteDownload(downloadId)
                _browserRedirectEvents.tryEmit(
                    BrowserRedirectEvent(
                        url = html.landingUrl,
                        reason = "Webpage detected — opening in Quantum Browser so you can tap Download"
                    )
                )
            } catch (e: Exception) {
                repository.updateStatus(
                    id = downloadId,
                    status = DownloadStatus.FAILED,
                    errorMessage = e.message?.take(180) ?: "Download failed"
                )
            } finally {
                dataUsageTracker?.flushAsync()
                activeJobs.remove(downloadId)
                activeThreadCounters.remove(downloadId)
                updateCounters()
                dispatchNextQueuedIfNeeded()
            }
        }
        activeJobs[downloadId] = job
        updateCounters()
    }

    private fun dispatchNextQueuedIfNeeded() {
        val mode = preferences.settings.value.downloadMode
        if (mode != DownloadMode.FOCUS_QUEUE) return

        val nextId = synchronized(queueLock) {
            if (activeJobs.values.any { it.isActive }) {
                null
            } else {
                focusPendingQueue.poll()
            }
        }
        if (nextId != null) {
            startJobInternal(nextId)
            return
        }

        // Also promote any QUEUED record left in Room (e.g. after app restart)
        scope.launch {
            val alreadyRunning = synchronized(queueLock) { activeJobs.values.any { it.isActive } }
            if (alreadyRunning) return@launch
            val nextDbQueued = repository.getActiveDownloads()
                .filter { it.downloadStatus == DownloadStatus.QUEUED && !isRunning(it.id) }
                .minByOrNull { it.createdAt }
            if (nextDbQueued != null) {
                startOrResume(nextDbQueued.id)
            }
        }
    }

    fun pauseDownload(downloadId: Long) {
        synchronized(queueLock) {
            focusPendingQueue.remove(downloadId)
            activeJobs.remove(downloadId)?.cancel()
        }
        scope.launch {
            dataUsageTracker?.flushAsync()
            val current = repository.getDownload(downloadId)
            if (current != null && current.downloadStatus.isActive) {
                repository.updateStatus(downloadId, DownloadStatus.PAUSED)
            }
            updateCounters()
            dispatchNextQueuedIfNeeded()
        }
    }

    fun pauseAll() {
        val ids = synchronized(queueLock) {
            focusPendingQueue.clear()
            activeJobs.keys().toList().also { list ->
                list.forEach { activeJobs.remove(it)?.cancel() }
            }
        }
        scope.launch {
            ids.forEach { id ->
                val current = repository.getDownload(id)
                if (current != null && current.downloadStatus.isActive) {
                    repository.updateStatus(id, DownloadStatus.PAUSED)
                }
            }
            // Also pause any queued rows in Room
            repository.getActiveDownloads()
                .filter { it.downloadStatus == DownloadStatus.QUEUED }
                .forEach { repository.updateStatus(it.id, DownloadStatus.PAUSED) }
            updateCounters()
        }
    }

    fun resumeAll() {
        scope.launch {
            val active = repository.getActiveDownloads()
            active.sortedBy { it.createdAt }.forEach { startOrResume(it.id) }
        }
    }

    fun resumeQueuedForScheduler() {
        scope.launch {
            val queued = repository.getActiveDownloads()
                .filter { it.downloadStatus == DownloadStatus.QUEUED && !isRunning(it.id) }
                .sortedBy { it.createdAt }
            queued.forEach { startOrResume(it.id) }
        }
    }

    /**
     * Replaces an expired download URL and optional headers WITHOUT deleting any existing
     * segment chunk files or downloaded progress, then resumes seamlessly from the saved offset.
     */
    suspend fun refreshDownloadLink(
        downloadId: Long,
        newUrl: String,
        cookie: String? = null,
        userAgent: String? = null,
        referer: String? = null
    ) {
        val current = repository.getDownload(downloadId) ?: return
        val cleanUrl = newUrl.trim()
        if (cleanUrl.isBlank()) return
        synchronized(queueLock) {
            activeJobs.remove(downloadId)?.cancel()
        }
        repository.updateDownload(
            current.copy(
                url = cleanUrl,
                finalUrl = cleanUrl,
                cookieHeader = cookie?.takeIf { it.isNotBlank() } ?: current.cookieHeader,
                userAgentHeader = userAgent?.takeIf { it.isNotBlank() } ?: current.userAgentHeader,
                refererHeader = referer?.takeIf { it.isNotBlank() } ?: current.refererHeader,
                errorMessage = null,
                status = DownloadStatus.QUEUED.name,
                updatedAt = System.currentTimeMillis()
            )
        )
        startOrResume(downloadId)
    }

    fun cancelDownload(downloadId: Long) {
        synchronized(queueLock) {
            focusPendingQueue.remove(downloadId)
            activeJobs.remove(downloadId)?.cancel()
        }
        scope.launch {
            dataUsageTracker?.flushAsync()
            repository.updateStatus(downloadId, DownloadStatus.CANCELLED)
            cleanupParts(downloadId)
            repository.saveSegments(downloadId, emptyList())
            updateCounters()
            dispatchNextQueuedIfNeeded()
        }
    }

    fun deleteDownload(downloadId: Long, removeTempFiles: Boolean = true) {
        synchronized(queueLock) {
            focusPendingQueue.remove(downloadId)
            activeJobs.remove(downloadId)?.cancel()
        }
        scope.launch {
            if (removeTempFiles) {
                cleanupParts(downloadId)
            }
            repository.deleteDownload(downloadId)
            updateCounters()
            dispatchNextQueuedIfNeeded()
        }
    }

    private suspend fun executeDownload(downloadId: Long, threadCounter: AtomicInteger) {
        var entity = repository.getDownload(downloadId) ?: return
        if (!networkManager.hasEnabledBoundNetwork()) {
            repository.updateStatus(
                id = downloadId,
                status = DownloadStatus.FAILED,
                errorMessage = "No active network interface enabled"
            )
            return
        }

        val headers = DownloadRequestHeaders(
            cookie = entity.cookieHeader,
            userAgent = entity.userAgentHeader,
            referer = entity.refererHeader,
            origin = entity.originHeader,
            contentDisposition = entity.contentDispositionHeader,
            mimeType = entity.mimeType,
            contentLength = entity.totalBytes
        )

        val cleanSourceUrl = VideoResolver.unescapeExtractedUrl(entity.url)
        if (cleanSourceUrl != entity.url) {
            entity = entity.copy(
                url = cleanSourceUrl,
                finalUrl = VideoResolver.unescapeExtractedUrl(entity.finalUrl)
            )
            repository.updateDownload(entity)
        }

        val existingSegments = repository.getSegments(downloadId)
        val hasResumableState = existingSegments.isNotEmpty() && entity.totalBytes > 0L

        var initialStrategy = DownloadFetchStrategy.FULL_RANGE
        var headRejectedCode: Int? = null
        var probeRejectionCode: Int? = null

        val targetEntity = if (!hasResumableState) {
            repository.updateStatus(downloadId, DownloadStatus.PROBING)
            val probe = probeUrl(cleanSourceUrl, headers)

            // Guard against HTML landing pages (e.g., 17.5 KB webpage instead of the real file)
            if (probe.isHtmlPage) {
                throw HtmlLandingPageException(probe.finalUrl)
            }

            initialStrategy = probe.preferredStrategy
            headRejectedCode = probe.headRejectedCode
            probeRejectionCode = probe.initialRejectionCode

            val updated = entity.copy(
                finalUrl = VideoResolver.unescapeExtractedUrl(probe.finalUrl),
                fileName = FormatUtils.sanitizeFileName(probe.fileName),
                mimeType = probe.mimeType,
                totalBytes = probe.contentLength,
                supportsRanges = probe.supportsRanges,
                etag = probe.etag,
                lastModified = probe.lastModified,
                contentDispositionHeader = probe.contentDisposition ?: entity.contentDispositionHeader,
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            repository.updateDownload(updated)
            updated
        } else {
            val updated = entity.copy(
                finalUrl = VideoResolver.unescapeExtractedUrl(entity.finalUrl),
                status = DownloadStatus.DOWNLOADING.name,
                errorMessage = null,
                updatedAt = System.currentTimeMillis()
            )
            repository.updateDownload(updated)
            updated
        }
        entity = targetEntity

        val dlDir = File(partsRootDir, "dl_$downloadId").apply { mkdirs() }
        val maxThreads = preferences.settings.value.maxThreads.coerceIn(
            QuantumPreferences.MIN_THREADS,
            QuantumPreferences.MAX_THREADS
        )

        val segments = if (hasResumableState) {
            existingSegments.map { seg ->
                val f = File(seg.tempFilePath)
                val diskBytes = if (f.exists()) f.length() else 0L
                val maxLen = seg.totalLength
                val validBytes = if (maxLen > 0L) diskBytes.coerceAtMost(maxLen) else diskBytes
                val complete = maxLen > 0L && validBytes == maxLen
                seg.copy(downloadedBytes = validBytes, isComplete = complete)
            }
        } else {
            buildSegments(entity, dlDir, maxThreads).also { created ->
                repository.saveSegments(downloadId, created)
                repository.updateDownload(
                    entity.copy(
                        threadCount = created.size,
                        status = DownloadStatus.DOWNLOADING.name,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }

        // Lock-free in-memory progress counters eliminate SQLite write-lock contention across parallel threads
        val initialTotal = segments.sumOf { it.downloadedBytes }
        val totalDownloaded = AtomicLong(initialTotal)
        val wifiDownloaded = AtomicLong(entity.wifiBytes)
        val mobileDownloaded = AtomicLong(entity.mobileBytes)
        val totalWindow = AtomicLong(0L)
        val wifiWindow = AtomicLong(0L)
        val mobileWindow = AtomicLong(0L)
        val dirtySegmentSnapshots = ConcurrentHashMap<Int, SegmentProgressSnapshot>()

        // Single batched Room reporter flushes download + dirty segment progress every 280ms
        val reporterJob = scope.launch {
            var lastNs = System.nanoTime()
            while (isActive) {
                delay(PROGRESS_FLUSH_INTERVAL_MS)
                val nowNs = System.nanoTime()
                val dtSec = ((nowNs - lastNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                lastNs = nowNs

                val speedBps = (totalWindow.getAndSet(0L) / dtSec).toLong()
                val wifiSpeedBps = (wifiWindow.getAndSet(0L) / dtSec).toLong()
                val mobileSpeedBps = (mobileWindow.getAndSet(0L) / dtSec).toLong()
                val activeCount = threadCounter.get()

                flushSegmentSnapshots(downloadId, dirtySegmentSnapshots)

                repository.updateProgress(
                    id = downloadId,
                    downloadedBytes = totalDownloaded.get(),
                    wifiBytes = wifiDownloaded.get(),
                    mobileBytes = mobileDownloaded.get(),
                    speedBps = speedBps,
                    wifiSpeedBps = wifiSpeedBps,
                    mobileSpeedBps = mobileSpeedBps,
                    activeThreads = activeCount
                )
                updateCounters()
                onEngineStateChanged?.invoke(
                    activeJobs.size,
                    _totalActiveThreads.value,
                    networkManager.telemetry.value.totalSpeedBytesPerSec
                )
            }
        }

        var activeSegments = segments
        var useSingleStreamFallback = initialStrategy != DownloadFetchStrategy.FULL_RANGE
        var lastRejectionCode: Int? = probeRejectionCode
        val headTag = if (headRejectedCode != null) "HEAD+" else ""

        // Build ordered fallback cascade starting from probe result
        val fallbackStrategies = when (initialStrategy) {
            DownloadFetchStrategy.FULL_RANGE -> listOf(
                DownloadFetchStrategy.FULL_RANGE,
                DownloadFetchStrategy.SINGLE_GET_REFERER,
                DownloadFetchStrategy.SINGLE_GET_BARE,
                DownloadFetchStrategy.HTTP_URL_CONNECTION
            )
            DownloadFetchStrategy.SINGLE_GET_REFERER -> listOf(
                DownloadFetchStrategy.SINGLE_GET_REFERER,
                DownloadFetchStrategy.SINGLE_GET_BARE,
                DownloadFetchStrategy.HTTP_URL_CONNECTION
            )
            DownloadFetchStrategy.SINGLE_GET_BARE -> listOf(
                DownloadFetchStrategy.SINGLE_GET_BARE,
                DownloadFetchStrategy.HTTP_URL_CONNECTION
            )
            DownloadFetchStrategy.HTTP_URL_CONNECTION -> listOf(
                DownloadFetchStrategy.HTTP_URL_CONNECTION
            )
        }

        val onResolvedStreamMeta: (Long, String?) -> Unit = { contentLength, contentType ->
            if (contentLength > 0L && entity.totalBytes <= 0L) {
                val safeMime = contentType?.substringBefore(';')?.trim()?.lowercase()
                    ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                    ?: entity.mimeType
                val updated = entity.copy(
                    totalBytes = contentLength,
                    mimeType = safeMime,
                    updatedAt = System.currentTimeMillis()
                )
                entity = updated
                scope.launch {
                    repository.updateDownload(updated)
                }
            }
        }

        try {
            var completedDownload = false
            var lastFailure: Exception? = null

            for ((attemptIdx, strategy) in fallbackStrategies.withIndex()) {
                if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                    throw CancellationException("Download cancelled")
                }

                // Reset part files & counters cleanly when switching to a fallback strategy at 0 B
                if (attemptIdx > 0 || strategy != DownloadFetchStrategy.FULL_RANGE) {
                    useSingleStreamFallback = true
                    if (attemptIdx > 0) {
                        cleanupParts(downloadId)
                        dlDir.mkdirs()
                        totalDownloaded.set(0L)
                        wifiDownloaded.set(0L)
                        mobileDownloaded.set(0L)
                        totalWindow.set(0L)
                        wifiWindow.set(0L)
                        mobileWindow.set(0L)
                        dirtySegmentSnapshots.clear()

                        val singleSegment = listOf(
                            SegmentEntity(
                                downloadId = entity.id,
                                segmentIndex = 0,
                                startByte = 0L,
                                endByte = -1L,
                                downloadedBytes = 0L,
                                assignedNetwork = NetworkSource.DEFAULT.name,
                                isComplete = false,
                                tempFilePath = File(dlDir, "part_0.bin").absolutePath
                            )
                        )
                        activeSegments = singleSegment
                        entity = entity.copy(
                            supportsRanges = false,
                            threadCount = 1,
                            status = DownloadStatus.DOWNLOADING.name,
                            errorMessage = null,
                            updatedAt = System.currentTimeMillis()
                        )
                        repository.saveSegments(downloadId, singleSegment)
                        repository.updateDownload(entity)
                    }
                }

                try {
                    if (strategy == DownloadFetchStrategy.HTTP_URL_CONNECTION) {
                        val singleSeg = activeSegments.firstOrNull() ?: SegmentEntity(
                            downloadId = entity.id,
                            segmentIndex = 0,
                            startByte = 0L,
                            endByte = -1L,
                            downloadedBytes = 0L,
                            assignedNetwork = NetworkSource.DEFAULT.name,
                            isComplete = false,
                            tempFilePath = File(dlDir, "part_0.bin").absolutePath
                        )
                        activeSegments = listOf(singleSeg)
                        downloadViaHttpUrlConnection(
                            rawUrl = entity.finalUrl,
                            headers = headers,
                            segment = singleSeg,
                            threadCounter = threadCounter,
                            onResolvedMeta = onResolvedStreamMeta,
                            onSegmentStateUpdated = { snapshot ->
                                dirtySegmentSnapshots[snapshot.segmentIndex] = snapshot
                            },
                            onBytesRead = { source, bytes ->
                                totalDownloaded.addAndGet(bytes)
                                totalWindow.addAndGet(bytes)
                                networkManager.recordBytes(source, bytes)
                                when (source) {
                                    NetworkSource.WIFI -> {
                                        wifiDownloaded.addAndGet(bytes)
                                        wifiWindow.addAndGet(bytes)
                                    }
                                    NetworkSource.MOBILE -> {
                                        mobileDownloaded.addAndGet(bytes)
                                        mobileWindow.addAndGet(bytes)
                                    }
                                    NetworkSource.DEFAULT -> {
                                        if (networkManager.telemetry.value.wifiAvailable) {
                                            wifiDownloaded.addAndGet(bytes)
                                            wifiWindow.addAndGet(bytes)
                                        } else {
                                            mobileDownloaded.addAndGet(bytes)
                                            mobileWindow.addAndGet(bytes)
                                        }
                                    }
                                }
                            }
                        )
                    } else {
                        val allowRanges = strategy == DownloadFetchStrategy.FULL_RANGE &&
                            entity.supportsRanges && entity.totalBytes > 0L
                        runSegments(
                            url = entity.finalUrl,
                            headers = headers,
                            strategy = strategy,
                            segments = activeSegments,
                            supportsRanges = allowRanges,
                            threadCounter = threadCounter,
                            totalDownloaded = totalDownloaded,
                            wifiDownloaded = wifiDownloaded,
                            mobileDownloaded = mobileDownloaded,
                            totalWindow = totalWindow,
                            wifiWindow = wifiWindow,
                            mobileWindow = mobileWindow,
                            dirtySegmentSnapshots = dirtySegmentSnapshots,
                            onResolvedMeta = onResolvedStreamMeta
                        )
                    }
                    completedDownload = true
                    break
                } catch (ce: CancellationException) {
                    throw ce
                } catch (html: HtmlLandingPageException) {
                    throw html
                } catch (rejected: RangeRejectedException) {
                    lastRejectionCode = rejected.httpCode
                    lastFailure = rejected
                    // Only continue fallback ladder if zero bytes were successfully saved
                    val savedBytes = totalDownloaded.get()
                    if (savedBytes > 0L && strategy != DownloadFetchStrategy.FULL_RANGE) {
                        throw IOException("HTTP ${rejected.httpCode} (${headTag}GET+fallback)")
                    }
                } catch (e: Exception) {
                    lastFailure = e
                    val isHttpRejected = e.message?.contains("HTTP 403") == true ||
                        e.message?.contains("HTTP 416") == true ||
                        e.message?.contains("HTTP 401") == true
                    if (!isHttpRejected || strategy == DownloadFetchStrategy.HTTP_URL_CONNECTION) {
                        throw if (lastRejectionCode != null) {
                            IOException("HTTP $lastRejectionCode (${headTag}GET+fallback)")
                        } else {
                            e
                        }
                    }
                }
            }

            if (!completedDownload) {
                val code = lastRejectionCode
                if (code != null) {
                    throw IOException("HTTP $code (${headTag}GET+fallback)")
                }
                throw lastFailure ?: IOException("Download failed (${headTag}GET+fallback)")
            }
        } finally {
            reporterJob.cancel()
            flushSegmentSnapshots(downloadId, dirtySegmentSnapshots)
        }

        // Byte-length integrity verification before merging into Downloads/
        repository.updateStatus(downloadId, DownloadStatus.MERGING)
        val mergedLength = activeSegments.sumOf { File(it.tempFilePath).let { f -> if (f.exists()) f.length() else 0L } }
        if (!useSingleStreamFallback && entity.totalBytes > 0L && mergedLength != entity.totalBytes) {
            throw IOException(
                "Integrity check failed: expected ${entity.totalBytes} bytes, got $mergedLength bytes"
            )
        }
        if (mergedLength <= 0L) {
            throw IOException("Downloaded file is empty")
        }

        val (savedPath, contentUri) = mergeSegmentsToDownloads(
            fileName = entity.fileName,
            mimeType = entity.mimeType,
            segments = activeSegments.sortedBy { it.segmentIndex }
        )

        repository.markCompleted(
            id = downloadId,
            totalBytes = mergedLength,
            savedPath = savedPath,
            contentUri = contentUri
        )

        cleanupParts(downloadId)
        repository.saveSegments(downloadId, emptyList())
        dataUsageTracker?.flushAsync()
        updateCounters()
    }

    private suspend fun flushSegmentSnapshots(
        downloadId: Long,
        dirtySnapshots: ConcurrentHashMap<Int, SegmentProgressSnapshot>
    ) {
        if (dirtySnapshots.isEmpty()) return
        val keys = dirtySnapshots.keys().toList()
        for (key in keys) {
            val snap = dirtySnapshots.remove(key) ?: continue
            repository.updateSegmentProgress(
                downloadId = downloadId,
                segmentIndex = snap.segmentIndex,
                downloadedBytes = snap.downloadedBytes,
                network = snap.network,
                isComplete = snap.isComplete,
                speedBps = snap.speedBytesPerSec
            )
        }
    }

    private suspend fun runSegments(
        url: String,
        headers: DownloadRequestHeaders,
        strategy: DownloadFetchStrategy,
        segments: List<SegmentEntity>,
        supportsRanges: Boolean,
        threadCounter: AtomicInteger,
        totalDownloaded: AtomicLong,
        wifiDownloaded: AtomicLong,
        mobileDownloaded: AtomicLong,
        totalWindow: AtomicLong,
        wifiWindow: AtomicLong,
        mobileWindow: AtomicLong,
        dirtySegmentSnapshots: ConcurrentHashMap<Int, SegmentProgressSnapshot>,
        onResolvedMeta: (contentLength: Long, contentType: String?) -> Unit
    ) {
        coroutineScope {
            val tasks = segments.filterNot { it.isComplete }.map { segment ->
                async(Dispatchers.IO) {
                    downloadSegment(
                        url = url,
                        headers = headers,
                        strategy = strategy,
                        segment = segment,
                        supportsRanges = supportsRanges,
                        threadCounter = threadCounter,
                        onResolvedMeta = onResolvedMeta,
                        onSegmentStateUpdated = { snapshot ->
                            dirtySegmentSnapshots[snapshot.segmentIndex] = snapshot
                        },
                        onBytesRead = { source, bytes ->
                            totalDownloaded.addAndGet(bytes)
                            totalWindow.addAndGet(bytes)
                            networkManager.recordBytes(source, bytes)
                            when (source) {
                                NetworkSource.WIFI -> {
                                    wifiDownloaded.addAndGet(bytes)
                                    wifiWindow.addAndGet(bytes)
                                }
                                NetworkSource.MOBILE -> {
                                    mobileDownloaded.addAndGet(bytes)
                                    mobileWindow.addAndGet(bytes)
                                }
                                NetworkSource.DEFAULT -> {
                                    if (networkManager.telemetry.value.wifiAvailable) {
                                        wifiDownloaded.addAndGet(bytes)
                                        wifiWindow.addAndGet(bytes)
                                    } else {
                                        mobileDownloaded.addAndGet(bytes)
                                        mobileWindow.addAndGet(bytes)
                                    }
                                }
                            }
                        }
                    )
                }
            }
            tasks.awaitAll()
        }
    }

    private suspend fun downloadSegment(
        url: String,
        headers: DownloadRequestHeaders,
        strategy: DownloadFetchStrategy,
        segment: SegmentEntity,
        supportsRanges: Boolean,
        threadCounter: AtomicInteger,
        onResolvedMeta: (contentLength: Long, contentType: String?) -> Unit,
        onSegmentStateUpdated: (SegmentProgressSnapshot) -> Unit,
        onBytesRead: (NetworkSource, Long) -> Unit
    ) {
        val partFile = File(segment.tempFilePath)
        partFile.parentFile?.mkdirs()

        var downloaded = if (partFile.exists()) partFile.length() else 0L
        val expectedLen = segment.totalLength
        if (expectedLen > 0L && downloaded >= expectedLen) {
            onSegmentStateUpdated(
                SegmentProgressSnapshot(
                    segmentIndex = segment.segmentIndex,
                    downloadedBytes = expectedLen,
                    network = segment.networkSource,
                    isComplete = true,
                    speedBytesPerSec = 0L
                )
            )
            return
        }

        var attempt = 0
        val maxAttempts = if (strategy == DownloadFetchStrategy.FULL_RANGE) 6 else 2
        var lastFailedSource: NetworkSource? = null
        var lastError: Exception? = null

        threadCounter.incrementAndGet()
        updateCounters()
        try {
            while (attempt < maxAttempts) {
                val bound = networkManager.selectClientForSegment(
                    segmentIndex = segment.segmentIndex,
                    preferAlternateFrom = lastFailedSource
                )
                try {
                    val reqBuilder = Request.Builder()
                        .url(url)
                        .get()
                        .applyStrategyHeaders(url, headers, strategy)

                    if (supportsRanges && strategy == DownloadFetchStrategy.FULL_RANGE &&
                        segment.endByte >= segment.startByte
                    ) {
                        val rangeStart = segment.startByte + downloaded
                        reqBuilder.header("Accept-Encoding", "identity")
                        reqBuilder.header("Range", "bytes=$rangeStart-${segment.endByte}")
                    }

                    bound.client.newCall(reqBuilder.build()).execute().use { response ->
                        // Escalate immediately on 403/416/401 at 0 B (or any Range rejection) to next fallback strategy
                        if ((response.code == 403 || response.code == 416 || response.code == 401) &&
                            (supportsRanges || downloaded == 0L)
                        ) {
                            throw RangeRejectedException(response.code)
                        }
                        if (!response.isSuccessful && response.code != 206) {
                            throw IOException("HTTP ${response.code} on segment ${segment.segmentIndex}")
                        }
                        if (isHtmlResponse(response) && segment.segmentIndex == 0 && downloaded == 0L) {
                            throw HtmlLandingPageException(response.request.url.toString())
                        }
                        val isPartial = response.code == 206
                        if (supportsRanges && downloaded > 0L && !isPartial) {
                            downloaded = 0L
                        }
                        if (!supportsRanges && downloaded == 0L) {
                            val totalLen = response.header("Content-Length")?.toLongOrNull() ?: -1L
                            onResolvedMeta(totalLen, response.header("Content-Type"))
                        }

                        val body = response.body ?: throw IOException("Empty response body")
                        val append = supportsRanges && downloaded > 0L && isPartial
                        // High-throughput 128 KB read/write buffers eliminate syscall stalls under parallel 1080p loads
                        val buffer = ByteArray(IO_BUFFER_BYTES)
                        var lastSnapshotMs = System.currentTimeMillis()
                        var segWindowBytes = 0L
                        var lastSpeedTimeNs = System.nanoTime()

                        BufferedInputStream(body.byteStream(), IO_BUFFER_BYTES).use { input ->
                            BufferedOutputStream(FileOutputStream(partFile, append), IO_BUFFER_BYTES).use { output ->
                                while (true) {
                                    if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                                        throw CancellationException("Segment cancelled")
                                    }
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    val writeCount = if (expectedLen > 0L) {
                                        minOf(read.toLong(), expectedLen - downloaded).toInt()
                                    } else {
                                        read
                                    }
                                    if (writeCount <= 0) break

                                    output.write(buffer, 0, writeCount)
                                    downloaded += writeCount
                                    segWindowBytes += writeCount
                                    onBytesRead(bound.source, writeCount.toLong())

                                    // Write snapshot lock-free into memory (batched to Room by reporterJob)
                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastSnapshotMs >= PROGRESS_FLUSH_INTERVAL_MS) {
                                        val nowNs = System.nanoTime()
                                        val dtSec = ((nowNs - lastSpeedTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                        val segSpeed = (segWindowBytes / dtSec).toLong()
                                        segWindowBytes = 0L
                                        lastSpeedTimeNs = nowNs
                                        lastSnapshotMs = nowMs

                                        onSegmentStateUpdated(
                                            SegmentProgressSnapshot(
                                                segmentIndex = segment.segmentIndex,
                                                downloadedBytes = downloaded,
                                                network = bound.source,
                                                isComplete = false,
                                                speedBytesPerSec = segSpeed
                                            )
                                        )
                                    }

                                    if (expectedLen > 0L && downloaded >= expectedLen) break
                                }
                                output.flush()
                            }
                        }
                    }

                    if (expectedLen > 0L && downloaded < expectedLen) {
                        throw IOException("Incomplete segment ${segment.segmentIndex}: $downloaded / $expectedLen")
                    }

                    onSegmentStateUpdated(
                        SegmentProgressSnapshot(
                            segmentIndex = segment.segmentIndex,
                            downloadedBytes = downloaded,
                            network = bound.source,
                            isComplete = true,
                            speedBytesPerSec = 0L
                        )
                    )
                    return
                } catch (ce: CancellationException) {
                    onSegmentStateUpdated(
                        SegmentProgressSnapshot(
                            segmentIndex = segment.segmentIndex,
                            downloadedBytes = partFile.takeIf { it.exists() }?.length() ?: downloaded,
                            network = bound.source,
                            isComplete = false,
                            speedBytesPerSec = 0L
                        )
                    )
                    throw ce
                } catch (html: HtmlLandingPageException) {
                    throw html
                } catch (rejected: RangeRejectedException) {
                    throw rejected
                } catch (e: Exception) {
                    lastError = e
                    lastFailedSource = bound.source
                    attempt++
                    downloaded = if (partFile.exists()) partFile.length() else 0L
                    onSegmentStateUpdated(
                        SegmentProgressSnapshot(
                            segmentIndex = segment.segmentIndex,
                            downloadedBytes = downloaded,
                            network = bound.source,
                            isComplete = false,
                            speedBytesPerSec = 0L
                        )
                    )
                    if (attempt < maxAttempts) {
                        delay(350L * attempt)
                    }
                }
            }
            throw lastError ?: IOException("Segment ${segment.segmentIndex} failed after $maxAttempts attempts")
        } finally {
            threadCounter.decrementAndGet()
            updateCounters()
        }
    }

    private fun buildSegments(entity: DownloadEntity, dlDir: File, maxThreads: Int): List<SegmentEntity> {
        val total = entity.totalBytes
        if (!entity.supportsRanges || total <= 0L || total < MIN_MULTITHREAD_BYTES) {
            return listOf(
                SegmentEntity(
                    downloadId = entity.id,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = if (total > 0L) total - 1L else -1L,
                    downloadedBytes = 0L,
                    assignedNetwork = NetworkSource.DEFAULT.name,
                    isComplete = false,
                    tempFilePath = File(dlDir, "part_0.bin").absolutePath
                )
            )
        }

        val maxBySize = (total / MIN_SEGMENT_BYTES).toInt().coerceAtLeast(1)
        val threadCount = minOf(maxThreads, maxBySize).coerceIn(1, QuantumPreferences.MAX_THREADS)
        val chunkSize = total / threadCount

        return (0 until threadCount).map { index ->
            val start = index * chunkSize
            val end = if (index == threadCount - 1) total - 1L else ((index + 1) * chunkSize) - 1L
            SegmentEntity(
                downloadId = entity.id,
                segmentIndex = index,
                startByte = start,
                endByte = end,
                downloadedBytes = 0L,
                assignedNetwork = if (networkManager.telemetry.value.isAggregating && index % 3 == 2) {
                    NetworkSource.MOBILE.name
                } else {
                    NetworkSource.WIFI.name
                },
                isComplete = false,
                tempFilePath = File(dlDir, "part_$index.bin").absolutePath
            )
        }
    }

    /**
     * Attempt 4 (Final fallback): Direct Android HttpURLConnection stream so subtle OkHttp HTTP/2
     * TLS/ALPN fingerprinting never blocks signed Instagram/Facebook/TikTok CDN URLs.
     * Tries bare Chrome UA first, then retries once with Referer if 403 is returned.
     */
    private suspend fun downloadViaHttpUrlConnection(
        rawUrl: String,
        headers: DownloadRequestHeaders,
        segment: SegmentEntity,
        threadCounter: AtomicInteger,
        onResolvedMeta: (contentLength: Long, contentType: String?) -> Unit,
        onSegmentStateUpdated: (SegmentProgressSnapshot) -> Unit,
        onBytesRead: (NetworkSource, Long) -> Unit
    ) {
        val partFile = File(segment.tempFilePath)
        partFile.parentFile?.mkdirs()
        if (partFile.exists()) partFile.delete()

        val cleanUa = cleanMobileChromeUa(headers.userAgent)
        val fallbackReferer = resolveDefaultReferer(rawUrl, headers)
        val headerModes: List<String?> = if (fallbackReferer.isNullOrBlank()) {
            listOf(null)
        } else {
            listOf(null, fallbackReferer) // Bare UA + Accept: */* first, then Referer fallback
        }
        var lastError: Exception? = null
        var lastHttpCode: Int? = null

        threadCounter.incrementAndGet()
        updateCounters()
        try {
            val activeSource = if (networkManager.telemetry.value.wifiAvailable) {
                NetworkSource.WIFI
            } else {
                NetworkSource.MOBILE
            }

            for (refererValue in headerModes) {
                var currentUrl = VideoResolver.unescapeExtractedUrl(rawUrl)
                var redirects = 0
                var conn: HttpURLConnection? = null
                try {
                    while (redirects <= 6) {
                        val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 15_000
                            readTimeout = 30_000
                            instanceFollowRedirects = false
                            useCaches = false
                            setRequestProperty("User-Agent", cleanUa)
                            setRequestProperty("Accept", "*/*")
                            setRequestProperty("Connection", "close")
                            if (!refererValue.isNullOrBlank()) {
                                setRequestProperty("Referer", refererValue)
                            }
                        }
                        conn = connection
                        connection.connect()
                        val code = connection.responseCode

                        if (code in listOf(301, 302, 303, 307, 308)) {
                            val loc = connection.getHeaderField("Location")
                            connection.disconnect()
                            conn = null
                            if (loc.isNullOrBlank()) {
                                throw IOException("Redirect without Location header")
                            }
                            currentUrl = URL(URL(currentUrl), loc).toString()
                            redirects++
                            continue
                        }

                        if (code == 403 || code == 416 || code == 401) {
                            lastHttpCode = code
                            lastError = RangeRejectedException(code)
                            connection.disconnect()
                            conn = null
                            break
                        }

                        if (code !in 200..299) {
                            lastHttpCode = code
                            throw IOException("HTTP $code (HttpURLConnection)")
                        }

                        val rawType = connection.contentType?.substringBefore(';')?.trim()?.lowercase()
                        if (rawType == "text/html" || rawType == "application/xhtml+xml") {
                            throw HtmlLandingPageException(currentUrl)
                        }

                        val totalLen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            connection.contentLengthLong
                        } else {
                            connection.contentLength.toLong()
                        }
                        onResolvedMeta(totalLen, connection.contentType)

                        val buffer = ByteArray(IO_BUFFER_BYTES)
                        var downloaded = 0L
                        var lastSnapshotMs = System.currentTimeMillis()
                        var segWindowBytes = 0L
                        var lastSpeedTimeNs = System.nanoTime()

                        BufferedInputStream(connection.inputStream, IO_BUFFER_BYTES).use { input ->
                            BufferedOutputStream(FileOutputStream(partFile, false), IO_BUFFER_BYTES).use { output ->
                                while (true) {
                                    if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
                                        throw CancellationException("Fallback stream cancelled")
                                    }
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                    downloaded += read
                                    segWindowBytes += read
                                    onBytesRead(activeSource, read.toLong())

                                    val nowMs = System.currentTimeMillis()
                                    if (nowMs - lastSnapshotMs >= PROGRESS_FLUSH_INTERVAL_MS) {
                                        val nowNs = System.nanoTime()
                                        val dtSec = ((nowNs - lastSpeedTimeNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                        val segSpeed = (segWindowBytes / dtSec).toLong()
                                        segWindowBytes = 0L
                                        lastSpeedTimeNs = nowNs
                                        lastSnapshotMs = nowMs
                                        onSegmentStateUpdated(
                                            SegmentProgressSnapshot(
                                                segmentIndex = 0,
                                                downloadedBytes = downloaded,
                                                network = activeSource,
                                                isComplete = false,
                                                speedBytesPerSec = segSpeed
                                            )
                                        )
                                    }
                                }
                                output.flush()
                            }
                        }

                        if (downloaded <= 0L) {
                            throw IOException("Empty stream from HttpURLConnection")
                        }

                        onSegmentStateUpdated(
                            SegmentProgressSnapshot(
                                segmentIndex = 0,
                                downloadedBytes = downloaded,
                                network = activeSource,
                                isComplete = true,
                                speedBytesPerSec = 0L
                            )
                        )
                        return
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (html: HtmlLandingPageException) {
                    throw html
                } catch (e: Exception) {
                    lastError = e
                } finally {
                    runCatching { conn?.disconnect() }
                }
            }

            if (lastHttpCode != null) {
                throw RangeRejectedException(lastHttpCode)
            }
            throw lastError ?: IOException("HttpURLConnection fallback failed")
        } finally {
            threadCounter.decrementAndGet()
            updateCounters()
        }
    }

    private fun probeUrl(rawUrl: String, headers: DownloadRequestHeaders): ProbeResult {
        val cleanUrl = VideoResolver.unescapeExtractedUrl(rawUrl)
        val client = networkManager.getProbeClient().client
        var headRejectedCode: Int? = null

        // Step 1: HEAD probe — NEVER fail if CDN rejects HEAD with 403/405/400/401
        val headResult = runCatching {
            val headReq = Request.Builder()
                .url(cleanUrl)
                .head()
                .applyStrategyHeaders(cleanUrl, headers, DownloadFetchStrategy.FULL_RANGE)
                .build()
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    parseProbeResponse(resp, isRangeGet = false, fallbackHeaders = headers)
                } else {
                    if (resp.code == 403 || resp.code == 405 || resp.code == 400 || resp.code == 401) {
                        headRejectedCode = resp.code
                    }
                    null
                }
            }
        }.getOrNull()

        if (headResult != null && headResult.isHtmlPage) {
            return headResult.copy(headRejectedCode = headRejectedCode)
        }
        if (headResult != null && headResult.contentLength > 0L && headResult.supportsRanges) {
            return headResult.copy(headRejectedCode = headRejectedCode)
        }

        // Step 2: GET with Range: bytes=0-0 (Attempt 1 headers)
        val probeTarget = VideoResolver.unescapeExtractedUrl(headResult?.finalUrl ?: cleanUrl)
        val rangeProbeResult = runCatching {
            val rangeReq = Request.Builder()
                .url(probeTarget)
                .get()
                .header("Range", "bytes=0-0")
                .header("Accept-Encoding", "identity")
                .applyStrategyHeaders(probeTarget, headers, DownloadFetchStrategy.FULL_RANGE)
                .build()

            client.newCall(rangeReq).execute().use { resp ->
                if (resp.isSuccessful || resp.code == 206) {
                    Pair(parseProbeResponse(resp, isRangeGet = true, fallbackHeaders = headers), null as Int?)
                } else {
                    Pair(null as ProbeResult?, resp.code)
                }
            }
        }.getOrElse {
            Pair(null, 403)
        }

        rangeProbeResult.first?.let { okProbe ->
            return okProbe.copy(headRejectedCode = headRejectedCode)
        }

        val rangeProbeCode = rangeProbeResult.second ?: 403
        // NEVER abort at probe stage on 403/416/401/400/405 — cascade cleanly through Attempts 2 -> 3 -> 4!
        if (rangeProbeCode == 403 || rangeProbeCode == 416 || rangeProbeCode == 401 ||
            rangeProbeCode == 400 || rangeProbeCode == 405
        ) {
            val fallbackFileName = FormatUtils.extractSmartFileName(
                url = probeTarget,
                contentDisposition = headers.contentDisposition,
                mimeType = headers.mimeType
            )
            val fallbackMime = headers.mimeType
                ?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
                ?: guessMimeType(fallbackFileName)
            return ProbeResult(
                finalUrl = probeTarget,
                fileName = fallbackFileName,
                mimeType = fallbackMime,
                contentLength = -1L,
                supportsRanges = false,
                etag = null,
                lastModified = null,
                contentDisposition = headers.contentDisposition,
                isHtmlPage = false,
                preferredStrategy = DownloadFetchStrategy.SINGLE_GET_REFERER,
                headRejectedCode = headRejectedCode,
                initialRejectionCode = rangeProbeCode
            )
        }

        throw IOException("Server returned HTTP $rangeProbeCode")
    }

    private fun parseProbeResponse(
        response: Response,
        isRangeGet: Boolean,
        fallbackHeaders: DownloadRequestHeaders
    ): ProbeResult {
        val finalUrl = response.request.url.toString()
        val acceptRanges = response.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
        val contentRange = response.header("Content-Range")
        val contentLength = if (contentRange != null && contentRange.contains('/')) {
            contentRange.substringAfter('/').trim().toLongOrNull() ?: -1L
        } else {
            response.header("Content-Length")?.toLongOrNull() ?: fallbackHeaders.contentLength
        }
        val supportsRanges = acceptRanges || response.code == 206 || (isRangeGet && contentRange != null)
        val rawMime = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
        val contentDisposition = response.header("Content-Disposition") ?: fallbackHeaders.contentDisposition
        val isHtmlPage = isHtmlResponse(response) &&
            contentDisposition?.contains("attachment", ignoreCase = true) != true

        val fileName = FormatUtils.extractSmartFileName(
            url = finalUrl,
            contentDisposition = contentDisposition,
            mimeType = rawMime ?: fallbackHeaders.mimeType
        )
        val mime = rawMime?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: fallbackHeaders.mimeType?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: guessMimeType(fileName)

        return ProbeResult(
            finalUrl = finalUrl,
            fileName = fileName,
            mimeType = mime,
            contentLength = contentLength,
            supportsRanges = supportsRanges,
            etag = response.header("ETag"),
            lastModified = response.header("Last-Modified"),
            contentDisposition = contentDisposition,
            isHtmlPage = isHtmlPage
        )
    }

    private fun isHtmlResponse(response: Response): Boolean {
        val contentType = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase()
        return contentType == "text/html" || contentType == "application/xhtml+xml"
    }

    private fun resolveDefaultReferer(targetUrl: String, headers: DownloadRequestHeaders): String? {
        val host = runCatching { Uri.parse(targetUrl).host.orEmpty().lowercase() }.getOrDefault("")
        val isInstagramCdn = host.contains("cdninstagram.com") ||
            host.contains("fbcdn.net") ||
            host.contains("instagram.com")
        val isTikTokCdn = host.contains("tiktok.com") ||
            host.contains("tiktokcdn.com") ||
            host.contains("byteoversea.com") ||
            host.contains("ibytedtos.com") ||
            host.contains("musical.ly")
        val isFacebookCdn = host.contains("facebook.com") && !isInstagramCdn

        return when {
            isInstagramCdn -> headers.referer
                ?.takeIf { it.isNotBlank() && !it.contains("/embed/", ignoreCase = true) }
                ?: InstagramDirectExtractor.INSTAGRAM_REFERER
            isTikTokCdn -> headers.referer?.takeIf { it.isNotBlank() } ?: "https://www.tiktok.com/"
            isFacebookCdn -> headers.referer?.takeIf { it.isNotBlank() } ?: "https://www.facebook.com/"
            else -> headers.referer?.takeIf { it.isNotBlank() }
        }
    }

    private fun Request.Builder.applyStrategyHeaders(
        targetUrl: String,
        headers: DownloadRequestHeaders,
        strategy: DownloadFetchStrategy
    ): Request.Builder {
        val cleanedUa = cleanMobileChromeUa(headers.userAgent)
        header("User-Agent", cleanedUa)
        header("Accept", "*/*")

        if (strategy == DownloadFetchStrategy.SINGLE_GET_BARE) {
            // Attempt 3: NO Referer, NO Origin, NO Cookie — clean Chrome UA + Accept: */* only
            return this
        }

        val resolvedReferer = resolveDefaultReferer(targetUrl, headers)
        headers.cookie?.takeIf { it.isNotBlank() }?.let { header("Cookie", it) }
        resolvedReferer?.let { header("Referer", it) }

        if (strategy == DownloadFetchStrategy.FULL_RANGE) {
            val host = runCatching { Uri.parse(targetUrl).host.orEmpty().lowercase() }.getOrDefault("")
            val isInstagramCdn = host.contains("cdninstagram.com") ||
                host.contains("fbcdn.net") ||
                host.contains("instagram.com")
            val isTikTokCdn = host.contains("tiktok.com") ||
                host.contains("tiktokcdn.com") ||
                host.contains("byteoversea.com") ||
                host.contains("ibytedtos.com") ||
                host.contains("musical.ly")
            val isFacebookCdn = host.contains("facebook.com") && !isInstagramCdn

            val resolvedOrigin = when {
                isInstagramCdn -> headers.origin?.takeIf { it.isNotBlank() } ?: InstagramDirectExtractor.INSTAGRAM_ORIGIN
                isTikTokCdn -> headers.origin?.takeIf { it.isNotBlank() } ?: "https://www.tiktok.com"
                isFacebookCdn -> headers.origin?.takeIf { it.isNotBlank() } ?: "https://www.facebook.com"
                else -> headers.origin?.takeIf { it.isNotBlank() }
            }
            resolvedOrigin?.let { header("Origin", it) }
        }
        return this
    }

    private fun cleanMobileChromeUa(rawUa: String?): String {
        val candidate = rawUa?.trim().orEmpty()
        if (candidate.isBlank() || !candidate.contains("Chrome/", ignoreCase = true)) {
            return InstagramDirectExtractor.CHROME_USER_AGENT
        }
        var cleaned = candidate
            .replace("; wv", "", ignoreCase = true)
            .replace(";wv", "", ignoreCase = true)
            .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (!cleaned.contains("Mobile", ignoreCase = true)) {
            cleaned = InstagramDirectExtractor.CHROME_USER_AGENT
        }
        return cleaned
    }

    private fun mergeSegmentsToDownloads(
        fileName: String,
        mimeType: String,
        segments: List<SegmentEntity>
    ): Pair<String?, String?> {
        val uniqueName = FormatUtils.sanitizeFileName(fileName)
        val mergeBuffer = ByteArray(1024 * 1024) // 1 MB sequential merge buffer
        val relativeFolder = DownloadCategory.relativeDownloadsFolder(uniqueName, mimeType)

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, uniqueName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relativeFolder)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val itemUri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Unable to create entry in $relativeFolder/")

            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    BufferedOutputStream(out, 1024 * 1024).use { bos ->
                        for (seg in segments) {
                            FileInputStream(File(seg.tempFilePath)).use { fis ->
                                BufferedInputStream(fis, 1024 * 1024).use { bis ->
                                    while (true) {
                                        val read = bis.read(mergeBuffer)
                                        if (read == -1) break
                                        bos.write(mergeBuffer, 0, read)
                                    }
                                }
                            }
                        }
                        bos.flush()
                    }
                } ?: throw IOException("Unable to open Downloads output stream")

                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Pair("$relativeFolder/$uniqueName", itemUri.toString())
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val category = DownloadCategory.classifyFile(uniqueName, mimeType)
            val subPath = if (category == DownloadCategory.OTHER || category == DownloadCategory.ALL) {
                "Quantum"
            } else {
                "Quantum/${category.folderName}"
            }
            val baseTarget = if (publicDir != null && (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite()) {
                publicDir
            } else {
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
            }
            val targetDir = File(baseTarget, subPath).apply { mkdirs() }
            val outFile = createUniqueFile(targetDir, uniqueName)
            BufferedOutputStream(FileOutputStream(outFile), 1024 * 1024).use { bos ->
                for (seg in segments) {
                    FileInputStream(File(seg.tempFilePath)).use { fis ->
                        BufferedInputStream(fis, 1024 * 1024).use { bis ->
                            while (true) {
                                val read = bis.read(mergeBuffer)
                                if (read == -1) break
                                bos.write(mergeBuffer, 0, read)
                            }
                        }
                    }
                }
                bos.flush()
            }
            Pair(outFile.absolutePath, null)
        }
    }

    private fun createUniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun cleanupParts(downloadId: Long) {
        val dir = File(partsRootDir, "dl_$downloadId")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun updateCounters() {
        val totalThreads = activeThreadCounters.values.sumOf { it.get() }
        val activeCount = activeJobs.count { it.value.isActive }
        _totalActiveThreads.value = totalThreads
        _activeDownloadCount.value = activeCount
        _queuedDownloadCount.value = focusPendingQueue.size
    }

    companion object {
        private const val IO_BUFFER_BYTES = 128 * 1024          // 128 KB read/write buffer
        private const val PROGRESS_FLUSH_INTERVAL_MS = 280L     // Batched Room flush interval
        private const val MIN_MULTITHREAD_BYTES = 512L * 1024L  // 512 KB
        private const val MIN_SEGMENT_BYTES = 256L * 1024L      // 256 KB
    }
}
