package com.example.stream

import android.content.Context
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
    val popularMovies: List<StreamItem>,
    val popularSeries: List<StreamItem>,
    val topRatedMovies: List<StreamItem>,
    val classicCinema: List<StreamItem>,
    val sciFiMystery: List<StreamItem>,
    val documentaries: List<StreamItem>,
    val extraAddonRows: List<Pair<String, List<StreamItem>>> = emptyList()
)

class StreamCatalogRepository(
    private val context: Context,
    private val networkManager: NetworkInterfaceManager,
    private val addonManager: AddonManager
) {
    private val resolvedUrlCache = ConcurrentHashMap<String, Pair<String, StreamType>>()

    suspend fun loadSelectedCatalogCached(option: CatalogOption): CachedCatalogResult? {
        if (option.addonId == AddonManager.ARCHIVE_ADDON_ID) {
            return null
        }
        val addon = addonManager.getCurrentAddons()
            .firstOrNull { it.id == option.addonId && it.isEnabled }
            ?: return null
        return addonManager.readCachedCatalog(
            addon = addon,
            type = option.mediaType,
            catalogId = option.catalogId,
            searchQuery = option.searchQuery,
            genreFilter = option.genreFilter,
            skip = 0
        )
    }

    suspend fun loadSelectedCatalogPage(
        option: CatalogOption,
        page: Int,
        pageSize: Int = 24,
        forceRefresh: Boolean = false
    ): List<StreamItem> {
        val skip = page * pageSize
        if (option.addonId == AddonManager.ARCHIVE_ADDON_ID) {
            return fetchArchiveQuery(
                query = "mediatype:movies AND collection:(classic_movies OR feature_films)",
                sort = "downloads desc",
                rows = pageSize,
                page = page + 1,
                genreFallback = "Public Domain",
                forceRefresh = forceRefresh
            )
        }
        val addons = addonManager.getCurrentAddons()
        val addon = addons.firstOrNull { it.id == option.addonId && it.isEnabled }
            ?: addons.firstOrNull { it.id == AddonManager.CINEMETA_ID && it.isEnabled }
            ?: return emptyList()

        val fetched = addonManager.fetchCatalog(
            addon = addon,
            type = option.mediaType,
            catalogId = option.catalogId,
            searchQuery = option.searchQuery,
            genreFilter = option.genreFilter,
            skip = skip,
            forceRefresh = forceRefresh
        )
        // Return compact first page slice for instant rendering while pagination loads more
        return if (page == 0 && fetched.size > pageSize) fetched.take(pageSize) else fetched
    }

    suspend fun loadDiscoverWallCached(mediaType: String): CachedCatalogResult? {
        val addons = addonManager.getCurrentAddons().filter { it.isEnabled }
        val cinemeta = addons.firstOrNull { it.id == AddonManager.CINEMETA_ID } ?: return null
        return when (mediaType) {
            "movie" -> addonManager.readCachedCatalog(cinemeta, "movie", "top", skip = 0)
            "series" -> addonManager.readCachedCatalog(cinemeta, "series", "top", skip = 0)
            else -> coroutineScope {
                val movDef = async { addonManager.readCachedCatalog(cinemeta, "movie", "top", skip = 0) }
                val serDef = async { addonManager.readCachedCatalog(cinemeta, "series", "top", skip = 0) }
                val mov = movDef.await()
                val ser = serDef.await()
                val combined = withContext(Dispatchers.Default) {
                    interleaveLists(mov?.items.orEmpty(), ser?.items.orEmpty())
                }
                if (combined.isEmpty()) null
                else CachedCatalogResult(
                    items = combined,
                    isStale = (mov?.isStale ?: true) || (ser?.isStale ?: true)
                )
            }
        }
    }

    suspend fun loadDiscoverWallPage(
        mediaType: String,
        skip: Int,
        forceRefresh: Boolean = false
    ): List<StreamItem> = coroutineScope {
        val addons = addonManager.getCurrentAddons().filter { it.isEnabled }
        val cinemeta = addons.firstOrNull { it.id == AddonManager.CINEMETA_ID } ?: return@coroutineScope emptyList()
        when (mediaType) {
            "movie" -> addonManager.fetchCatalog(
                addon = cinemeta,
                type = "movie",
                catalogId = "top",
                skip = skip,
                forceRefresh = forceRefresh
            )
            "series" -> addonManager.fetchCatalog(
                addon = cinemeta,
                type = "series",
                catalogId = "top",
                skip = skip,
                forceRefresh = forceRefresh
            )
            else -> {
                val movDef = async {
                    addonManager.fetchCatalog(
                        addon = cinemeta,
                        type = "movie",
                        catalogId = "top",
                        skip = skip,
                        forceRefresh = forceRefresh
                    )
                }
                val serDef = async {
                    addonManager.fetchCatalog(
                        addon = cinemeta,
                        type = "series",
                        catalogId = "top",
                        skip = skip,
                        forceRefresh = forceRefresh
                    )
                }
                val mov = movDef.await()
                val ser = serDef.await()
                withContext(Dispatchers.Default) {
                    interleaveLists(mov, ser)
                }
            }
        }
    }

    suspend fun filterItemsOffMain(
        items: List<StreamItem>,
        query: String,
        mediaType: String = "all"
    ): List<StreamItem> = withContext(Dispatchers.Default) {
        val trimmed = query.trim()
        items.filter { item ->
            val typeOk = mediaType == "all" || item.mediaType.equals(mediaType, ignoreCase = true)
            val queryOk = trimmed.isEmpty() ||
                item.title.contains(trimmed, ignoreCase = true) ||
                item.genre.contains(trimmed, ignoreCase = true) ||
                item.year.contains(trimmed, ignoreCase = true) ||
                item.sourceLabel.contains(trimmed, ignoreCase = true)
            typeOk && queryOk
        }
    }

    private fun interleaveLists(first: List<StreamItem>, second: List<StreamItem>): List<StreamItem> {
        val out = ArrayList<StreamItem>(first.size + second.size)
        val maxLen = maxOf(first.size, second.size)
        for (i in 0 until maxLen) {
            if (i < first.size) out.add(first[i])
            if (i < second.size) out.add(second[i])
        }
        return out.distinctBy { it.id }
    }

    suspend fun loadCachedSnapshot(): StreamCatalogSnapshot? = coroutineScope {
        val addons = addonManager.getCurrentAddons().filter { it.isEnabled }
        val cinemeta = addons.firstOrNull { it.id == AddonManager.CINEMETA_ID } ?: return@coroutineScope null
        val popMov = async { addonManager.readCachedCatalog(cinemeta, "movie", "top")?.items.orEmpty() }
        val popSer = async { addonManager.readCachedCatalog(cinemeta, "series", "top")?.items.orEmpty() }
        val topRat = async { addonManager.readCachedCatalog(cinemeta, "movie", "imdbRating")?.items.orEmpty() }
        val movies = popMov.await().take(24)
        val series = popSer.await().take(24)
        val rated = topRat.await().take(24)
        if (movies.isEmpty() && series.isEmpty() && rated.isEmpty()) return@coroutineScope null
        val top10 = movies.ifEmpty { series }.take(10)
        val featured = top10.firstOrNull { it.backdropUrl.isNotBlank() && it.description.length > 30 }
            ?: top10.firstOrNull()
        StreamCatalogSnapshot(
            featuredItem = featured,
            top10 = top10,
            popularMovies = movies,
            popularSeries = series,
            topRatedMovies = rated,
            classicCinema = emptyList(),
            sciFiMystery = emptyList(),
            documentaries = emptyList()
        )
    }

    suspend fun loadCatalog(forceRefresh: Boolean = false): StreamCatalogSnapshot = coroutineScope {
        val addons = addonManager.getCurrentAddons().filter { it.isEnabled }
        val cinemeta = addons.firstOrNull { it.id == AddonManager.CINEMETA_ID }
        val archiveEnabled = addons.any { it.id == AddonManager.ARCHIVE_ADDON_ID }

        val popularMoviesDef = async {
            if (cinemeta != null) {
                addonManager.fetchCatalog(cinemeta, "movie", "top", forceRefresh = forceRefresh).take(24)
            } else emptyList()
        }
        val popularSeriesDef = async {
            if (cinemeta != null) {
                addonManager.fetchCatalog(cinemeta, "series", "top", forceRefresh = forceRefresh).take(24)
            } else emptyList()
        }
        val topRatedMoviesDef = async {
            if (cinemeta != null) {
                addonManager.fetchCatalog(cinemeta, "movie", "imdbRating", forceRefresh = forceRefresh).take(24)
            } else emptyList()
        }

        // Fast first-page fetches (24 items each) for Public Domain Internet Archive rows
        val classicDef = async {
            if (archiveEnabled) {
                fetchArchiveQuery(
                    query = "mediatype:movies AND collection:(classic_movies OR feature_films)",
                    sort = "downloads desc",
                    rows = 24,
                    page = 1,
                    genreFallback = "Classic Cinema",
                    forceRefresh = forceRefresh
                )
            } else emptyList()
        }
        val sciFiDef = async {
            if (archiveEnabled) {
                fetchArchiveQuery(
                    query = "mediatype:movies AND collection:feature_films AND (subject:sci-fi OR subject:\"science fiction\" OR subject:mystery OR subject:thriller OR subject:horror)",
                    sort = "downloads desc",
                    rows = 24,
                    page = 1,
                    genreFallback = "Sci-Fi & Mystery",
                    forceRefresh = forceRefresh
                )
            } else emptyList()
        }
        val docsDef = async {
            if (archiveEnabled) {
                fetchArchiveQuery(
                    query = "mediatype:movies AND (subject:documentary OR collection:prelinger)",
                    sort = "downloads desc",
                    rows = 24,
                    page = 1,
                    genreFallback = "Documentary",
                    forceRefresh = forceRefresh
                )
            } else emptyList()
        }

        val thirdPartyCatalogAddons = addons.filter {
            !it.isBuiltIn && it.providesCatalog && it.catalogs.isNotEmpty()
        }
        val extraRowDefs = thirdPartyCatalogAddons.map { addon ->
            async {
                val cat = addon.catalogs.first()
                val items = addonManager.fetchCatalog(
                    addon = addon,
                    type = cat.type,
                    catalogId = cat.id,
                    forceRefresh = forceRefresh
                ).take(24)
                "${addon.name} • ${cat.name}" to items
            }
        }

        val popularMovies = popularMoviesDef.await()
        val popularSeries = popularSeriesDef.await()
        val topRatedMovies = topRatedMoviesDef.await()
        val classics = classicDef.await()
        val sciFi = sciFiDef.await()
        val docs = docsDef.await()
        val extraRows = extraRowDefs.map { it.await() }.filter { it.second.isNotEmpty() }

        val top10 = when {
            popularMovies.isNotEmpty() -> popularMovies.take(10)
            popularSeries.isNotEmpty() -> popularSeries.take(10)
            else -> classics.take(10)
        }
        val featured = top10.firstOrNull { it.backdropUrl.isNotBlank() && it.description.length > 30 }
            ?: top10.firstOrNull()
            ?: classics.firstOrNull()

        StreamCatalogSnapshot(
            featuredItem = featured,
            top10 = top10,
            popularMovies = popularMovies,
            popularSeries = popularSeries,
            topRatedMovies = topRatedMovies,
            classicCinema = classics,
            sciFiMystery = sciFi,
            documentaries = docs,
            extraAddonRows = extraRows
        )
    }

    suspend fun searchAllCatalogs(
        query: String,
        genreFilter: String? = null,
        yearFilter: String? = null
    ): List<StreamItem> = coroutineScope {
        val addons = addonManager.getCurrentAddons().filter { it.isEnabled }
        val cinemeta = addons.firstOrNull { it.id == AddonManager.CINEMETA_ID }
        val archiveEnabled = addons.any { it.id == AddonManager.ARCHIVE_ADDON_ID }
        val trimmed = query.trim()

        val cinMoviesDef = async {
            if (cinemeta != null && trimmed.isNotEmpty()) {
                addonManager.fetchCatalog(cinemeta, "movie", "top", searchQuery = trimmed)
            } else emptyList()
        }
        val cinSeriesDef = async {
            if (cinemeta != null && trimmed.isNotEmpty()) {
                addonManager.fetchCatalog(cinemeta, "series", "top", searchQuery = trimmed)
            } else emptyList()
        }
        val archiveDef = async {
            if (archiveEnabled) {
                searchArchive(trimmed, genreFilter, yearFilter)
            } else emptyList()
        }

        val combined = (cinMoviesDef.await() + cinSeriesDef.await() + archiveDef.await())
            .distinctBy { it.id }

        combined.filter { item ->
            val matchesGenre = genreFilter.isNullOrBlank() || genreFilter == "All" ||
                item.genre.contains(genreFilter, ignoreCase = true) ||
                item.description.contains(genreFilter, ignoreCase = true)
            val matchesYear = when (yearFilter) {
                null, "", "All" -> true
                "Pre-1950" -> (item.year.toIntOrNull() ?: 9999) < 1950
                "1950s" -> (item.year.toIntOrNull() ?: 0) in 1950..1959
                "1960s" -> (item.year.toIntOrNull() ?: 0) in 1960..1969
                "1970s+" -> (item.year.toIntOrNull() ?: 0) >= 1970
                else -> true
            }
            matchesGenre && matchesYear
        }
    }

    private suspend fun searchArchive(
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
            page = 1,
            genreFallback = genreFilter ?: "Archive",
            forceRefresh = trimmed.isNotEmpty()
        )
    }

    suspend fun resolvePlayableStreamUrl(item: StreamItem): Result<Pair<String, StreamType>> {
        val direct = item.directUrl
        if (!direct.isNullOrBlank()) {
            return Result.success(direct to item.streamType)
        }
        val identifier = item.archiveIdentifier
            ?: return Result.failure(IllegalArgumentException("Install a stream addon or pick a Public Domain title to play"))

        resolvedUrlCache[identifier]?.let { return Result.success(it) }

        return withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://archive.org/metadata/${encode(identifier)}"
                val body = addonManager.executeGet(url, forceRefresh = false)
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
                                addonId = AddonManager.CUSTOM_ADDON_ID,
                                directUrl = safeUrl,
                                streamType = StreamType.inferFromUrl(safeUrl),
                                isCustomSource = true
                            )
                        )
                    }

                    CustomSourceType.M3U_PLAYLIST -> {
                        val content = executeRawGet(safeUrl)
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
        page: Int = 1,
        genreFallback: String,
        forceRefresh: Boolean
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append("https://archive.org/advancedsearch.php?q=")
                append(encode(query))
                append("&fl[]=identifier&fl[]=title&fl[]=description&fl[]=year&fl[]=subject&fl[]=downloads")
                append("&sort[]=").append(encode(sort))
                append("&rows=").append(rows)
                append("&page=").append(page)
                append("&output=json")
            }
            val body = addonManager.executeGet(url, forceRefresh = forceRefresh)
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
                            sourceLabel = "Public Domain",
                            mediaType = "movie",
                            addonId = AddonManager.ARCHIVE_ADDON_ID,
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
                        addonId = AddonManager.CUSTOM_ADDON_ID,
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
        val jellyfinItems = runCatching {
            val apiParam = if (source.apiKey.isNotBlank()) {
                "&api_key=${encode(source.apiKey.trim())}"
            } else {
                ""
            }
            val listUrl = "$cleanBase/Items?Recursive=true&IncludeItemTypes=Movie&Limit=50$apiParam"
            val body = executeRawGet(listUrl, source.apiKey.takeIf { it.isNotBlank() })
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
                            addonId = AddonManager.CUSTOM_ADDON_ID,
                            directUrl = streamUrl,
                            streamType = StreamType.MP4,
                            isCustomSource = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())

        if (jellyfinItems.isNotEmpty()) return jellyfinItems

        val body = executeRawGet(baseUrl, source.apiKey.takeIf { it.isNotBlank() })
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
                addonId = AddonManager.CUSTOM_ADDON_ID,
                directUrl = resolved,
                streamType = type,
                isCustomSource = true
            )
        }
    }

    private fun executeRawGet(url: String, apiKey: String? = null): String {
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
