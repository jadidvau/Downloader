package com.example.stream

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.StringReader
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

private val Context.m3uDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "quantum_m3u_playlists_store"
)

@Immutable
data class M3uPlaylistConfig(
    val id: String,
    val name: String,
    val url: String,
    val category: String,
    val isBuiltIn: Boolean = true,
    val isEnabled: Boolean = true,
    val channelCount: Int = 0,
    val isLoaded: Boolean = false
)

@Immutable
data class M3uChannel(
    val id: String,
    val name: String,
    val logoUrl: String = "",
    val groupTitle: String = "",
    val streamUrl: String,
    val playlistId: String,
    val playlistName: String,
    val category: String,
    val streamType: StreamType = StreamType.HLS,
    val headers: Map<String, String> = emptyMap()
)

data class M3uPlaylistLoadResult(
    val channels: List<M3uChannel>,
    val countsByPlaylist: Map<String, Int>,
    val hasStalePlaylists: Boolean,
    val failedCount: Int
)

class M3uPlaylistManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        const val CATEGORY_ALL = "All"

        val UI_CATEGORIES: List<String> = listOf(
            CATEGORY_ALL,
            "Movies",
            "Bangladesh",
            "Bengali",
            "Free-TV HD",
            "Sports",
            "News",
            "Documentary",
            "Entertainment",
            "Music",
            "India"
        )

        private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
        private const val MAX_PLAYLIST_BYTES = 12L * 1024L * 1024L // 12 MB safety guard
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun builtInPlaylists(): List<M3uPlaylistConfig> = listOf(
            M3uPlaylistConfig(
                id = "m3u_movies",
                name = "Movies",
                url = "https://iptv-org.github.io/iptv/categories/movies.m3u",
                category = "Movies",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_free_tv",
                name = "Free-TV (Curated HD)",
                url = "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8",
                category = "Free-TV HD",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_bangladesh",
                name = "Bangladesh Channels",
                url = "https://iptv-org.github.io/iptv/countries/bd.m3u",
                category = "Bangladesh",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_bengali",
                name = "Bengali Language",
                url = "https://iptv-org.github.io/iptv/languages/ben.m3u",
                category = "Bengali",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_entertainment",
                name = "Entertainment",
                url = "https://iptv-org.github.io/iptv/categories/entertainment.m3u",
                category = "Entertainment",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_documentary",
                name = "Documentaries",
                url = "https://iptv-org.github.io/iptv/categories/documentary.m3u",
                category = "Documentary",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_sports",
                name = "Sports",
                url = "https://iptv-org.github.io/iptv/categories/sports.m3u",
                category = "Sports",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_news",
                name = "News",
                url = "https://iptv-org.github.io/iptv/categories/news.m3u",
                category = "News",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_music",
                name = "Music",
                url = "https://iptv-org.github.io/iptv/categories/music.m3u",
                category = "Music",
                isBuiltIn = true,
                isEnabled = true
            ),
            M3uPlaylistConfig(
                id = "m3u_india",
                name = "India Channels",
                url = "https://iptv-org.github.io/iptv/countries/in.m3u",
                category = "India",
                isBuiltIn = true,
                isEnabled = true
            )
        )

        fun toStreamItem(channel: M3uChannel): StreamItem = StreamItem(
            id = channel.id,
            title = channel.name,
            genre = channel.groupTitle.ifBlank { channel.category },
            description = buildString {
                append("Free-to-air live stream from ${channel.playlistName}.")
                if (channel.groupTitle.isNotBlank() && !channel.groupTitle.equals(channel.category, ignoreCase = true)) {
                    append(" Category: ${channel.groupTitle}.")
                }
            },
            posterUrl = channel.logoUrl,
            backdropUrl = channel.logoUrl,
            durationText = "LIVE",
            qualityBadge = if (channel.streamType == StreamType.HLS) "HLS" else channel.streamType.badge,
            sourceLabel = channel.playlistName,
            mediaType = "channel",
            directUrl = channel.streamUrl,
            streamType = channel.streamType,
            isCustomSource = true,
            headers = channel.headers
        )
    }

    private object Keys {
        val DISABLED_BUILT_IN_IDS = stringPreferencesKey("m3u_disabled_built_in_ids_json")
        val CUSTOM_PLAYLISTS = stringPreferencesKey("m3u_custom_playlists_json")
    }

    private val cacheDir: File by lazy {
        File(context.cacheDir, "m3u_cache").apply { mkdirs() }
    }

    private val m3uHttpClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val playlists: Flow<List<M3uPlaylistConfig>> = context.m3uDataStore.data.map { prefs ->
        val disabledIds = decodeStringSet(prefs[Keys.DISABLED_BUILT_IN_IDS])
        val builtIns = builtInPlaylists().map { config ->
            config.copy(isEnabled = config.id !in disabledIds)
        }
        val customs = decodeCustomPlaylists(prefs[Keys.CUSTOM_PLAYLISTS])
        builtIns + customs
    }

    suspend fun togglePlaylist(playlistId: String) {
        context.m3uDataStore.edit { prefs ->
            val isBuiltIn = builtInPlaylists().any { it.id == playlistId }
            if (isBuiltIn) {
                val disabled = decodeStringSet(prefs[Keys.DISABLED_BUILT_IN_IDS]).toMutableSet()
                if (!disabled.add(playlistId)) {
                    disabled.remove(playlistId)
                }
                prefs[Keys.DISABLED_BUILT_IN_IDS] = encodeStringSet(disabled)
            } else {
                val customs = decodeCustomPlaylists(prefs[Keys.CUSTOM_PLAYLISTS]).map { config ->
                    if (config.id == playlistId) config.copy(isEnabled = !config.isEnabled) else config
                }
                prefs[Keys.CUSTOM_PLAYLISTS] = encodeCustomPlaylists(customs)
            }
        }
    }

    suspend fun addCustomPlaylist(rawName: String, rawUrl: String): Result<M3uPlaylistConfig> {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Enter a valid http:// or https:// .m3u or .m3u8 URL"))
        }
        val cleanName = rawName.trim().ifBlank {
            url.substringAfterLast('/').substringBefore('?').ifBlank { "Custom M3U Playlist" }
                .removeSuffix(".m3u8")
                .removeSuffix(".m3u")
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifBlank { "Custom M3U Playlist" }
        }
        val config = M3uPlaylistConfig(
            id = "m3u_custom_${UUID.randomUUID().toString().take(8)}",
            name = cleanName,
            url = url,
            category = "Custom",
            isBuiltIn = false,
            isEnabled = true
        )
        context.m3uDataStore.edit { prefs ->
            val existing = decodeCustomPlaylists(prefs[Keys.CUSTOM_PLAYLISTS])
                .filterNot { it.url.equals(url, ignoreCase = true) }
            prefs[Keys.CUSTOM_PLAYLISTS] = encodeCustomPlaylists(listOf(config) + existing)
        }
        return Result.success(config)
    }

    suspend fun removeCustomPlaylist(playlistId: String) {
        var removedUrl: String? = null
        context.m3uDataStore.edit { prefs ->
            val existing = decodeCustomPlaylists(prefs[Keys.CUSTOM_PLAYLISTS])
            removedUrl = existing.firstOrNull { it.id == playlistId }?.url
            val updated = existing.filterNot { it.id == playlistId }
            prefs[Keys.CUSTOM_PLAYLISTS] = encodeCustomPlaylists(updated)
        }
        removedUrl?.let { url ->
            withContext(Dispatchers.IO) {
                runCatching { cacheFileFor(url).delete() }
            }
        }
    }

    /**
     * Reads only from local disk cache (0ms network wait on reopen).
     */
    suspend fun loadCachedChannels(activePlaylists: List<M3uPlaylistConfig>? = null): M3uPlaylistLoadResult =
        withContext(Dispatchers.IO) {
            val enabled = (activePlaylists ?: playlists.first()).filter { it.isEnabled }
            if (enabled.isEmpty()) {
                return@withContext M3uPlaylistLoadResult(
                    channels = emptyList(),
                    countsByPlaylist = emptyMap(),
                    hasStalePlaylists = false,
                    failedCount = 0
                )
            }
            val now = System.currentTimeMillis()
            val allChannels = mutableListOf<M3uChannel>()
            val counts = mutableMapOf<String, Int>()
            var hasStale = false

            for (config in enabled) {
                val cached = readPlaylistCache(config)
                if (cached != null) {
                    val (channels, savedAtMs) = cached
                    counts[config.id] = channels.size
                    allChannels.addAll(channels)
                    if (now - savedAtMs > CACHE_TTL_MS) {
                        hasStale = true
                    }
                } else {
                    counts[config.id] = 0
                    hasStale = true
                }
            }

            M3uPlaylistLoadResult(
                channels = deduplicateByUrl(allChannels),
                countsByPlaylist = counts,
                hasStalePlaylists = hasStale,
                failedCount = 0
            )
        }

    /**
     * Downloads and parses all enabled playlists in parallel on Dispatchers.IO.
     * Uses 6-hour disk cache unless [forceRefresh] is true.
     * Dead/unreachable playlists fail silently without blocking the rest.
     */
    suspend fun loadAndSyncPlaylists(
        activePlaylists: List<M3uPlaylistConfig>? = null,
        forceRefresh: Boolean = false
    ): M3uPlaylistLoadResult = withContext(Dispatchers.IO) {
        val enabled = (activePlaylists ?: playlists.first()).filter { it.isEnabled }
        if (enabled.isEmpty()) {
            return@withContext M3uPlaylistLoadResult(
                channels = emptyList(),
                countsByPlaylist = emptyMap(),
                hasStalePlaylists = false,
                failedCount = 0
            )
        }

        val now = System.currentTimeMillis()
        val results = supervisorScope {
            enabled.map { config ->
                async {
                    val cached = readPlaylistCache(config)
                    val cacheFresh = cached != null && (now - cached.second) <= CACHE_TTL_MS
                    if (!forceRefresh && cacheFresh) {
                        Triple(config.id, cached!!.first, false)
                    } else {
                        val fetched = fetchAndParsePlaylist(config)
                        if (fetched != null) {
                            writePlaylistCache(config, fetched)
                            Triple(config.id, fetched, false)
                        } else if (cached != null) {
                            // Keep stale cached entries quietly if remote is temporarily unreachable
                            Triple(config.id, cached.first, true)
                        } else {
                            Triple(config.id, emptyList(), true)
                        }
                    }
                }
            }.awaitAll()
        }

        val allChannels = mutableListOf<M3uChannel>()
        val counts = mutableMapOf<String, Int>()
        var failed = 0
        for ((playlistId, list, didFail) in results) {
            counts[playlistId] = list.size
            allChannels.addAll(list)
            if (didFail) failed++
        }

        M3uPlaylistLoadResult(
            channels = deduplicateByUrl(allChannels),
            countsByPlaylist = counts,
            hasStalePlaylists = false,
            failedCount = failed
        )
    }

    suspend fun clearCache() = withContext(Dispatchers.IO) {
        runCatching {
            cacheDir.listFiles()?.forEach { file ->
                if (file.isFile) file.delete()
            }
        }
    }

    private fun fetchAndParsePlaylist(config: M3uPlaylistConfig): List<M3uChannel>? {
        return runCatching {
            val request = Request.Builder()
                .url(config.url)
                .header("User-Agent", DEFAULT_USER_AGENT)
                .header("Accept", "*/*")
                .build()
            m3uHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching null
                val body = response.body ?: return@runCatching null
                if (body.contentLength() > MAX_PLAYLIST_BYTES) return@runCatching null
                val rawText = body.string()
                if (rawText.isBlank()) return@runCatching null
                parseM3u(rawText, config)
            }
        }.getOrNull()
    }

    internal fun parseM3u(rawText: String, config: M3uPlaylistConfig): List<M3uChannel> {
        val result = ArrayList<M3uChannel>(256)
        val reader = BufferedReader(StringReader(rawText))

        var pendingName = ""
        var pendingLogo = ""
        var pendingGroup = ""
        val pendingHeaders = LinkedHashMap<String, String>()

        var line: String? = reader.readLine()
        while (line != null) {
            val trimmed = line.trim().removePrefix("\uFEFF")
            when {
                trimmed.isEmpty() -> Unit
                trimmed.startsWith("#EXTINF", ignoreCase = true) -> {
                    pendingName = extractExtInfName(trimmed)
                    pendingLogo = extractAttribute(trimmed, "tvg-logo")
                    pendingGroup = extractAttribute(trimmed, "group-title")
                }
                trimmed.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                    val opt = trimmed.substringAfter(":", "").trim()
                    val eqIdx = opt.indexOf('=')
                    if (eqIdx > 0) {
                        val key = opt.substring(0, eqIdx).trim().lowercase()
                        val value = opt.substring(eqIdx + 1).trim()
                        if (value.isNotEmpty()) {
                            when (key) {
                                "http-user-agent" -> pendingHeaders["User-Agent"] = value
                                "http-referrer", "http-referer" -> pendingHeaders["Referer"] = value
                                "http-origin" -> pendingHeaders["Origin"] = value
                            }
                        }
                    }
                }
                trimmed.startsWith("#") -> Unit
                trimmed.startsWith("http://", ignoreCase = true) ||
                    trimmed.startsWith("https://", ignoreCase = true) -> {
                    val cleanUrl = trimmed.substringBefore('|').trim()
                    if (StreamCacheProvider.isPlayableStreamUrl(cleanUrl)) {
                        val headerCopy = parsePipeHeaders(trimmed, pendingHeaders)
                        val title = pendingName.ifBlank {
                            cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Live Channel" }
                        }
                        val streamType = when {
                            cleanUrl.lowercase().substringBefore('?').endsWith(".mp4") -> StreamType.MP4
                            cleanUrl.lowercase().substringBefore('?').endsWith(".mpd") -> StreamType.DASH
                            else -> StreamType.HLS
                        }
                        result.add(
                            M3uChannel(
                                id = "${config.id}_${sha256Short(cleanUrl)}",
                                name = title,
                                logoUrl = pendingLogo.takeIf {
                                    it.startsWith("http://", true) || it.startsWith("https://", true)
                                }.orEmpty(),
                                groupTitle = pendingGroup.ifBlank { config.category },
                                streamUrl = cleanUrl,
                                playlistId = config.id,
                                playlistName = config.name,
                                category = config.category,
                                streamType = streamType,
                                headers = headerCopy
                            )
                        )
                    }
                    pendingName = ""
                    pendingLogo = ""
                    pendingGroup = ""
                    pendingHeaders.clear()
                }
            }
            line = reader.readLine()
        }
        return result
    }

    private fun parsePipeHeaders(rawUrlLine: String, baseHeaders: Map<String, String>): Map<String, String> {
        val pipeIdx = rawUrlLine.indexOf('|')
        if (pipeIdx < 0) return if (baseHeaders.isEmpty()) emptyMap() else HashMap(baseHeaders)
        val merged = LinkedHashMap(baseHeaders)
        val tail = rawUrlLine.substring(pipeIdx + 1)
        tail.split('&').forEach { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx > 0) {
                val key = pair.substring(0, eqIdx).trim()
                val value = pair.substring(eqIdx + 1).trim()
                if (value.isNotEmpty()) {
                    when (key.lowercase()) {
                        "user-agent" -> merged["User-Agent"] = value
                        "referer", "referrer" -> merged["Referer"] = value
                        "origin" -> merged["Origin"] = value
                    }
                }
            }
        }
        return merged
    }

    private fun extractExtInfName(line: String): String {
        var inQuotes = false
        var lastComma = -1
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == ',' && !inQuotes) lastComma = i
        }
        return if (lastComma >= 0 && lastComma < line.lastIndex) {
            line.substring(lastComma + 1).trim()
        } else {
            ""
        }
    }

    private fun extractAttribute(line: String, attrName: String): String {
        val token = "$attrName=\""
        val start = line.indexOf(token, ignoreCase = true)
        if (start < 0) return ""
        val valueStart = start + token.length
        val end = line.indexOf('"', startIndex = valueStart)
        if (end <= valueStart) return ""
        return line.substring(valueStart, end).trim()
    }

    private fun deduplicateByUrl(channels: List<M3uChannel>): List<M3uChannel> {
        val seen = HashSet<String>(channels.size.coerceAtLeast(16))
        val unique = ArrayList<M3uChannel>(channels.size)
        for (ch in channels) {
            val key = ch.streamUrl.trim().substringBefore('#').lowercase()
            if (seen.add(key)) {
                unique.add(ch)
            }
        }
        return unique
    }

    private fun cacheFileFor(url: String): File = File(cacheDir, "${sha256Short(url, 20)}.json")

    private fun readPlaylistCache(config: M3uPlaylistConfig): Pair<List<M3uChannel>, Long>? {
        val file = cacheFileFor(config.url)
        if (!file.exists() || !file.isFile) return null
        return runCatching {
            val root = JSONObject(file.readText())
            val savedAt = root.optLong("savedAtMs", 0L)
            val arr = root.optJSONArray("channels") ?: return@runCatching null
            val list = ArrayList<M3uChannel>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val streamUrl = obj.optString("u")
                if (streamUrl.isBlank()) continue
                val typeCode = obj.optString("t", "H")
                val streamType = when (typeCode) {
                    "M" -> StreamType.MP4
                    "D" -> StreamType.DASH
                    else -> StreamType.HLS
                }
                val headersObj = obj.optJSONObject("h")
                val headers = if (headersObj != null && headersObj.length() > 0) {
                    buildMap {
                        headersObj.keys().forEach { k ->
                            val v = headersObj.optString(k)
                            if (v.isNotBlank()) put(k, v)
                        }
                    }
                } else {
                    emptyMap()
                }
                list.add(
                    M3uChannel(
                        id = obj.optString("id", "${config.id}_${sha256Short(streamUrl)}"),
                        name = obj.optString("n", "Live Channel"),
                        logoUrl = obj.optString("l", ""),
                        groupTitle = obj.optString("g", config.category),
                        streamUrl = streamUrl,
                        playlistId = config.id,
                        playlistName = config.name,
                        category = config.category,
                        streamType = streamType,
                        headers = headers
                    )
                )
            }
            list to savedAt
        }.getOrNull()
    }

    private fun writePlaylistCache(config: M3uPlaylistConfig, channels: List<M3uChannel>) {
        runCatching {
            val arr = JSONArray()
            for (ch in channels) {
                val obj = JSONObject()
                    .put("id", ch.id)
                    .put("n", ch.name)
                    .put("u", ch.streamUrl)
                if (ch.logoUrl.isNotEmpty()) obj.put("l", ch.logoUrl)
                if (ch.groupTitle.isNotEmpty()) obj.put("g", ch.groupTitle)
                when (ch.streamType) {
                    StreamType.MP4 -> obj.put("t", "M")
                    StreamType.DASH -> obj.put("t", "D")
                    StreamType.HLS -> Unit
                }
                if (ch.headers.isNotEmpty()) {
                    val hObj = JSONObject()
                    ch.headers.forEach { (k, v) -> hObj.put(k, v) }
                    obj.put("h", hObj)
                }
                arr.put(obj)
            }
            val root = JSONObject()
                .put("savedAtMs", System.currentTimeMillis())
                .put("channels", arr)
            val target = cacheFileFor(config.url)
            val tmp = File(cacheDir, "${target.name}.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    private fun encodeStringSet(set: Set<String>): String = JSONArray(set.toList()).toString()

    private fun decodeStringSet(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val s = arr.optString(i)
                    if (s.isNotBlank()) add(s)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun encodeCustomPlaylists(list: List<M3uPlaylistConfig>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("url", p.url)
                    .put("category", p.category)
                    .put("enabled", p.isEnabled)
            )
        }
        return arr.toString()
    }

    private fun decodeCustomPlaylists(raw: String?): List<M3uPlaylistConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isBlank()) continue
                    add(
                        M3uPlaylistConfig(
                            id = obj.optString("id", "m3u_custom_${sha256Short(url)}"),
                            name = obj.optString("name", "Custom M3U Playlist"),
                            url = url,
                            category = obj.optString("category", "Custom"),
                            isBuiltIn = false,
                            isEnabled = obj.optBoolean("enabled", true)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun sha256Short(input: String, length: Int = 10): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(length)
    }
}
