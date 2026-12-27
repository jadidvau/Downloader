package com.example.stream

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest

private val Context.addonDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "quantum_addon_store"
)

data class CachedCatalogResult(
    val items: List<StreamItem>,
    val isStale: Boolean
)

class AddonManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        const val CINEMETA_ID = "com.linvo.cinemeta"
        const val CINEMETA_MANIFEST_URL = "https://v3-cinemeta.strem.io/manifest.json"
        const val ARCHIVE_ADDON_ID = "org.quantum.archive"
        const val CUSTOM_ADDON_ID = "org.quantum.custom"

        private const val CACHE_TTL_MS = 30L * 60L * 1000L // 30 minutes
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

        fun builtInAddons(): List<InstalledAddon> = listOf(
            InstalledAddon(
                id = CINEMETA_ID,
                name = "Cinemeta",
                version = "3.0.14",
                description = "Official movie & series catalog with high-res posters, backdrops, ratings, synopses, and search.",
                logo = "https://v3-cinemeta.strem.io/logo.png",
                manifestUrl = CINEMETA_MANIFEST_URL,
                transportBaseUrl = "https://v3-cinemeta.strem.io",
                types = listOf("movie", "series"),
                resources = listOf("catalog", "meta"),
                catalogs = listOf(
                    AddonCatalogRef("movie", "top", "Popular Movies", supportsSearch = true),
                    AddonCatalogRef("series", "top", "Popular Series", supportsSearch = true),
                    AddonCatalogRef("movie", "imdbRating", "Top Rated Movies", supportsSearch = false),
                    AddonCatalogRef("series", "imdbRating", "Top Rated Series", supportsSearch = false),
                    AddonCatalogRef("movie", "year", "New Releases", supportsSearch = false)
                ),
                configurable = false,
                isBuiltIn = true,
                isEnabled = true,
                orderIndex = 0
            ),
            InstalledAddon(
                id = ARCHIVE_ADDON_ID,
                name = "Public Domain Movies",
                version = "1.2.0",
                description = "Expanded Internet Archive collection of free legal classic films, sci-fi, and documentaries with direct MP4 streams.",
                logo = "",
                manifestUrl = "https://archive.org",
                transportBaseUrl = "https://archive.org",
                types = listOf("movie"),
                resources = listOf("catalog", "stream"),
                catalogs = listOf(
                    AddonCatalogRef("movie", "classic_movies", "Classic Cinema", supportsSearch = true),
                    AddonCatalogRef("movie", "scifi_mystery", "Sci-Fi & Mystery", supportsSearch = true),
                    AddonCatalogRef("movie", "documentaries", "Documentaries", supportsSearch = true)
                ),
                configurable = false,
                isBuiltIn = true,
                isEnabled = true,
                orderIndex = 1
            ),
            InstalledAddon(
                id = CUSTOM_ADDON_ID,
                name = "Live TV & Custom Playlists",
                version = "1.1.0",
                description = "Built-in free-to-air legal M3U/M3U8 playlists (Movies, Free-TV HD, Bangladesh, Bengali, Sports, News & more), plus your own M3U/MP4/HLS links and Jellyfin/Emby servers.",
                logo = "",
                manifestUrl = "quantum://custom-sources",
                transportBaseUrl = "quantum://custom-sources",
                types = listOf("movie", "series", "channel"),
                resources = listOf("catalog", "stream"),
                catalogs = listOf(
                    AddonCatalogRef("channel", "custom", "My Custom Sources", supportsSearch = true)
                ),
                configurable = true,
                isBuiltIn = true,
                isEnabled = true,
                orderIndex = 2
            )
        )
    }

    private object Keys {
        val ADDONS_JSON = stringPreferencesKey("installed_addons_json")
    }

    private val jsonCacheDir: File by lazy {
        File(context.cacheDir, "catalog_cache").apply { mkdirs() }
    }

    val addons: Flow<List<InstalledAddon>> = context.addonDataStore.data.map { prefs ->
        val raw = prefs[Keys.ADDONS_JSON]
        val saved = decodeAddons(raw)
        val merged = mergeWithBuiltIns(saved)
        merged.sortedBy { it.orderIndex }
    }

    suspend fun getCurrentAddons(): List<InstalledAddon> = addons.first()

    suspend fun installAddonFromUrl(rawInput: String): Result<InstalledAddon> =
        withContext(Dispatchers.IO) {
            runCatching {
                val manifestUrl = normalizeManifestUrl(rawInput)
                    ?: error("Enter a valid manifest.json or stremio:// URL")
                val body = executeGet(manifestUrl, forceRefresh = true)
                val manifestJson = JSONObject(body)
                val parsed = parseManifest(manifestJson, manifestUrl)
                    ?: error("Invalid Stremio manifest: missing id or name")

                context.addonDataStore.edit { prefs ->
                    val current = mergeWithBuiltIns(decodeAddons(prefs[Keys.ADDONS_JSON])).toMutableList()
                    val existingIndex = current.indexOfFirst {
                        it.id.equals(parsed.id, ignoreCase = true) ||
                            it.manifestUrl.equals(parsed.manifestUrl, ignoreCase = true)
                    }
                    if (existingIndex >= 0) {
                        val existing = current[existingIndex]
                        current[existingIndex] = parsed.copy(
                            isBuiltIn = existing.isBuiltIn,
                            isEnabled = true,
                            orderIndex = existing.orderIndex
                        )
                    } else {
                        val nextOrder = (current.maxOfOrNull { it.orderIndex } ?: -1) + 1
                        current.add(parsed.copy(isEnabled = true, orderIndex = nextOrder))
                    }
                    prefs[Keys.ADDONS_JSON] = encodeAddons(reindex(current))
                }
                parsed
            }
        }

    suspend fun uninstallAddon(addonId: String) {
        context.addonDataStore.edit { prefs ->
            val current = mergeWithBuiltIns(decodeAddons(prefs[Keys.ADDONS_JSON])).toMutableList()
            val idx = current.indexOfFirst { it.id == addonId }
            if (idx < 0) return@edit
            if (current[idx].isBuiltIn) {
                current[idx] = current[idx].copy(isEnabled = false)
            } else {
                current.removeAt(idx)
            }
            prefs[Keys.ADDONS_JSON] = encodeAddons(reindex(current))
        }
    }

    suspend fun toggleAddonEnabled(addonId: String) {
        context.addonDataStore.edit { prefs ->
            val current = mergeWithBuiltIns(decodeAddons(prefs[Keys.ADDONS_JSON])).toMutableList()
            val idx = current.indexOfFirst { it.id == addonId }
            if (idx < 0) return@edit
            current[idx] = current[idx].copy(isEnabled = !current[idx].isEnabled)
            prefs[Keys.ADDONS_JSON] = encodeAddons(reindex(current))
        }
    }

    suspend fun moveAddon(addonId: String, delta: Int) {
        context.addonDataStore.edit { prefs ->
            val current = mergeWithBuiltIns(decodeAddons(prefs[Keys.ADDONS_JSON]))
                .sortedBy { it.orderIndex }
                .toMutableList()
            val idx = current.indexOfFirst { it.id == addonId }
            if (idx < 0) return@edit
            val target = (idx + delta).coerceIn(0, current.lastIndex)
            if (target == idx) return@edit
            val moved = current.removeAt(idx)
            current.add(target, moved)
            prefs[Keys.ADDONS_JSON] = encodeAddons(reindex(current))
        }
    }

    fun openAddonConfigure(addon: InstalledAddon): Boolean {
        val url = addon.configurationUrl
            ?: addon.transportBaseUrl.takeIf { it.startsWith("http", ignoreCase = true) }
                ?.let { "${it.trimEnd('/')}/configure" }
            ?: return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun buildCatalogOptions(addons: List<InstalledAddon>): List<CatalogOption> {
        val dynamicOptions = addons
            .filter { it.isEnabled && !it.isBuiltIn && it.catalogs.isNotEmpty() }
            .flatMap { addon ->
                addon.catalogs.map { cat ->
                    CatalogOption(
                        id = "dyn_${addon.id}_${cat.type}_${cat.id}",
                        label = "${cat.name} (${addon.name})",
                        group = "Installed Addons",
                        mediaType = cat.type,
                        addonId = addon.id,
                        catalogId = cat.id,
                        isDynamicAddonCatalog = true
                    )
                }
            }
        return BuiltInCatalogs.all + dynamicOptions
    }

    fun buildCatalogUrl(
        addon: InstalledAddon,
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genreFilter: String? = null,
        skip: Int = 0
    ): String {
        val base = addon.transportBaseUrl.trimEnd('/')
        val encodedType = encodePath(type)
        val encodedId = encodePath(catalogId)
        val extras = mutableListOf<String>()
        if (!searchQuery.isNullOrBlank()) {
            extras += "search=${encodePath(searchQuery.trim())}"
        }
        if (!genreFilter.isNullOrBlank() && genreFilter != "All") {
            extras += "genre=${encodePath(genreFilter.trim())}"
        }
        if (skip > 0) {
            extras += "skip=$skip"
        }
        return if (extras.isEmpty()) {
            "$base/catalog/$encodedType/$encodedId.json"
        } else {
            "$base/catalog/$encodedType/$encodedId/${extras.joinToString("&")}.json"
        }
    }

    suspend fun readCachedCatalog(
        addon: InstalledAddon,
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genreFilter: String? = null,
        skip: Int = 0
    ): CachedCatalogResult? = withContext(Dispatchers.IO) {
        if (!addon.transportBaseUrl.startsWith("http", ignoreCase = true)) return@withContext null
        val url = buildCatalogUrl(addon, type, catalogId, searchQuery, genreFilter, skip)
        val cacheKey = "${addon.id}_${type}_${catalogId}_${searchQuery.orEmpty()}_${genreFilter.orEmpty()}_$skip"
        val cacheFile = File(jsonCacheDir, "${sha256(cacheKey)}.json")
        val fallbackFile = File(jsonCacheDir, "${sha256(url)}.json")
        val target = when {
            cacheFile.exists() -> cacheFile
            fallbackFile.exists() -> fallbackFile
            else -> return@withContext null
        }
        val body = runCatching { target.readText() }.getOrNull().orEmpty()
        if (body.isBlank()) return@withContext null
        val isStale = (System.currentTimeMillis() - target.lastModified()) > CACHE_TTL_MS
        val items = withContext(Dispatchers.Default) {
            runCatching { parseCatalogBody(body, addon, type) }.getOrDefault(emptyList())
        }
        if (items.isEmpty()) null else CachedCatalogResult(items = items, isStale = isStale)
    }

    suspend fun fetchCatalog(
        addon: InstalledAddon,
        type: String,
        catalogId: String,
        searchQuery: String? = null,
        genreFilter: String? = null,
        skip: Int = 0,
        forceRefresh: Boolean = false
    ): List<StreamItem> = withContext(Dispatchers.IO) {
        if (!addon.transportBaseUrl.startsWith("http", ignoreCase = true)) return@withContext emptyList()
        val url = buildCatalogUrl(addon, type, catalogId, searchQuery, genreFilter, skip)
        val cacheKey = "${addon.id}_${type}_${catalogId}_${searchQuery.orEmpty()}_${genreFilter.orEmpty()}_$skip"
        val useCache = !forceRefresh
        runCatching {
            val body = executeGet(url, forceRefresh = !useCache, customCacheKey = cacheKey)
            withContext(Dispatchers.Default) {
                parseCatalogBody(body, addon, type)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseCatalogBody(
        body: String,
        addon: InstalledAddon,
        fallbackType: String
    ): List<StreamItem> {
        val metas = JSONObject(body).optJSONArray("metas") ?: return emptyList()
        return buildList(metas.length()) {
            for (i in 0 until metas.length()) {
                val obj = metas.optJSONObject(i) ?: continue
                val item = parseMetaObject(obj, addon, fallbackType = fallbackType) ?: continue
                add(item)
            }
        }
    }

    suspend fun fetchMeta(
        item: StreamItem,
        forceRefresh: Boolean = false
    ): StreamItem? = withContext(Dispatchers.IO) {
        val id = item.imdbId ?: item.id.takeIf { it.startsWith("tt") } ?: return@withContext null
        val enabledMetaAddons = getCurrentAddons()
            .filter { it.isEnabled && it.providesMeta && it.transportBaseUrl.startsWith("http", ignoreCase = true) }
        for (addon in enabledMetaAddons) {
            val url = "${addon.transportBaseUrl.trimEnd('/')}/meta/${encodePath(item.mediaType)}/${encodePath(id)}.json"
            val enriched = runCatching {
                val body = executeGet(url, forceRefresh = forceRefresh)
                val meta = JSONObject(body).optJSONObject("meta") ?: return@runCatching null
                parseMetaObject(meta, addon, fallbackType = item.mediaType)
            }.getOrNull()
            if (enriched != null) {
                return@withContext item.copy(
                    description = enriched.description.ifBlank { item.description },
                    backdropUrl = enriched.backdropUrl.ifBlank { item.backdropUrl },
                    posterUrl = enriched.posterUrl.ifBlank { item.posterUrl },
                    durationText = enriched.durationText.ifBlank { item.durationText },
                    rating = enriched.rating.ifBlank { item.rating },
                    genre = enriched.genre.ifBlank { item.genre },
                    year = enriched.year.ifBlank { item.year }
                )
            }
        }
        null
    }

    suspend fun fetchStreamsFromAllAddons(
        type: String,
        imdbId: String
    ): List<ResolvedAddonStream> = coroutineScope {
        val streamAddons = getCurrentAddons()
            .filter {
                it.isEnabled &&
                    it.providesStream &&
                    it.id != ARCHIVE_ADDON_ID &&
                    it.id != CUSTOM_ADDON_ID &&
                    it.transportBaseUrl.startsWith("http", ignoreCase = true)
            }
        if (streamAddons.isEmpty()) return@coroutineScope emptyList()

        val results = streamAddons.map { addon ->
            async(Dispatchers.IO) {
                val url = "${addon.transportBaseUrl.trimEnd('/')}/stream/${encodePath(type)}/${encodePath(imdbId)}.json"
                runCatching {
                    val body = executeGet(url, forceRefresh = true)
                    val streams = JSONObject(body).optJSONArray("streams") ?: return@runCatching emptyList()
                    buildList {
                        for (i in 0 until streams.length()) {
                            val obj = streams.optJSONObject(i) ?: continue
                            val directUrl = obj.optString("url").trim().takeIf {
                                it.startsWith("http://", true) || it.startsWith("https://", true)
                            }
                            val externalUrl = obj.optString("externalUrl").trim().takeIf {
                                it.startsWith("http://", true) || it.startsWith("https://", true)
                            }
                            val finalUrl = directUrl ?: externalUrl ?: continue
                            val rawName = obj.optString("name", addon.name).trim()
                            val rawTitle = obj.optString("title", obj.optString("description", "")).trim()
                            val qualityLabel = extractQualityLabel("$rawName $rawTitle")
                            val streamType = StreamType.inferFromUrl(finalUrl)
                            val proxyHeadersMap = buildMap {
                                val reqHeaders = obj.optJSONObject("behaviorHints")
                                    ?.optJSONObject("proxyHeaders")
                                    ?.optJSONObject("request")
                                if (reqHeaders != null) {
                                    val keys = reqHeaders.keys()
                                    while (keys.hasNext()) {
                                        val key = keys.next()?.trim().orEmpty()
                                        val value = reqHeaders.optString(key, "").trim()
                                        if (key.isNotEmpty() && value.isNotEmpty()) {
                                            put(key, value)
                                        }
                                    }
                                }
                            }
                            add(
                                ResolvedAddonStream(
                                    addonId = addon.id,
                                    addonName = addon.name,
                                    title = rawName.ifBlank { addon.name },
                                    description = rawTitle.replace("\n", " • ").take(180),
                                    url = finalUrl,
                                    streamType = streamType,
                                    qualityLabel = qualityLabel,
                                    isExternal = directUrl == null,
                                    headers = proxyHeadersMap
                                )
                            )
                        }
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll()

        results.flatten()
    }

    suspend fun clearJsonCache() = withContext(Dispatchers.IO) {
        jsonCacheDir.listFiles()?.forEach { it.delete() }
    }

    fun executeGet(
        url: String,
        forceRefresh: Boolean = false,
        customCacheKey: String? = null
    ): String {
        val keySource = customCacheKey ?: url
        val cacheFile = File(jsonCacheDir, "${sha256(keySource)}.json")
        if (!forceRefresh && cacheFile.exists()) {
            val age = System.currentTimeMillis() - cacheFile.lastModified()
            if (age in 0L..CACHE_TTL_MS) {
                val cached = runCatching { cacheFile.readText() }.getOrNull()
                if (!cached.isNullOrBlank()) return cached
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (cacheFile.exists()) {
                    val stale = runCatching { cacheFile.readText() }.getOrNull()
                    if (!stale.isNullOrBlank()) return stale
                }
                error("HTTP ${response.code} from ${response.request.url.host}")
            }
            val body = response.body?.string().orEmpty()
            if (body.isNotBlank()) {
                runCatching { cacheFile.writeText(body) }
            }
            return body
        }
    }

    fun normalizeManifestUrl(raw: String): String? {
        var url = raw.trim()
        if (url.isEmpty()) return null
        if (url.startsWith("stremio://", ignoreCase = true)) {
            url = "https://" + url.removePrefix("stremio://").removePrefix("STREMIO://")
        }
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return null
        }
        val withoutQuery = url.substringBefore('?')
        val query = if ('?' in url) "?" + url.substringAfter('?') else ""
        return if (withoutQuery.endsWith("/manifest.json", ignoreCase = true)) {
            url
        } else {
            "${withoutQuery.trimEnd('/')}/manifest.json$query"
        }
    }

    private fun parseManifest(json: JSONObject, manifestUrl: String): InstalledAddon? {
        val id = json.optString("id").trim()
        val name = json.optString("name").trim()
        if (id.isBlank() || name.isBlank()) return null

        val version = json.optString("version", "1.0.0").trim().ifBlank { "1.0.0" }
        val description = json.optString("description", "").trim()
        val logo = json.optString("logo", json.optString("icon", "")).trim()
        val baseUrl = manifestUrl.substringBefore('?').removeSuffix("/manifest.json").trimEnd('/')

        val types = buildList {
            val arr = json.optJSONArray("types")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }

        val resources = buildList {
            val arr = json.optJSONArray("resources")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val elem = arr.opt(i)
                    when (elem) {
                        is String -> elem.trim().takeIf { it.isNotBlank() }?.let(::add)
                        is JSONObject -> elem.optString("name").trim().takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
        }

        val catalogs = buildList {
            val arr = json.optJSONArray("catalogs")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val cat = arr.optJSONObject(i) ?: continue
                    val catType = cat.optString("type").trim()
                    val catId = cat.optString("id").trim()
                    if (catType.isBlank() || catId.isBlank()) continue
                    val catName = cat.optString("name", catId).trim()
                    val extra = cat.optJSONArray("extra")
                    var supportsSearch = false
                    if (extra != null) {
                        for (j in 0 until extra.length()) {
                            val exObj = extra.optJSONObject(j)
                            if (exObj?.optString("name").equals("search", ignoreCase = true)) {
                                supportsSearch = true
                                break
                            }
                        }
                    }
                    add(AddonCatalogRef(catType, catId, catName, supportsSearch))
                }
            }
        }

        val behaviorHints = json.optJSONObject("behaviorHints")
        val configurable = behaviorHints?.optBoolean("configurable", false) ?: false
        val configUrl = if (configurable) "$baseUrl/configure" else null

        return InstalledAddon(
            id = id,
            name = name,
            version = version,
            description = description.ifBlank { "Stremio-compatible addon ($baseUrl)" },
            logo = logo,
            manifestUrl = manifestUrl,
            transportBaseUrl = baseUrl,
            types = types.distinct(),
            resources = resources.distinct(),
            catalogs = catalogs,
            configurable = configurable,
            configurationUrl = configUrl,
            isBuiltIn = false,
            isEnabled = true
        )
    }

    private fun parseMetaObject(
        obj: JSONObject,
        addon: InstalledAddon,
        fallbackType: String
    ): StreamItem? {
        val rawId = obj.optString("id").trim()
        val name = obj.optString("name").trim()
        if (rawId.isBlank() || name.isBlank()) return null

        val type = obj.optString("type", fallbackType).trim().ifBlank { fallbackType }
        val poster = obj.optString("poster", "").trim()
            .ifBlank {
                if (rawId.startsWith("tt")) "https://images.metahub.space/poster/medium/$rawId/img" else ""
            }
        val background = obj.optString("background", "").trim()
            .ifBlank {
                if (rawId.startsWith("tt")) "https://images.metahub.space/background/medium/$rawId/img" else poster
            }
        val releaseInfo = obj.optString("releaseInfo", obj.optString("year", "")).trim()
        val year = Regex("""\d{4}""").find(releaseInfo)?.value ?: releaseInfo.take(4)
        val rating = obj.optString("imdbRating", "").trim()
        val runtime = obj.optString("runtime", "").trim()
        val description = obj.optString("description", "").trim()

        val genreList = obj.optJSONArray("genres") ?: obj.optJSONArray("genre")
        val primaryGenre = if (genreList != null && genreList.length() > 0) {
            genreList.optString(0).trim()
        } else {
            if (type.equals("series", ignoreCase = true)) "Series" else "Movie"
        }

        val qualityBadge = buildString {
            append(if (type.equals("series", ignoreCase = true)) "SERIES" else "HD")
            if (rating.isNotBlank()) {
                append(" • ★ ")
                append(rating)
            }
        }

        return StreamItem(
            id = "${addon.id}_$rawId",
            title = name,
            year = year,
            genre = primaryGenre.ifBlank { "Featured" },
            description = description.ifBlank {
                "Catalog entry provided by ${addon.name}."
            },
            posterUrl = poster,
            backdropUrl = background.ifBlank { poster },
            durationText = runtime.ifBlank { if (type.equals("series", ignoreCase = true)) "TV Series" else "Feature Film" },
            qualityBadge = qualityBadge,
            sourceLabel = addon.name,
            mediaType = type,
            imdbId = rawId.takeIf { it.startsWith("tt") || addon.id != ARCHIVE_ADDON_ID },
            rating = rating,
            addonId = addon.id,
            streamType = StreamType.MP4,
            isCustomSource = false
        )
    }

    private fun mergeWithBuiltIns(saved: List<InstalledAddon>): List<InstalledAddon> {
        val byId = saved.associateBy { it.id }.toMutableMap()
        val result = mutableListOf<InstalledAddon>()
        saved.forEach { result.add(it) }
        for (builtIn in builtInAddons()) {
            if (!byId.containsKey(builtIn.id)) {
                result.add(builtIn)
            }
        }
        return reindex(result.sortedBy { it.orderIndex })
    }

    private fun reindex(items: List<InstalledAddon>): List<InstalledAddon> =
        items.mapIndexed { index, addon -> addon.copy(orderIndex = index) }

    private fun encodeAddons(addons: List<InstalledAddon>): String {
        val arr = JSONArray()
        addons.forEach { addon ->
            arr.put(
                JSONObject().apply {
                    put("id", addon.id)
                    put("name", addon.name)
                    put("version", addon.version)
                    put("description", addon.description)
                    put("logo", addon.logo)
                    put("manifestUrl", addon.manifestUrl)
                    put("transportBaseUrl", addon.transportBaseUrl)
                    put("types", JSONArray(addon.types))
                    put("resources", JSONArray(addon.resources))
                    put(
                        "catalogs",
                        JSONArray().apply {
                            addon.catalogs.forEach { cat ->
                                put(
                                    JSONObject().apply {
                                        put("type", cat.type)
                                        put("id", cat.id)
                                        put("name", cat.name)
                                        put("supportsSearch", cat.supportsSearch)
                                    }
                                )
                            }
                        }
                    )
                    put("configurable", addon.configurable)
                    put("configurationUrl", addon.configurationUrl ?: "")
                    put("isBuiltIn", addon.isBuiltIn)
                    put("isEnabled", addon.isEnabled)
                    put("orderIndex", addon.orderIndex)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeAddons(raw: String?): List<InstalledAddon> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    val types = obj.optJSONArray("types").toStringList()
                    val resources = obj.optJSONArray("resources").toStringList()
                    val catalogs = obj.optJSONArray("catalogs")?.let { cArr ->
                        buildList(cArr.length()) {
                            for (j in 0 until cArr.length()) {
                                val cObj = cArr.optJSONObject(j) ?: continue
                                val cType = cObj.optString("type")
                                val cId = cObj.optString("id")
                                if (cType.isBlank() || cId.isBlank()) continue
                                add(
                                    AddonCatalogRef(
                                        type = cType,
                                        id = cId,
                                        name = cObj.optString("name", cId),
                                        supportsSearch = cObj.optBoolean("supportsSearch", false)
                                    )
                                )
                            }
                        }
                    }.orEmpty()
                    add(
                        InstalledAddon(
                            id = id,
                            name = name,
                            version = obj.optString("version", "1.0.0"),
                            description = obj.optString("description", ""),
                            logo = obj.optString("logo", ""),
                            manifestUrl = obj.optString("manifestUrl", ""),
                            transportBaseUrl = obj.optString("transportBaseUrl", ""),
                            types = types,
                            resources = resources,
                            catalogs = catalogs,
                            configurable = obj.optBoolean("configurable", false),
                            configurationUrl = obj.optString("configurationUrl").takeIf { it.isNotBlank() },
                            isBuiltIn = obj.optBoolean("isBuiltIn", false),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            orderIndex = obj.optInt("orderIndex", i)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return buildList(length()) {
            for (i in 0 until length()) {
                optString(i).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }

    private fun extractQualityLabel(text: String): String {
        val lower = text.lowercase()
        return when {
            "2160p" in lower || "4k" in lower || "uhd" in lower -> "4K"
            "1440p" in lower -> "1440p"
            "1080p" in lower || "fhd" in lower -> "1080p"
            "720p" in lower -> "720p"
            "480p" in lower -> "480p"
            else -> "HD"
        }
    }

    private fun encodePath(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }
}
