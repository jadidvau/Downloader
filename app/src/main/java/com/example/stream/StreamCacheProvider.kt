package com.example.stream

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Process-wide singleton provider for ExoPlayer's 150 MB LRU disk cache and
 * high-concurrency OkHttp streaming client. Guarantees only one SimpleCache
 * instance ever opens `cacheDir/stream_cache`, preventing IllegalStateException
 * lockups when reopening the player.
 */
@OptIn(UnstableApi::class)
object StreamCacheProvider {
    private const val CACHE_DIR_NAME = "stream_cache"
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L // 150 MB
    private const val STREAM_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    @Volatile
    private var cacheInstance: SimpleCache? = null

    @Volatile
    private var databaseProvider: StandaloneDatabaseProvider? = null

    @Volatile
    private var httpClientInstance: OkHttpClient? = null

    private val lock = Any()

    fun getCache(context: Context): SimpleCache {
        cacheInstance?.let { return it }
        return synchronized(lock) {
            cacheInstance ?: run {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                val dbProvider = databaseProvider ?: StandaloneDatabaseProvider(appCtx).also {
                    databaseProvider = it
                }
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                SimpleCache(dir, evictor, dbProvider).also {
                    cacheInstance = it
                }
            }
        }
    }

    fun getHttpClient(): OkHttpClient {
        httpClientInstance?.let { return it }
        return synchronized(lock) {
            httpClientInstance ?: run {
                val dispatcher = Dispatcher().apply {
                    maxRequests = 48
                    maxRequestsPerHost = 16
                }
                OkHttpClient.Builder()
                    .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
                    .dispatcher(dispatcher)
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .retryOnConnectionFailure(true)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(25, TimeUnit.SECONDS)
                    .writeTimeout(15, TimeUnit.SECONDS)
                    .addInterceptor { chain ->
                        val original = chain.request()
                        val builder = original.newBuilder()
                        if (original.header("User-Agent") == null) {
                            builder.header("User-Agent", STREAM_USER_AGENT)
                        }
                        if (original.header("Accept") == null) {
                            builder.header("Accept", "*/*")
                        }
                        chain.proceed(builder.build())
                    }
                    .build()
                    .also { httpClientInstance = it }
            }
        }
    }

    fun buildEffectiveStreamHeaders(
        streamUrl: String,
        providedHeaders: Map<String, String> = emptyMap(),
        stripReferer: Boolean = false
    ): Map<String, String> {
        val result = linkedMapOf<String, String>()
        providedHeaders.forEach { (rawKey, rawValue) ->
            val key = rawKey.trim()
            val value = rawValue.trim()
            if (key.isEmpty() || value.isEmpty()) return@forEach
            if (stripReferer && (key.equals("Referer", ignoreCase = true) || key.equals("Origin", ignoreCase = true))) {
                return@forEach
            }
            result[key] = value
        }

        val hasUa = result.keys.any { it.equals("User-Agent", ignoreCase = true) }
        if (!hasUa) {
            result["User-Agent"] = STREAM_USER_AGENT
        }

        val hasAccept = result.keys.any { it.equals("Accept", ignoreCase = true) }
        if (!hasAccept) {
            result["Accept"] = "*/*"
        }

        if (!stripReferer) {
            val hasReferer = result.keys.any { it.equals("Referer", ignoreCase = true) }
            if (!hasReferer) {
                val uri = runCatching { Uri.parse(streamUrl) }.getOrNull()
                val scheme = uri?.scheme?.lowercase()
                val host = uri?.host
                if ((scheme == "http" || scheme == "https") && !host.isNullOrBlank()) {
                    val portPart = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
                    val origin = "$scheme://$host$portPart"
                    result["Referer"] = "$origin/"
                }
            }
        }
        return result
    }

    fun createHttpDataSourceFactory(
        streamUrl: String = "",
        streamHeaders: Map<String, String> = emptyMap(),
        stripReferer: Boolean = false
    ): OkHttpDataSource.Factory {
        val effectiveHeaders = buildEffectiveStreamHeaders(
            streamUrl = streamUrl,
            providedHeaders = streamHeaders,
            stripReferer = stripReferer
        )
        val ua = effectiveHeaders.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
            ?: STREAM_USER_AGENT
        return OkHttpDataSource.Factory(getHttpClient())
            .setUserAgent(ua)
            .setDefaultRequestProperties(effectiveHeaders)
    }

    fun createCacheDataSourceFactory(
        context: Context,
        streamUrl: String = "",
        streamHeaders: Map<String, String> = emptyMap(),
        stripReferer: Boolean = false
    ): CacheDataSource.Factory {
        val upstream = createHttpDataSourceFactory(
            streamUrl = streamUrl,
            streamHeaders = streamHeaders,
            stripReferer = stripReferer
        )
        val cache = getCache(context)
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(upstream)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun release() {
        synchronized(lock) {
            runCatching { cacheInstance?.release() }
            cacheInstance = null
            databaseProvider = null
        }
    }

    /**
     * Validates that [rawUrl] is a real, directly playable media stream or local file URI
     * (HTTP/HTTPS/content/file) and NOT empty, NOT a magnet/infoHash link, and NOT an HTML webpage.
     */
    fun isPlayableStreamUrl(rawUrl: String?): Boolean {
        return validatePlayableUrlReason(rawUrl) == null
    }

    fun validatePlayableUrlReason(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return "Empty stream URL"

        val lower = trimmed.lowercase()
        if (lower.startsWith("magnet:") || lower.startsWith("infohash:") || lower.contains("btih:")) {
            return "Magnet / infoHash links cannot be streamed directly"
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return "Malformed URL"
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme !in setOf("http", "https", "content", "file")) {
            return "Unsupported URL scheme ($scheme)"
        }

        if (scheme == "http" || scheme == "https") {
            val host = uri.host?.lowercase().orEmpty()
            if (host.isBlank()) return "Missing host in stream URL"

            val path = uri.path?.lowercase().orEmpty()
            if (path.endsWith(".torrent") || path.endsWith(".html") || path.endsWith(".htm") ||
                path.endsWith(".php") || path.endsWith(".aspx") || path.endsWith(".jsp")
            ) {
                return "URL points to a webpage or torrent file instead of a video stream"
            }

            // Reject known metadata-only / web-page hosts when they don't end with a media extension
            val isDirectMediaExt = path.endsWith(".mp4") || path.endsWith(".m3u8") ||
                path.endsWith(".mpd") || path.endsWith(".mkv") || path.endsWith(".webm") ||
                path.endsWith(".mov") || path.endsWith(".ts") || path.endsWith(".m4v") ||
                path.endsWith(".avi") || path.endsWith(".mp3") || path.endsWith(".m4a") ||
                path.endsWith(".aac") || path.endsWith(".flac") || path.endsWith(".ogg") ||
                path.endsWith(".ogv")

            if (!isDirectMediaExt) {
                val webpageOnlyHosts = listOf(
                    "v3-cinemeta.strem.io",
                    "cinemeta.strem.io",
                    "imdb.com",
                    "www.imdb.com",
                    "themoviedb.org",
                    "www.themoviedb.org",
                    "wikipedia.org",
                    "en.wikipedia.org",
                    "google.com",
                    "www.google.com"
                )
                if (webpageOnlyHosts.any { host == it || host.endsWith(".$it") }) {
                    return "Metadata webpage URL is not a direct video stream"
                }
            }
        }
        return null
    }
}
