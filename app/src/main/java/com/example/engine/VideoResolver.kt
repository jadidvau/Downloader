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
import com.example.data.DownloadRepository
import com.example.data.DownloadStatus
import com.example.data.FormatUtils
import com.example.data.NetworkSource
import org.json.JSONObject
import com.example.network.NetworkInterfaceManager
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import okhttp3.Request
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class VideoQualityOption(
    val id: String,
    val label: String,
    val resolutionBadge: String,
    val detailLine: String,
    val formatSelector: String,
    val targetExt: String,
    val approxSizeBytes: Long,
    val height: Int,
    val fps: Int,
    val isAudioOnly: Boolean = false,
    val directUrl: String? = null,
    val referer: String? = null,
    val origin: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null
)

data class PlaylistEntryItem(
    val id: String,
    val title: String,
    val url: String,
    val durationSeconds: Long = 0L
)

data class ResolvedVideoInfo(
    val sourceUrl: String,
    val title: String,
    val platformName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val qualities: List<VideoQualityOption>,
    val playlistEntries: List<PlaylistEntryItem> = emptyList(),
    val autoStartDirect: Boolean = false
) {
    val isPlaylist: Boolean get() = playlistEntries.isNotEmpty()

    val formattedDuration: String
        get() {
            if (durationSeconds <= 0L) return ""
            val hours = durationSeconds / 3600L
            val minutes = (durationSeconds % 3600L) / 60L
            val seconds = durationSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%d:%02d", minutes, seconds)
            }
        }
}

sealed interface VideoEngineInitState {
    data object Idle : VideoEngineInitState
    data object Initializing : VideoEngineInitState
    data object Ready : VideoEngineInitState
    data class Unavailable(val reason: String) : VideoEngineInitState
}

/**
 * Universal video platform resolver & merger powered by yt-dlp + FFmpeg (youtubedl-android).
 * Supports YouTube, Instagram, TikTok, Facebook, X/Twitter, Reddit, Vimeo, and 1,000+ extractors.
 */
class VideoResolver(
    context: Context,
    private val repository: DownloadRepository,
    private val networkManager: NetworkInterfaceManager,
    private val dataUsageTracker: DataUsageTracker
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val tempRootDir = File(appContext.filesDir, "quantum_ytdlp").apply { mkdirs() }

    private val _initState = MutableStateFlow<VideoEngineInitState>(VideoEngineInitState.Idle)
    val initState: StateFlow<VideoEngineInitState> = _initState.asStateFlow()

    private val activeProcesses = ConcurrentHashMap<Long, String>()
    private val cancelledFlags = ConcurrentHashMap<Long, AtomicBoolean>()

    fun isActiveVideoDownload(downloadId: Long): Boolean = activeProcesses.containsKey(downloadId)

    fun initializeAsync() {
        if (_initState.value is VideoEngineInitState.Ready ||
            _initState.value is VideoEngineInitState.Initializing
        ) {
            return
        }
        scope.launch {
            ensureInitialized()
        }
    }

    suspend fun ensureInitialized(): Result<Unit> = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (_initState.value is VideoEngineInitState.Ready) {
                return@withLock Result.success(Unit)
            }
            _initState.value = VideoEngineInitState.Initializing
            runCatching {
                YoutubeDL.getInstance().init(appContext)
                FFmpeg.getInstance().init(appContext)
                _initState.value = VideoEngineInitState.Ready
            }.onFailure { err ->
                val message = err.message ?: "Video engine unavailable on this device architecture"
                _initState.value = VideoEngineInitState.Unavailable(message)
            }
        }
    }

    suspend fun updateVideoEngine(): Result<String> = withContext(Dispatchers.IO) {
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }
        runCatching {
            val binaryFile = findYtDlpBinaryFile()
            if (binaryFile != null) {
                downloadDirectYtDlpBinary(binaryFile)
                "Video engine (yt-dlp nightly) updated successfully"
            } else {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel.NIGHTLY
                )
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "Video engine (yt-dlp) updated to latest release"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Video engine (yt-dlp) is already up to date"
                    else -> "Video engine check finished"
                }
            }
        }.recoverCatching { err ->
            // Fallback to built-in nightly channel if direct CDN download encounters a transient error
            val fallbackStatus = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(
                    appContext,
                    YoutubeDL.UpdateChannel.NIGHTLY
                )
            }.getOrNull()
            if (fallbackStatus == YoutubeDL.UpdateStatus.DONE) {
                "Video engine (yt-dlp) updated to latest nightly"
            } else if (fallbackStatus == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE) {
                "Video engine (yt-dlp) is already up to date"
            } else {
                throw IOException("Unable to update yt-dlp right now (${err.message?.take(80) ?: "network error"})")
            }
        }
    }

    private fun findYtDlpBinaryFile(): File? {
        val candidates = listOf(
            File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp"),
            File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp"),
            File(appContext.filesDir, "youtubedl-android/yt-dlp/yt-dlp"),
            File(appContext.filesDir, "youtubedl-android/yt-dlp")
        )
        candidates.firstOrNull { it.exists() && it.isFile }?.let { return it }
        val targetDir = File(appContext.noBackupFilesDir, "youtubedl-android/yt-dlp")
        if (targetDir.exists() && targetDir.isDirectory) {
            return File(targetDir, "yt-dlp")
        }
        return null
    }

    private fun downloadDirectYtDlpBinary(destination: File) {
        val client = networkManager.getProbeClient().client
        val request = Request.Builder()
            .url(YT_DLP_NIGHTLY_DIRECT_URL)
            .get()
            .header("User-Agent", InstagramDirectExtractor.CHROME_USER_AGENT)
            .header("Accept", "application/octet-stream,*/*")
            .build()

        val tempFile = File(destination.parentFile ?: appContext.cacheDir, "${destination.name}.tmp")
        if (tempFile.exists()) tempFile.delete()
        destination.parentFile?.mkdirs()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} downloading yt-dlp nightly")
            }
            val body = response.body ?: throw IOException("Empty yt-dlp download response")
            val buffer = ByteArray(128 * 1024)
            var totalRead = 0L
            BufferedInputStream(body.byteStream(), 128 * 1024).use { input ->
                BufferedOutputStream(FileOutputStream(tempFile), 128 * 1024).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalRead += read
                    }
                    output.flush()
                }
            }
            // Sanity check: genuine yt-dlp zipapp binary is > 1 MB
            if (totalRead < 1_000_000L) {
                tempFile.delete()
                throw IOException("Downloaded yt-dlp binary was incomplete ($totalRead bytes)")
            }
        }

        if (destination.exists()) destination.delete()
        if (!tempFile.renameTo(destination)) {
            tempFile.copyTo(destination, overwrite = true)
            tempFile.delete()
        }
        destination.setExecutable(true, false)
    }

    suspend fun fetchVideoInfo(
        url: String,
        onStageChanged: ((String) -> Unit)? = null
    ): Result<ResolvedVideoInfo> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()

        // Special 3-step NO-LOGIN priority chain for Instagram Reels & Posts
        if (InstagramDirectExtractor.isInstagramMediaUrl(cleanUrl)) {
            return@withContext resolveInstagramWithoutLogin(cleanUrl, onStageChanged)
        }

        onStageChanged?.invoke("Resolving video formats via yt-dlp...")
        ensureInitialized().getOrElse { return@withContext Result.failure(it) }

        runCatching {
            if (looksLikePlaylistUrl(cleanUrl)) {
                val playlistInfo = runCatching { fetchPlaylistInfo(cleanUrl) }.getOrNull()
                if (playlistInfo != null && playlistInfo.playlistEntries.size > 1) {
                    return@runCatching playlistInfo
                }
            }

            val request = YoutubeDLRequest(cleanUrl).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--user-agent", InstagramDirectExtractor.CHROME_USER_AGENT)
            }
            val info: VideoInfo = YoutubeDL.getInstance().getInfo(request)
            val title = info.title?.takeIf { it.isNotBlank() } ?: "Quantum Video"
            val platform = formatPlatformName(info.extractor, cleanUrl)
            val durationSec = info.duration.toLong().coerceAtLeast(0L)
            val qualities = buildQualityOptions(info.formats.orEmpty(), durationSec)

            if (qualities.isEmpty()) {
                throw IOException("No downloadable video or audio streams found")
            }

            ResolvedVideoInfo(
                sourceUrl = cleanUrl,
                title = title,
                platformName = platform,
                thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                durationSeconds = durationSec,
                qualities = qualities
            )
        }.recoverCatching { err ->
            throw IOException(sanitizeExtractorError(err.message, isInstagram = false))
        }
    }

    /**
     * Exact 3-step NO-LOGIN extraction order for public Instagram Reels/Posts:
     * 1. Direct OkHttp public embed (`/embed/captioned/`) regex extractor (FASTEST, no yt-dlp init needed!)
     * 2. Clean `yt-dlp` fallback with query params stripped and Chrome User-Agent
     * 3. Silent offscreen WebView request sniffer (11s timeout, captures `.mp4` from CDN)
     */
    private suspend fun resolveInstagramWithoutLogin(
        rawUrl: String,
        onStageChanged: ((String) -> Unit)?
    ): Result<ResolvedVideoInfo> {
        // Step 1: FASTEST — Public embed HTML + MP4 regex (runs BEFORE yt-dlp!)
        onStageChanged?.invoke("Fetching public Instagram embed (no login)...")
        val embedResult = runCatching {
            InstagramDirectExtractor.extractViaPublicEmbed(
                url = rawUrl,
                client = networkManager.getProbeClient().client
            )
        }.getOrNull()

        if (embedResult != null) {
            return Result.success(buildInstagramDirectInfo(rawUrl, embedResult))
        }

        // Step 2: Clean yt-dlp fallback (strip tracking query params + Chrome UA)
        onStageChanged?.invoke("Trying backup extractor...")
        val canonicalUrl = InstagramDirectExtractor.buildCleanCanonicalUrl(rawUrl)
        val ytDlpInfo = runCatching {
            ensureInitialized().getOrThrow()
            val request = YoutubeDLRequest(canonicalUrl).apply {
                addOption("--no-playlist")
                addOption("--no-warnings")
                addOption("--user-agent", InstagramDirectExtractor.CHROME_USER_AGENT)
            }
            val info: VideoInfo = YoutubeDL.getInstance().getInfo(request)
            val title = info.title?.takeIf { it.isNotBlank() } ?: "Instagram_Video"
            val durationSec = info.duration.toLong().coerceAtLeast(0L)
            val qualities = buildQualityOptions(info.formats.orEmpty(), durationSec)
            if (qualities.isEmpty()) null else ResolvedVideoInfo(
                sourceUrl = canonicalUrl,
                title = title,
                platformName = "Instagram",
                thumbnailUrl = info.thumbnail?.takeIf { it.isNotBlank() },
                durationSeconds = durationSec,
                qualities = qualities
            )
        }.getOrNull()

        if (ytDlpInfo != null) {
            return Result.success(ytDlpInfo)
        }

        // Step 3: Silent offscreen WebView request sniffer (still NO login!)
        onStageChanged?.invoke("Sniffing video stream (no login)...")
        val sniffResult = InstagramDirectExtractor.sniffViaHiddenWebView(
            context = appContext,
            url = rawUrl
        )
        if (sniffResult != null) {
            return Result.success(buildInstagramDirectInfo(rawUrl, sniffResult))
        }

        return Result.failure(
            IOException(
                "Could not extract this Instagram video without login. It may be private or temporarily restricted — tap 'Open in Quantum Browser' to intercept it directly."
            )
        )
    }

    private fun buildInstagramDirectInfo(
        sourceUrl: String,
        result: InstagramDirectResult
    ): ResolvedVideoInfo {
        val cleanDirectUrl = unescapeExtractedUrl(result.mp4Url)
        val option = VideoQualityOption(
            id = "ig_original_hd",
            label = "Original HD (MP4)",
            resolutionBadge = "HD",
            detailLine = if (result.viaSniffer) {
                "Direct CDN stream • Multi-threaded"
            } else {
                "Public embed MP4 • Multi-threaded"
            },
            formatSelector = "best",
            targetExt = "mp4",
            approxSizeBytes = 0L,
            height = 1080,
            fps = 0,
            isAudioOnly = false,
            directUrl = cleanDirectUrl,
            referer = result.referer,
            origin = result.origin,
            userAgent = result.userAgent,
            cookie = result.cookie?.takeIf { it.isNotBlank() }
        )
        return ResolvedVideoInfo(
            sourceUrl = sourceUrl,
            title = result.title,
            platformName = "Instagram",
            thumbnailUrl = null,
            durationSeconds = 0L,
            qualities = listOf(option),
            autoStartDirect = true
        )
    }

    private fun sanitizeExtractorError(rawMessage: String?, isInstagram: Boolean): String {
        val raw = rawMessage?.trim().orEmpty()
        if (raw.isBlank()) {
            return "Unable to extract video formats from this link"
        }
        val lower = raw.lowercase(Locale.US)
        if (isInstagram || lower.contains("--cookies-from-browser") || lower.contains("use --cookies")) {
            return if (isInstagram) {
                "This Instagram post appears private or temporarily restricted. Open it in Quantum Browser to intercept the video directly."
            } else {
                "This video requires sign-in or is temporarily rate-limited. Try opening it in Quantum Browser to download directly."
            }
        }
        return raw.lineSequence()
            .firstOrNull { it.isNotBlank() }
            ?.removePrefix("ERROR:")
            ?.trim()
            ?.take(180)
            ?: "Unable to extract video formats from this link"
    }

    private fun fetchPlaylistInfo(url: String): ResolvedVideoInfo? {
        val request = YoutubeDLRequest(url).apply {
            addOption("--flat-playlist")
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--playlist-end", "50")
        }
        val response = YoutubeDL.getInstance().execute(request)
        val rawJson = response.out?.trim().orEmpty()
        if (rawJson.isBlank() || !rawJson.startsWith("{")) return null

        val root = JSONObject(rawJson)
        val entriesArray = root.optJSONArray("entries") ?: return null
        val entries = mutableListOf<PlaylistEntryItem>()
        for (i in 0 until entriesArray.length()) {
            val item = entriesArray.optJSONObject(i) ?: continue
            val rawId = item.optString("id").orEmpty()
            val rawTitle = item.optString("title").takeIf { it.isNotBlank() } ?: "Track ${i + 1}"
            val entryUrl = item.optString("url").takeIf { it.startsWith("http") }
                ?: item.optString("webpage_url").takeIf { it.startsWith("http") }
                ?: if (rawId.isNotBlank() && url.contains("youtu", ignoreCase = true)) {
                    "https://www.youtube.com/watch?v=$rawId"
                } else {
                    ""
                }
            if (entryUrl.isNotBlank()) {
                entries.add(
                    PlaylistEntryItem(
                        id = rawId.ifBlank { "entry_$i" },
                        title = rawTitle,
                        url = entryUrl,
                        durationSeconds = item.optLong("duration", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }
        if (entries.isEmpty()) return null

        val playlistTitle = root.optString("title").takeIf { it.isNotBlank() } ?: "Quantum Playlist"
        val platform = formatPlatformName(root.optString("extractor"), url)
        val defaultQualities = listOf(
            VideoQualityOption(
                id = "playlist_1080",
                label = "1080p",
                resolutionBadge = "FHD",
                detailLine = "MP4 • Best up to 1080p per item",
                formatSelector = "bestvideo[height<=1080]+bestaudio/best[height<=1080]",
                targetExt = "mp4",
                approxSizeBytes = 0L,
                height = 1080,
                fps = 0,
                isAudioOnly = false
            ),
            VideoQualityOption(
                id = "playlist_720",
                label = "720p",
                resolutionBadge = "HD",
                detailLine = "MP4 • Best up to 720p per item",
                formatSelector = "bestvideo[height<=720]+bestaudio/best[height<=720]",
                targetExt = "mp4",
                approxSizeBytes = 0L,
                height = 720,
                fps = 0,
                isAudioOnly = false
            ),
            VideoQualityOption(
                id = "playlist_480",
                label = "480p",
                resolutionBadge = "SD",
                detailLine = "MP4 • Data saver per item",
                formatSelector = "bestvideo[height<=480]+bestaudio/best[height<=480]",
                targetExt = "mp4",
                approxSizeBytes = 0L,
                height = 480,
                fps = 0,
                isAudioOnly = false
            ),
            VideoQualityOption(
                id = "playlist_mp3",
                label = "Audio Only",
                resolutionBadge = "MP3",
                detailLine = "MP3 Audio • High bitrate",
                formatSelector = "bestaudio/best",
                targetExt = "mp3",
                approxSizeBytes = 0L,
                height = 0,
                fps = 0,
                isAudioOnly = true
            )
        )

        return ResolvedVideoInfo(
            sourceUrl = url,
            title = playlistTitle,
            platformName = platform,
            thumbnailUrl = null,
            durationSeconds = entries.sumOf { it.durationSeconds },
            qualities = defaultQualities,
            playlistEntries = entries
        )
    }

    suspend fun startPlaylistDownload(
        playlistInfo: ResolvedVideoInfo,
        entries: List<PlaylistEntryItem>,
        option: VideoQualityOption
    ): List<Long> = withContext(Dispatchers.IO) {
        val ids = mutableListOf<Long>()
        entries.forEach { entry ->
            val entryInfo = ResolvedVideoInfo(
                sourceUrl = entry.url,
                title = entry.title,
                platformName = playlistInfo.platformName,
                thumbnailUrl = null,
                durationSeconds = entry.durationSeconds,
                qualities = listOf(option)
            )
            ids.add(startVideoDownload(entryInfo, option))
        }
        ids
    }

    suspend fun startVideoDownload(
        videoInfo: ResolvedVideoInfo,
        option: VideoQualityOption
    ): Long = withContext(Dispatchers.IO) {
        val baseTitle = FormatUtils.sanitizeFileName(videoInfo.title).take(80)
        val initialExt = option.targetExt
        val fileName = if (option.isAudioOnly) {
            "${baseTitle}.$initialExt"
        } else {
            val tag = if (option.height > 0) "${option.height}p" else "best"
            "${baseTitle}_$tag.$initialExt"
        }
        val mime = guessMimeType(fileName)

        val entity = DownloadEntity(
            url = videoInfo.sourceUrl,
            finalUrl = videoInfo.sourceUrl,
            fileName = fileName,
            mimeType = mime,
            totalBytes = option.approxSizeBytes.takeIf { it > 0L } ?: -1L,
            status = DownloadStatus.PROBING.name,
            supportsRanges = false,
            threadCount = 1,
            activeThreads = 1
        )
        val downloadId = repository.insertDownload(entity)
        val processId = "quantum_ytdlp_$downloadId"
        val cancelFlag = AtomicBoolean(false)

        activeProcesses[downloadId] = processId
        cancelledFlags[downloadId] = cancelFlag

        scope.launch {
            executeYtDlpTask(
                downloadId = downloadId,
                processId = processId,
                cancelFlag = cancelFlag,
                videoInfo = videoInfo,
                option = option,
                initialFileName = fileName
            )
        }
        downloadId
    }

    fun cancelVideoDownload(downloadId: Long): Boolean {
        val processId = activeProcesses[downloadId] ?: return false
        cancelledFlags[downloadId]?.set(true)
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
        scope.launch {
            dataUsageTracker.flushNow()
            repository.updateStatus(downloadId, DownloadStatus.CANCELLED)
            cleanupTempDir(downloadId)
        }
        return true
    }

    private suspend fun executeYtDlpTask(
        downloadId: Long,
        processId: String,
        cancelFlag: AtomicBoolean,
        videoInfo: ResolvedVideoInfo,
        option: VideoQualityOption,
        initialFileName: String
    ) {
        val workDir = File(tempRootDir, "dl_$downloadId").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val lastReportedBytes = AtomicLong(0L)
        val wifiAccum = AtomicLong(0L)
        val mobileAccum = AtomicLong(0L)
        val lastFlushMs = AtomicLong(0L)
        val approxTotal = AtomicLong(option.approxSizeBytes.coerceAtLeast(0L))

        try {
            ensureInitialized().getOrThrow()
            repository.updateStatus(downloadId, DownloadStatus.DOWNLOADING)

            val safeStem = FormatUtils.sanitizeFileName(videoInfo.title).take(75)
                .ifBlank { "quantum_video_$downloadId" }
            val outputTemplate = File(workDir, "$safeStem.%(ext)s").absolutePath

            val request = YoutubeDLRequest(videoInfo.sourceUrl).apply {
                addOption("--no-playlist")
                addOption("--no-mtime")
                addOption("--newline")
                addOption("-o", outputTemplate)
                addOption("-f", option.formatSelector)
                if (option.isAudioOnly) {
                    addOption("-x")
                    addOption("--audio-format", "mp3")
                    addOption("--audio-quality", "0")
                } else {
                    addOption("--merge-output-format", "mp4")
                }
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                if (cancelFlag.get()) return@execute

                val parsedTotal = parseTotalBytesFromLine(line)
                if (parsedTotal > 0L) {
                    approxTotal.set(parsedTotal)
                }
                val speedBps = parseSpeedBytesPerSec(line)
                val currentTotal = approxTotal.get()

                val pct = progress.coerceIn(0f, 100f)
                val estimatedDownloaded = if (currentTotal > 0L && pct > 0f) {
                    (currentTotal * (pct / 100.0)).toLong().coerceAtMost(currentTotal)
                } else {
                    0L
                }

                val prevBytes = lastReportedBytes.get()
                val delta = if (estimatedDownloaded > prevBytes) {
                    lastReportedBytes.set(estimatedDownloaded)
                    estimatedDownloaded - prevBytes
                } else {
                    0L
                }

                val activeSource = activeNetworkSource()
                if (delta > 0L) {
                    networkManager.recordBytes(activeSource, delta)
                    if (activeSource == NetworkSource.MOBILE) {
                        mobileAccum.addAndGet(delta)
                    } else {
                        wifiAccum.addAndGet(delta)
                    }
                }

                val now = System.currentTimeMillis()
                val prevFlush = lastFlushMs.get()
                if (now - prevFlush >= PROGRESS_FLUSH_MS || pct >= 100f) {
                    lastFlushMs.set(now)
                    val safeSpeed = if (speedBps > 0L) {
                        speedBps
                    } else if (etaInSeconds > 0L && currentTotal > estimatedDownloaded) {
                        (currentTotal - estimatedDownloaded) / etaInSeconds
                    } else {
                        0L
                    }
                    scope.launch {
                        if (cancelFlag.get()) return@launch
                        val currentEntity = repository.getDownload(downloadId)
                        if (currentEntity != null && currentEntity.totalBytes != currentTotal && currentTotal > 0L) {
                            repository.updateDownload(
                                currentEntity.copy(
                                    totalBytes = currentTotal,
                                    downloadedBytes = maxOf(estimatedDownloaded, currentEntity.downloadedBytes),
                                    wifiBytes = wifiAccum.get(),
                                    mobileBytes = mobileAccum.get(),
                                    speedBytesPerSec = safeSpeed,
                                    wifiSpeedBytesPerSec = if (activeSource == NetworkSource.MOBILE) 0L else safeSpeed,
                                    mobileSpeedBytesPerSec = if (activeSource == NetworkSource.MOBILE) safeSpeed else 0L,
                                    activeThreads = 1,
                                    updatedAt = now
                                )
                            )
                        } else {
                            repository.updateProgress(
                                id = downloadId,
                                downloadedBytes = maxOf(estimatedDownloaded, lastReportedBytes.get()),
                                wifiBytes = wifiAccum.get(),
                                mobileBytes = mobileAccum.get(),
                                speedBps = safeSpeed,
                                wifiSpeedBps = if (activeSource == NetworkSource.MOBILE) 0L else safeSpeed,
                                mobileSpeedBps = if (activeSource == NetworkSource.MOBILE) safeSpeed else 0L,
                                activeThreads = 1
                            )
                        }
                    }
                }
            }

            if (cancelFlag.get()) {
                throw CancellationException("Download cancelled")
            }

            repository.updateStatus(downloadId, DownloadStatus.MERGING)
            val outputFile = findMergedOutputFile(workDir)
                ?: throw IOException("Merged output file not found after download")
            val finalSize = outputFile.length()
            if (finalSize <= 0L) {
                throw IOException("Output file is empty")
            }

            // Capture any remaining delta between yt-dlp's estimated size and the real merged file size
            val unaccounted = (finalSize - lastReportedBytes.get()).coerceAtLeast(0L)
            if (unaccounted > 0L) {
                val activeSource = activeNetworkSource()
                networkManager.recordBytes(activeSource, unaccounted)
            }

            val finalName = FormatUtils.sanitizeFileName(outputFile.name.ifBlank { initialFileName })
            val finalMime = guessMimeType(finalName)
            val (savedPath, contentUri) = copyFileToDownloads(outputFile, finalName, finalMime)

            val existing = repository.getDownload(downloadId)
            if (existing != null) {
                repository.updateDownload(
                    existing.copy(
                        fileName = finalName,
                        mimeType = finalMime,
                        totalBytes = finalSize,
                        downloadedBytes = finalSize
                    )
                )
            }
            repository.markCompleted(
                id = downloadId,
                totalBytes = finalSize,
                savedPath = savedPath,
                contentUri = contentUri
            )
            dataUsageTracker.flushNow()
        } catch (_: CancellationException) {
            dataUsageTracker.flushNow()
            repository.updateStatus(downloadId, DownloadStatus.CANCELLED)
        } catch (e: Exception) {
            dataUsageTracker.flushNow()
            if (cancelFlag.get()) {
                repository.updateStatus(downloadId, DownloadStatus.CANCELLED)
            } else {
                repository.updateStatus(
                    id = downloadId,
                    status = DownloadStatus.FAILED,
                    errorMessage = e.message?.take(180) ?: "Video extraction failed"
                )
            }
        } finally {
            activeProcesses.remove(downloadId)
            cancelledFlags.remove(downloadId)
            cleanupTempDir(downloadId)
        }
    }

    private fun buildQualityOptions(
        formats: List<VideoFormat>,
        durationSec: Long
    ): List<VideoQualityOption> {
        val videoFormats = formats.filter { fmt ->
            val vcodec = fmt.vcodec ?: "none"
            fmt.height > 0 && vcodec != "none"
        }
        val audioFormats = formats.filter { fmt ->
            val vcodec = fmt.vcodec ?: "none"
            val acodec = fmt.acodec ?: "none"
            (vcodec == "none" || vcodec.isBlank()) && acodec != "none"
        }

        val bestAudioSize = audioFormats
            .mapNotNull { estimateFormatBytes(it, durationSec).takeIf { size -> size > 0L } }
            .maxOrNull() ?: if (durationSec > 0L) durationSec * 16_000L else 0L // ~128 kbps fallback

        val groupedByHeight = videoFormats.groupBy { it.height }
        val sortedHeights = groupedByHeight.keys.sortedDescending()

        val options = mutableListOf<VideoQualityOption>()
        for (height in sortedHeights) {
            val candidates = groupedByHeight[height].orEmpty()
            val best = candidates.maxWithOrNull(
                compareBy<VideoFormat>(
                    { if (it.ext.equals("mp4", ignoreCase = true)) 1 else 0 },
                    { it.fps },
                    { estimateFormatBytes(it, durationSec) }
                )
            ) ?: continue

            val needsAudioMerge = (best.acodec.isNullOrBlank() || best.acodec == "none")
            val videoSize = estimateFormatBytes(best, durationSec)
            val totalSize = if (videoSize > 0L) {
                videoSize + if (needsAudioMerge) bestAudioSize else 0L
            } else {
                0L
            }

            val fpsInt = best.fps.toInt().coerceAtLeast(0)
            val fpsTag = if (fpsInt >= 50) " ${fpsInt}fps" else ""
            val resBadge = when {
                height >= 2160 -> "4K"
                height >= 1440 -> "2K"
                height >= 1080 -> "FHD"
                height >= 720 -> "HD"
                else -> "SD"
            }
            val sizeLabel = if (totalSize > 0L) "~${FormatUtils.formatBytes(totalSize)}" else "Auto size"
            options.add(
                VideoQualityOption(
                    id = "video_${height}_${fpsInt}",
                    label = "${height}p$fpsTag",
                    resolutionBadge = resBadge,
                    detailLine = "MP4 • $sizeLabel",
                    formatSelector = "bestvideo[height<=$height]+bestaudio/best[height<=$height]",
                    targetExt = "mp4",
                    approxSizeBytes = totalSize,
                    height = height,
                    fps = fpsInt,
                    isAudioOnly = false
                )
            )
        }

        // If a platform returns only a single combined stream without explicit heights, offer Best Video
        if (options.isEmpty() && formats.any { it.vcodec != "none" }) {
            options.add(
                VideoQualityOption(
                    id = "video_best",
                    label = "Best Available",
                    resolutionBadge = "HD",
                    detailLine = "MP4 • Auto quality",
                    formatSelector = "bestvideo+bestaudio/best",
                    targetExt = "mp4",
                    approxSizeBytes = 0L,
                    height = 0,
                    fps = 0,
                    isAudioOnly = false
                )
            )
        }

        // Always provide an Audio Only (MP3) extraction option via FFmpeg
        val audioSizeLabel = if (bestAudioSize > 0L) "~${FormatUtils.formatBytes(bestAudioSize)}" else "High bitrate"
        options.add(
            VideoQualityOption(
                id = "audio_mp3",
                label = "Audio Only",
                resolutionBadge = "MP3",
                detailLine = "MP3 Audio • $audioSizeLabel",
                formatSelector = "bestaudio/best",
                targetExt = "mp3",
                approxSizeBytes = bestAudioSize,
                height = 0,
                fps = 0,
                isAudioOnly = true
            )
        )

        return options
    }

    private fun estimateFormatBytes(format: VideoFormat, durationSec: Long): Long {
        if (format.fileSize > 0L) return format.fileSize
        if (format.fileSizeApproximate > 0L) return format.fileSizeApproximate
        if (durationSec > 0L) {
            val kbps = if (format.tbr > 0.0) format.tbr else format.abr
            if (kbps > 0.0) {
                return ((kbps * 1000.0 / 8.0) * durationSec).toLong()
            }
        }
        return 0L
    }

    private fun activeNetworkSource(): NetworkSource {
        val t = networkManager.telemetry.value
        return when {
            t.wifiActive -> NetworkSource.WIFI
            t.mobileActive -> NetworkSource.MOBILE
            else -> NetworkSource.DEFAULT
        }
    }

    private fun findMergedOutputFile(dir: File): File? {
        return dir.listFiles()
            ?.filter { file ->
                file.isFile &&
                    !file.name.endsWith(".part", ignoreCase = true) &&
                    !file.name.endsWith(".ytdl", ignoreCase = true) &&
                    !file.name.endsWith(".temp", ignoreCase = true)
            }
            ?.maxByOrNull { it.length() }
    }

    private fun copyFileToDownloads(
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Pair<String?, String?> {
        val buffer = ByteArray(1024 * 1024)
        val relativeFolder = DownloadCategory.relativeDownloadsFolder(fileName, mimeType)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, relativeFolder)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val itemUri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Unable to create file in $relativeFolder/")
            try {
                resolver.openOutputStream(itemUri)?.use { out ->
                    BufferedOutputStream(out, 1024 * 1024).use { bos ->
                        BufferedInputStream(FileInputStream(sourceFile), 1024 * 1024).use { bis ->
                            while (true) {
                                val read = bis.read(buffer)
                                if (read == -1) break
                                bos.write(buffer, 0, read)
                            }
                        }
                        bos.flush()
                    }
                } ?: throw IOException("Unable to open Downloads output stream")
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(itemUri, values, null, null)
                Pair("$relativeFolder/$fileName", itemUri.toString())
            } catch (e: Exception) {
                resolver.delete(itemUri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val publicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val category = DownloadCategory.classifyFile(fileName, mimeType)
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
            var outFile = File(targetDir, fileName)
            if (outFile.exists()) {
                val dot = fileName.lastIndexOf('.')
                val base = if (dot > 0) fileName.substring(0, dot) else fileName
                val ext = if (dot > 0) fileName.substring(dot) else ""
                var idx = 1
                while (outFile.exists()) {
                    outFile = File(targetDir, "${base}_($idx)$ext")
                    idx++
                }
            }
            BufferedOutputStream(FileOutputStream(outFile), 1024 * 1024).use { bos ->
                BufferedInputStream(FileInputStream(sourceFile), 1024 * 1024).use { bis ->
                    while (true) {
                        val read = bis.read(buffer)
                        if (read == -1) break
                        bos.write(buffer, 0, read)
                    }
                }
                bos.flush()
            }
            Pair(outFile.absolutePath, null)
        }
    }

    private fun parseTotalBytesFromLine(line: String?): Long {
        if (line.isNullOrBlank()) return 0L
        val match = TOTAL_SIZE_REGEX.find(line) ?: return 0L
        val num = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = match.groupValues[2].uppercase(Locale.US)
        return scaleUnitToBytes(num, unit)
    }

    private fun parseSpeedBytesPerSec(line: String?): Long {
        if (line.isNullOrBlank()) return 0L
        val match = SPEED_REGEX.find(line) ?: return 0L
        val num = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = match.groupValues[2].uppercase(Locale.US)
        return scaleUnitToBytes(num, unit)
    }

    private fun scaleUnitToBytes(value: Double, unit: String): Long {
        val multiplier = when (unit) {
            "B" -> 1.0
            "KIB" -> 1024.0
            "KB" -> 1000.0
            "MIB" -> 1024.0 * 1024.0
            "MB" -> 1000.0 * 1000.0
            "GIB" -> 1024.0 * 1024.0 * 1024.0
            "GB" -> 1000.0 * 1000.0 * 1000.0
            else -> 1.0
        }
        return (value * multiplier).toLong()
    }

    private fun cleanupTempDir(downloadId: Long) {
        val dir = File(tempRootDir, "dl_$downloadId")
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext == "mp3") return "audio/mpeg"
        if (ext == "mp4") return "video/mp4"
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    private fun formatPlatformName(extractor: String?, url: String): String {
        val ext = extractor?.lowercase(Locale.US).orEmpty()
        return when {
            ext.contains("youtube") || url.contains("youtu", true) -> "YouTube"
            ext.contains("instagram") || url.contains("instagram.com", true) -> "Instagram"
            ext.contains("tiktok") || url.contains("tiktok.com", true) -> "TikTok"
            ext.contains("facebook") || url.contains("fb.watch", true) -> "Facebook"
            ext.contains("twitter") || url.contains("x.com", true) -> "X / Twitter"
            ext.contains("reddit") || url.contains("redd.it", true) -> "Reddit"
            ext.contains("vimeo") || url.contains("vimeo.com", true) -> "Vimeo"
            ext.contains("twitch") || url.contains("twitch.tv", true) -> "Twitch"
            ext.contains("dailymotion") || url.contains("dailymotion.com", true) -> "Dailymotion"
            ext.contains("soundcloud") || url.contains("soundcloud.com", true) -> "SoundCloud"
            ext.contains("pinterest") || url.contains("pin.it", true) -> "Pinterest"
            ext.isNotBlank() -> ext.replaceFirstChar { it.uppercase(Locale.US) }.take(18)
            else -> "Web Video"
        }
    }

    companion object {
        private const val PROGRESS_FLUSH_MS = 350L
        private const val YT_DLP_NIGHTLY_DIRECT_URL =
            "https://github.com/yt-dlp/yt-dlp-nightly-builds/releases/latest/download/yt-dlp"

        /**
         * Completely unescapes CDN URLs extracted from embed HTML/JSON before handing them to OkHttp / HttpURLConnection.
         * Applies replacements in the exact required order without breaking percent-encoded signatures.
         */
        fun unescapeExtractedUrl(raw: String): String {
            return raw
                .replace("\\\\/", "/")
                .replace("\\/", "/")
                .replace("\\u0026", "&", ignoreCase = true)
                .replace("\\u0025", "%", ignoreCase = true)
                .replace("\\u003d", "=", ignoreCase = true)
                .replace("&amp;", "&", ignoreCase = true)
                .trim()
                .trimEnd('"', '\'', '\\', ')', ';', ',')
        }

        private val TOTAL_SIZE_REGEX = Regex(
            "of\\s+~?\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(B|KiB|MiB|GiB|KB|MB|GB)",
            RegexOption.IGNORE_CASE
        )
        private val SPEED_REGEX = Regex(
            "at\\s+([0-9]+(?:\\.[0-9]+)?)\\s*(B|KiB|MiB|GiB|KB|MB|GB)/s",
            RegexOption.IGNORE_CASE
        )

        private val VIDEO_PLATFORM_HOSTS = listOf(
            "youtube.com",
            "youtu.be",
            "m.youtube.com",
            "music.youtube.com",
            "instagram.com",
            "tiktok.com",
            "vm.tiktok.com",
            "vt.tiktok.com",
            "facebook.com",
            "fb.watch",
            "m.facebook.com",
            "x.com",
            "twitter.com",
            "t.co",
            "reddit.com",
            "v.redd.it",
            "vimeo.com",
            "dailymotion.com",
            "dai.ly",
            "twitch.tv",
            "clips.twitch.tv",
            "soundcloud.com",
            "pinterest.com",
            "pin.it",
            "threads.net",
            "bilibili.com",
            "b23.tv",
            "streamable.com"
        )

        fun isSupportedVideoPlatform(url: String): Boolean {
            val lower = url.trim().lowercase(Locale.US)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val host = runCatching { Uri.parse(lower).host.orEmpty() }.getOrDefault("")
            if (host.isBlank()) return false
            return VIDEO_PLATFORM_HOSTS.any { domain ->
                host == domain || host.endsWith(".$domain")
            }
        }

        fun looksLikePlaylistUrl(url: String): Boolean {
            val lower = url.lowercase(Locale.US)
            return lower.contains("/playlist") ||
                lower.contains("list=") ||
                lower.contains("/sets/")
        }
    }
}
