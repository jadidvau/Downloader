package com.example.stream

import com.example.network.NetworkInterfaceManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class StreamCatalogSnapshot(
    val featuredItem: StreamItem?,
    val top10: List<StreamItem>,
    val classicCinema: List<StreamItem>,
    val sciFiMystery: List<StreamItem>,
    val documentaries: List<StreamItem>
)

class StreamCatalogRepository(
    private val networkManager: NetworkInterfaceManager
) {
    private val resolvedUrlCache = ConcurrentHashMap<String, Pair<String, StreamType>>()

    suspend fun loadCatalog(): StreamCatalogSnapshot = coroutineScope {
        val topDeferred = async {
            fetchArchiveQuery(
                query = "mediatype:movies AND collection:(feature_films OR classic_movies)",
                sort = "downloads desc",
                rows = 12,
                genreFallback = "Featured"
            )
        }
        val classicDeferred = async {
            fetchArchiveQuery(
                query = "mediatype:movies AND collection:classic_movies",
                sort = "downloads desc",
                rows = 18,
                genreFallback = "Classic Cinema"
            )
        }
        val sciFiDeferred = async {
            fetchArchiveQuery(
                query = "mediatype:movies AND collection:feature_films AND (subject:sci-fi OR subject:\"science fiction\" OR subject:mystery OR subject:thriller OR subject:horror)",
                sort = "downloads desc",
                rows = 18,
                genreFallback = "Sci-Fi & Mystery"
            )
        }
        val docDeferred = async {
            fetchArchiveQuery(
                query = "mediatype:movies AND (subject:documentary OR collection:prelinger)",
                sort = "downloads desc",
                rows = 18,
                genreFallback = "Documentary"
            )
        }

        val topRaw = topDeferred.await()
        val classics = classicDeferred.await()
        val sciFi = sciFiDeferred.await()
        val docs = docDeferred.await()

        val top10 = (topRaw.ifEmpty { classics }).distinctBy { it.id }.take(10)
        val featured = top10.firstOrNull { it.description.length > 40 } ?: top10.firstOrNull()

        StreamCatalogSnapshot(
            featuredItem = featured,
            top10 = top10,
            classicCinema = classics,
            sciFiMystery = sciFi,
            documentaries = docs
        )
    }

    suspend fun searchArchive(
        query: String,
        genreFilter: String? = null,
        yearFilter: String? = null
    ): List<StreamItem> {
        val parts = mutableListOf("mediatype:movies AND collection:(feature_films OR classic_movies OR prelinger)")
        val trimmed = query.trim()
        if (trimmed.isNotEmpty()) {
            val safe = trimmed.replace("\"", "")
            parts += "(title:($safe) OR description:($safe) OR subject:($safe))"
        }
        if (!genreFilter.isNullOrBlank() && genreFilter != "All") {
            val mapped = when (genreFilter) {
                "Sci-Fi" -> "(subject:\"science fiction\" OR subject:sci-fi)"
                "Mystery" -> "(subject:mystery OR subject:noir OR subject:thriller)"
                "Documentary" -> "(subject:documentary OR collection:prelinger)"
                "Classic" -> "collection:classic_movies"
                "Comedy" -> "subject:comedy"
                "Drama" -> "subject:drama"
                else -> "subject:\"$genreFilter\""
            }
            parts += mapped
        }
        if (!yearFilter.isNullOrBlank() && yearFilter != "All") {
            when (yearFilter) {
                "Pre-1950" -> parts += "year:[1900 TO 1949]"
                "1950s" -> parts += "year:[1950 TO 1959]"
                "1960s" -> parts += "year:[1960 TO 1969]"
                "1970s+" -> parts += "year:[1970 TO 2026]"
            }
        }
        return fetchArchiveQuery(
            query = parts.joinToString(" AND "),
            sort = "downloads desc",
            rows = 24,
            genreFallback = genreFilter ?: "Archive"
        )
    }

    suspend fun resolvePlayableStreamUrl(item: StreamItem): Result<Pair<String, StreamType>> {
        val direct = item.directUrl
        if (!direct.isNullOrBlank()) {
            return Result.success(direct to item.streamType)
        }
        val identifier = item.archiveIdentifier
            ?: return Result.failure(IllegalArgumentException("No playable source found"))

        resolvedUrlCache[identifier]?.let { return Result.success(it) }

        return withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://archive.org/metadata/${encode(identifier)}"
                val body = executeGet(url)
                val json = JSONObject(body)
                val files = json.optJSONArray("files")
                    ?: error("No media files listed for $identifier")

                var bestFile: String? = null
                var bestScore = -1
                for (i in 0 until files.length()) {
                    val fileObj = files.optJSONObject(i) ?: continue
                    val name = fileObj.optString("name")
                    if (name.isBlank()) continue
                    val lower = name.lowercase()
                    val format = fileObj.optString("format").lowercase()
                    val size = fileObj.optString("size").toLongOrNull() ?: 0L

                    val score = when {
                        lower.endsWith(".mp4") && format.contains("h.264") -> 100
                        lower.endsWith(".mp4") && format.contains("mpeg4") -> 90
                        lower.endsWith(".mp4") && !lower.contains("512kb") -> 80
                        lower.endsWith(".mp4") -> 65
                        lower.endsWith(".m3u8") -> 50
                        lower.endsWith(".webm") -> 40
                        lower.endsWith(".ogv") -> 25
                        else -> -1
                    }
                    // Prefer reasonably high-quality files without blowing past mobile data when tied
                    val adjusted = if (score > 0 && size in 5_000_000L..1_800_000_000L) score + 5 else score
                    if (adjusted > bestScore) {
                        bestScore = adjusted
                        bestFile = name
                    }
                }

                val selected = bestFile ?: error("No MP4 stream available for ${item.title}")
                val encodedName = selected.split("/").joinToString("/") { segment ->
                    URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
                }
                val streamUrl = "https://archive.org/download/${encode(identifier)}/$encodedName"
                val type = StreamType.inferFromUrl(streamUrl)
                val resolved = streamUrl to type
                resolvedUrlCache[identifier] = resolved
                resolved
            }
        }
    }

    suspend fun loadCustomSourceItems(source: CustomStreamSource): Result<List<StreamItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeUrl = normalizeHttpUrl(source.url)
                    ?: error("Source URL must start with http:// or https://")

                when (source.type) {
                    CustomSourceType.DIRECT_STREAM -> {
                        listOf(
                            StreamItem(
                                id = "custom_${source.id}",
                                title = source.name.ifBlank { extractTitleFromUrl(safeUrl) },
                                year = "Custom",
                                genre = "My Sources",
                                description = "Direct stream added by you: $safeUrl",
                                durationText = "Live / VOD",
                                qualityBadge = StreamType.inferFromUrl(safeUrl).badge,
                                sourceLabel = source.name.ifBlank { "Custom Stream" },
                                directUrl = safeUrl,
                                streamType = StreamType.inferFromUrl(safeUrl),
                                isCustomSource = true
                            )
                        )
                    }

                    CustomSourceType.M3U_PLAYLIST -> {
                        val content = executeGet(safeUrl)
                        parseM3uPlaylist(content, source)
                    }

                    CustomSourceType.SERVER_ENDPOINT -> {
                        loadServerEndpoint(safeUrl, source)
                    }
                }
            }
        }

    private suspend fun fetchArchiveQuery(
        query: String,
        sort: String,
        rows: Int,
        genreFallback: String
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append("https://archive.org/advancedsearch.php?q=")
                append(encode(query))
                append("&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&fl[]=subject&fl[]=downloads")
                append("&sort[]=").append(encode(sort))
                append("&rows=").append(rows)
                append("&page=1&output=json")
            }
            val body = executeGet(url)
            val docs = JSONObject(body)
                .optJSONObject("response")
                ?.optJSONArray("docs") ?: return@runCatching emptyList()

            buildList(docs.length()) {
                for (i in 0 until docs.length()) {
                    val doc = docs.optJSONObject(i) ?: continue
                    val identifier = doc.optString("identifier").trim()
                    if (identifier.isBlank()) continue
                    val rawTitle = doc.optString("title", identifier).trim()
                    val year = doc.optString("year", "").take(4)
                    val description = parseDescription(doc.opt("description"))
                    val genre = parsePrimaryGenre(doc.opt("subject"), genreFallback)
                    val posterUrl = "https://archive.org/services/img/$identifier"

                    add(
                        StreamItem(
                            id = "ia_$identifier",
                            title = rawTitle.ifBlank { identifier },
                            year = year,
                            genre = genre,
                            description = description.ifBlank {
                                "Public domain feature preserved in the Internet Archive open film collection."
                            },
                            posterUrl = posterUrl,
                            backdropUrl = posterUrl,
                            durationText = "Full Film",
                            qualityBadge = "HD • PD",
                            sourceLabel = "Internet Archive",
                            archiveIdentifier = identifier,
                            streamType = StreamType.MP4,
                            isCustomSource = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseM3uPlaylist(content: String, source: CustomStreamSource): List<StreamItem> {
        val lines = content.lines()
        val items = mutableListOf<StreamItem>()
        var pendingTitle: String? = null
        var pendingLogo = ""
        var pendingGroup = ""

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingTitle = line.substringAfterLast(",", "").trim().takeIf { it.isNotBlank() }
                pendingLogo = Regex("""tvg-logo="([^"]+)"""")
                    .find(line)?.groupValues?.getOrNull(1).orEmpty()
                pendingGroup = Regex("""group-title="([^"]+)"""")
                    .find(line)?.groupValues?.getOrNull(1).orEmpty()
            } else if (!line.startsWith("#")) {
                val safeStreamUrl = normalizeHttpUrl(line) ?: continue
                val title = pendingTitle ?: extractTitleFromUrl(safeStreamUrl)
                val type = StreamType.inferFromUrl(safeStreamUrl)
                items.add(
                    StreamItem(
                        id = "m3u_${source.id}_${items.size}_${safeStreamUrl.hashCode()}",
                        title = title,
                        year = "Playlist",
                        genre = pendingGroup.ifBlank { "My Playlist" },
                        description = "From ${source.name} (${pendingGroup.ifBlank { "IPTV / Playlist" }}).",
                        posterUrl = normalizeHttpUrl(pendingLogo).orEmpty(),
                        backdropUrl = normalizeHttpUrl(pendingLogo).orEmpty(),
                        durationText = if (type == StreamType.HLS) "Live / Stream" else "VOD",
                        qualityBadge = type.badge,
                        sourceLabel = source.name,
                        directUrl = safeStreamUrl,
                        streamType = type,
                        isCustomSource = true
                    )
                )
                pendingTitle = null
                pendingLogo = ""
                pendingGroup = ""
                if (items.size >= 80) break
            }
        }
        if (items.isEmpty()) {
            error("No valid http/https stream entries found in playlist")
        }
        return items
    }

    private fun loadServerEndpoint(baseUrl: String, source: CustomStreamSource): List<StreamItem> {
        val cleanBase = baseUrl.trimEnd('/')
        // Try Jellyfin / Emby public/API-key movie listing first
        val jellyfinItems = runCatching {
            val apiParam = if (source.apiKey.isNotBlank()) {
                "&api_key=${encode(source.apiKey.trim())}"
            } else {
                ""
            }
            val listUrl = "$cleanBase/Items?Recursive=true&IncludeItemTypes=Movie&Limit=40$apiParam"
            val body = executeGet(listUrl, source.apiKey.takeIf { it.isNotBlank() })
            val arr = JSONObject(body).optJSONArray("Items") ?: return@runCatching emptyList()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("Id")
                    if (id.isBlank()) continue
                    val name = obj.optString("Name", "Server Video")
                    val year = obj.optString("ProductionYear", "")
                    val overview = obj.optString("Overview", "")
                    val streamUrl = "$cleanBase/Videos/$id/stream?static=true$apiParam"
                    val posterUrl = "$cleanBase/Items/$id/Images/Primary$apiParam".replace("?&", "?")
                    add(
                        StreamItem(
                            id = "srv_${source.id}_$id",
                            title = name,
                            year = year,
                            genre = source.name,
                            description = overview.ifBlank { "Streamed from self-hosted server ${source.name}." },
                            posterUrl = posterUrl,
                            backdropUrl = posterUrl,
                            durationText = "Server VOD",
                            qualityBadge = "HD",
                            sourceLabel = source.name,
                            directUrl = streamUrl,
                            streamType = StreamType.MP4,
                            isCustomSource = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (jellyfinItems.isNotEmpty()) return jellyfinItems

        // Fallback: WebDAV / Apache / Nginx HTML directory listing of media files
        val body = executeGet(baseUrl, source.apiKey.takeIf { it.isNotBlank() })
        val hrefRegex = Regex("""href=["']([^"']+\.(?:mp4|mkv|webm|m3u8|mpd))["']""", RegexOption.IGNORE_CASE)
        val found = hrefRegex.findAll(body)
            .map { it.groupValues[1] }
            .distinct()
            .take(50)
            .toList()

        if (found.isEmpty()) {
            error("No Jellyfin/Emby movies or direct media links found at $baseUrl")
        }

        return found.mapIndexed { idx, href ->
            val resolved = when {
                href.startsWith("http://", true) || href.startsWith("https://", true) -> href
                href.startsWith("/") -> {
                    val uri = java.net.URI(cleanBase)
                    "${uri.scheme}://${uri.authority}$href"
                }
                else -> "$cleanBase/$href"
            }
            val type = StreamType.inferFromUrl(resolved)
            StreamItem(
                id = "dav_${source.id}_$idx",
                title = extractTitleFromUrl(resolved),
                year = "Server",
                genre = source.name,
                description = "Media file hosted on ${source.name}.",
                durationText = "Server VOD",
                qualityBadge = type.badge,
                sourceLabel = source.name,
                directUrl = resolved,
                streamType = type,
                isCustomSource = true
            )
        }
    }

    private fun executeGet(url: String, apiKey: String? = null): String {
        val client = networkManager.getProbeClient().client
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", "QuantumDownloader/StreamHub (Android)")
            .header("Accept", "*/*")
        if (!apiKey.isNullOrBlank()) {
            builder.header("X-Emby-Token", apiKey.trim())
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code} from ${response.request.url.host}")
            }
            return response.body?.string().orEmpty()
        }
    }

    private fun parseDescription(raw: Any?): String {
        val text = when (raw) {
            is String -> raw
            is org.json.JSONArray -> raw.optString(0)
            else -> ""
        }
        return text
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(420)
    }

    private fun parsePrimaryGenre(raw: Any?, fallback: String): String {
        val candidate = when (raw) {
            is String -> raw.split(",", ";").firstOrNull().orEmpty()
            is org.json.JSONArray -> raw.optString(0)
            else -> ""
        }.trim()
        return if (candidate.isNotBlank() && candidate.length in 3..22) {
            candidate.replaceFirstChar { it.uppercase() }
        } else {
            fallback
        }
    }

    private fun normalizeHttpUrl(raw: String): String? {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            null
        }
    }

    private fun extractTitleFromUrl(url: String): String {
        val segment = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')
        return runCatching {
            java.net.URLDecoder.decode(segment, "UTF-8")
        }.getOrDefault(segment)
            .replace(Regex("[._-]+"), " ")
            .trim()
            .ifBlank { "Custom Stream" }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
