package com.example.stream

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
    val isCustomSource: Boolean = false
) {
    val isResolvable: Boolean
        get() = !directUrl.isNullOrBlank() || !archiveIdentifier.isNullOrBlank() || !imdbId.isNullOrBlank()
}

data class CustomStreamSource(
    val id: String,
    val name: String,
    val url: String,
    val type: CustomSourceType,
    val apiKey: String = "",
    val addedAtMs: Long = System.currentTimeMillis()
)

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
    val initialPositionMs: Long = 0L
)

data class AddonCatalogRef(
    val type: String,
    val id: String,
    val name: String,
    val supportsSearch: Boolean = false
)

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

data class ResolvedAddonStream(
    val addonId: String,
    val addonName: String,
    val title: String,
    val description: String,
    val url: String,
    val streamType: StreamType,
    val qualityLabel: String = "HD",
    val isExternal: Boolean = false
)
