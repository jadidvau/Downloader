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
    val archiveIdentifier: String? = null,
    val directUrl: String? = null,
    val streamType: StreamType = StreamType.MP4,
    val isCustomSource: Boolean = false
) {
    val isResolvable: Boolean
        get() = !directUrl.isNullOrBlank() || !archiveIdentifier.isNullOrBlank()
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
