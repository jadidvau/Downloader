package com.example.stream

import androidx.compose.runtime.Immutable

enum class StreamSubTab(val label: String) {
    HOME("Home"),
    LIVE("Live"),
    DISCOVER("Discover"),
    PROFILE("Profile")
}

enum class StreamType(val badge: String, val mimeType: String?) {
    MP4("MP4", "video/mp4"),
    HLS("HLS", "application/x-mpegURL"),
    DASH("DASH", "application/dash+xml");

    companion object {
        fun inferFromUrl(url: String): StreamType {
            val lower = url.lowercase().substringBefore('?')
            return when {
                lower.endsWith(".m3u8") -> HLS
                lower.endsWith(".mpd") -> DASH
                else -> MP4
            }
        }
    }
}

enum class CustomSourceType(val label: String, val hint: String) {
    DIRECT_STREAM(
        label = "Direct Link",
        hint = "https://example.com/movie.mp4 or .m3u8 / .mpd"
    ),
    M3U_PLAYLIST(
        label = "M3U Playlist",
        hint = "https://example.com/playlist.m3u8 or .m3u"
    ),
    SERVER_ENDPOINT(
        label = "Server",
        hint = "Jellyfin, Emby, or WebDAV directory URL"
    )
}

@Immutable
data class StreamItem(
    val id: String,
    val title: String,
    val year: String = "",
    val genre: String = "Classic",
    val description: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val durationText: String = "",
    val qualityBadge: String = "HD",
    val sourceLabel: String = "Internet Archive",
    val mediaType: String = "movie",
    val imdbId: String? = null,
    val rating: String = "",
    val addonId: String? = null,
    val archiveIdentifier: String? = null,
    val directUrl: String? = null,
    val streamType: StreamType = StreamType.MP4,
    val isCustomSource: Boolean = false,
    val headers: Map<String, String> = emptyMap()
) {
    val isResolvable: Boolean
        get() = !directUrl.isNullOrBlank() || !archiveIdentifier.isNullOrBlank() || !imdbId.isNullOrBlank()
}

@Immutable
data class CustomStreamSource(
    val id: String,
    val name: String,
    val url: String,
    val type: CustomSourceType,
    val apiKey: String = "",
    val addedAtMs: Long = System.currentTimeMillis()
)

@Immutable
data class WatchProgress(
    val itemId: String,
    val item: StreamItem,
    val resolvedUrl: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

data class StreamPlaybackRequest(
    val item: StreamItem,
    val resolvedUrl: String,
    val streamType: StreamType,
    val initialPositionMs: Long = 0L,
    val headers: Map<String, String> = emptyMap()
)

@Immutable
data class AddonCatalogRef(
    val type: String,
    val id: String,
    val name: String,
    val supportsSearch: Boolean = false
)

@Immutable
data class InstalledAddon(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val logo: String = "",
    val manifestUrl: String,
    val transportBaseUrl: String,
    val types: List<String> = emptyList(),
    val resources: List<String> = emptyList(),
    val catalogs: List<AddonCatalogRef> = emptyList(),
    val configurable: Boolean = false,
    val configurationUrl: String? = null,
    val isBuiltIn: Boolean = false,
    val isEnabled: Boolean = true,
    val orderIndex: Int = 0
) {
    val providesCatalog: Boolean
        get() = resources.any { it.equals("catalog", ignoreCase = true) } || catalogs.isNotEmpty()
    val providesMeta: Boolean
        get() = resources.any { it.equals("meta", ignoreCase = true) }
    val providesStream: Boolean
        get() = resources.any { it.equals("stream", ignoreCase = true) }
}

@Immutable
data class ResolvedAddonStream(
    val addonId: String,
    val addonName: String,
    val title: String,
    val description: String,
    val url: String,
    val streamType: StreamType,
    val qualityLabel: String = "HD",
    val isExternal: Boolean = false,
    val headers: Map<String, String> = emptyMap()
)

@Immutable
data class CatalogOption(
    val id: String,
    val label: String,
    val group: String,
    val mediaType: String = "movie",
    val addonId: String = AddonManager.CINEMETA_ID,
    val catalogId: String = "top",
    val searchQuery: String? = null,
    val genreFilter: String? = null,
    val isDynamicAddonCatalog: Boolean = false
)

object BuiltInCatalogs {
    const val DEFAULT_ID = "core_popular"

    val all: List<CatalogOption> = listOf(
        // Core
        CatalogOption("core_popular", "Popular", "Core", "movie", AddonManager.CINEMETA_ID, "top"),
        CatalogOption("core_new", "New", "Core", "movie", AddonManager.CINEMETA_ID, "year"),
        CatalogOption("core_featured", "Featured", "Core", "movie", AddonManager.CINEMETA_ID, "imdbRating"),
        CatalogOption("core_trending", "Most Trending", "Core", "series", AddonManager.CINEMETA_ID, "top"),
        CatalogOption("core_recommended", "Recommended", "Core", "series", AddonManager.CINEMETA_ID, "imdbRating"),
        CatalogOption("core_public_domain", "Public Domain Movies", "Core", "movie", AddonManager.ARCHIVE_ADDON_ID, "classic_movies"),

        // IMDb
        CatalogOption("imdb_popular", "IMDb Popular Movies", "IMDb", "movie", AddonManager.CINEMETA_ID, "top"),
        CatalogOption("imdb_trending", "IMDb Trending Movies", "IMDb", "movie", AddonManager.CINEMETA_ID, "year"),
        CatalogOption("imdb_top_rated", "IMDb Top Rated Movies", "IMDb", "movie", AddonManager.CINEMETA_ID, "imdbRating"),

        // OTT Discovery (metadata)
        CatalogOption("ott_netflix", "Netflix", "OTT Discovery", "series", AddonManager.CINEMETA_ID, "top", searchQuery = "Netflix"),
        CatalogOption("ott_prime", "Prime Video", "OTT Discovery", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Prime"),
        CatalogOption("ott_disney", "Disney+", "OTT Discovery", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Disney"),
        CatalogOption("ott_hbomax", "HBO Max", "OTT Discovery", "series", AddonManager.CINEMETA_ID, "top", searchQuery = "HBO"),
        CatalogOption("ott_appletv", "Apple TV+", "OTT Discovery", "series", AddonManager.CINEMETA_ID, "top", searchQuery = "Apple"),

        // Regional & Bangla
        CatalogOption("reg_bengali", "Bengali", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Bengali"),
        CatalogOption("reg_janala_new", "জানালা · নতুন মুভি", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Bangla"),
        CatalogOption("reg_janala_trend", "জানালা · ট্রেন্ডিং", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Kolkata"),
        CatalogOption("reg_hindi", "Hindi", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Hindi"),
        CatalogOption("reg_hindi_dubbed", "Hindi Dubbed", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Bollywood"),
        CatalogOption("reg_tamil", "Tamil", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Tamil"),
        CatalogOption("reg_telugu", "Telugu", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Telugu"),
        CatalogOption("reg_malayalam", "Malayalam", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Malayalam"),
        CatalogOption("reg_kannada", "Kannada", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Kannada"),
        CatalogOption("reg_marathi", "Marathi", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Marathi"),
        CatalogOption("reg_gujarati", "Gujarati", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Gujarati"),
        CatalogOption("reg_punjabi", "Punjabi", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Punjabi"),
        CatalogOption("reg_nollywood", "Nollywood", "Regional & Bangla", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Nollywood"),

        // Genres & Seasonal
        CatalogOption("genre_action", "Action Movies", "Genres & Seasonal", "movie", AddonManager.CINEMETA_ID, "top", genreFilter = "Action"),
        CatalogOption("genre_horror", "Horror Movies", "Genres & Seasonal", "movie", AddonManager.CINEMETA_ID, "top", genreFilter = "Horror"),
        CatalogOption("genre_romance", "Romance", "Genres & Seasonal", "movie", AddonManager.CINEMETA_ID, "top", genreFilter = "Romance"),
        CatalogOption("season_halloween", "Halloween Movies", "Genres & Seasonal", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Halloween"),
        CatalogOption("season_christmas", "Christmas Movies", "Genres & Seasonal", "movie", AddonManager.CINEMETA_ID, "top", searchQuery = "Christmas")
    )
}
