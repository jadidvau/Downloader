package com.example.stream

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.streamDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "quantum_stream_store"
)

class StreamStore(private val context: Context) {
    private object Keys {
        val MY_LIST = stringPreferencesKey("stream_my_list_json")
        val CONTINUE_WATCHING = stringPreferencesKey("stream_continue_watching_json")
        val CUSTOM_SOURCES = stringPreferencesKey("stream_custom_sources_json")
        val SELECTED_CATALOG_ID = stringPreferencesKey("stream_selected_catalog_id")
    }

    val selectedCatalogId: Flow<String> = context.streamDataStore.data.map { prefs ->
        prefs[Keys.SELECTED_CATALOG_ID].orEmpty().ifBlank { BuiltInCatalogs.DEFAULT_ID }
    }

    suspend fun setSelectedCatalogId(catalogId: String) {
        context.streamDataStore.edit { prefs ->
            prefs[Keys.SELECTED_CATALOG_ID] = catalogId
        }
    }

    val myList: Flow<List<StreamItem>> = context.streamDataStore.data.map { prefs ->
        decodeStreamItems(prefs[Keys.MY_LIST])
    }

    val continueWatching: Flow<List<WatchProgress>> = context.streamDataStore.data.map { prefs ->
        decodeWatchProgress(prefs[Keys.CONTINUE_WATCHING])
            .sortedByDescending { it.updatedAtMs }
    }

    val customSources: Flow<List<CustomStreamSource>> = context.streamDataStore.data.map { prefs ->
        decodeCustomSources(prefs[Keys.CUSTOM_SOURCES])
            .sortedByDescending { it.addedAtMs }
    }

    suspend fun toggleMyList(item: StreamItem): Boolean {
        var added = false
        context.streamDataStore.edit { prefs ->
            val current = decodeStreamItems(prefs[Keys.MY_LIST]).toMutableList()
            val existingIdx = current.indexOfFirst { it.id == item.id }
            if (existingIdx >= 0) {
                current.removeAt(existingIdx)
                added = false
            } else {
                current.add(0, item)
                added = true
            }
            prefs[Keys.MY_LIST] = encodeStreamItems(current.take(100))
        }
        return added
    }

    suspend fun saveWatchProgress(
        item: StreamItem,
        resolvedUrl: String,
        positionMs: Long,
        durationMs: Long
    ) {
        if (positionMs < 2_000L && durationMs <= 0L) return
        context.streamDataStore.edit { prefs ->
            val current = decodeWatchProgress(prefs[Keys.CONTINUE_WATCHING]).toMutableList()
            current.removeAll { it.itemId == item.id }
            val completed = durationMs > 0L && positionMs.toFloat() / durationMs.toFloat() >= 0.96f
            if (!completed && positionMs >= 1_500L) {
                current.add(
                    0,
                    WatchProgress(
                        itemId = item.id,
                        item = item,
                        resolvedUrl = resolvedUrl,
                        positionMs = positionMs,
                        durationMs = durationMs.coerceAtLeast(0L),
                        updatedAtMs = System.currentTimeMillis()
                    )
                )
            }
            prefs[Keys.CONTINUE_WATCHING] = encodeWatchProgress(current.take(30))
        }
    }

    suspend fun removeWatchProgress(itemId: String) {
        context.streamDataStore.edit { prefs ->
            val current = decodeWatchProgress(prefs[Keys.CONTINUE_WATCHING])
                .filterNot { it.itemId == itemId }
            prefs[Keys.CONTINUE_WATCHING] = encodeWatchProgress(current)
        }
    }

    suspend fun addCustomSource(source: CustomStreamSource) {
        context.streamDataStore.edit { prefs ->
            val current = decodeCustomSources(prefs[Keys.CUSTOM_SOURCES]).toMutableList()
            current.removeAll { it.id == source.id || it.url.equals(source.url, ignoreCase = true) }
            current.add(0, source)
            prefs[Keys.CUSTOM_SOURCES] = encodeCustomSources(current.take(40))
        }
    }

    suspend fun removeCustomSource(sourceId: String) {
        context.streamDataStore.edit { prefs ->
            val current = decodeCustomSources(prefs[Keys.CUSTOM_SOURCES])
                .filterNot { it.id == sourceId }
            prefs[Keys.CUSTOM_SOURCES] = encodeCustomSources(current)
        }
    }

    private fun encodeStreamItems(items: List<StreamItem>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        return arr.toString()
    }

    private fun decodeStreamItems(raw: String?): List<StreamItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.toStreamItem()?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeWatchProgress(items: List<WatchProgress>): String {
        val arr = JSONArray()
        items.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("itemId", entry.itemId)
                    put("item", entry.item.toJson())
                    put("resolvedUrl", entry.resolvedUrl)
                    put("positionMs", entry.positionMs)
                    put("durationMs", entry.durationMs)
                    put("updatedAtMs", entry.updatedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeWatchProgress(raw: String?): List<WatchProgress> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val item = obj.optJSONObject("item")?.toStreamItem() ?: continue
                    add(
                        WatchProgress(
                            itemId = obj.optString("itemId", item.id),
                            item = item,
                            resolvedUrl = obj.optString("resolvedUrl", item.directUrl.orEmpty()),
                            positionMs = obj.optLong("positionMs", 0L),
                            durationMs = obj.optLong("durationMs", 0L),
                            updatedAtMs = obj.optLong("updatedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeCustomSources(sources: List<CustomStreamSource>): String {
        val arr = JSONArray()
        sources.forEach { src ->
            arr.put(
                JSONObject().apply {
                    put("id", src.id)
                    put("name", src.name)
                    put("url", src.url)
                    put("type", src.type.name)
                    put("apiKey", src.apiKey)
                    put("addedAtMs", src.addedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeCustomSources(raw: String?): List<CustomStreamSource> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url")
                    if (url.isBlank()) continue
                    val typeName = obj.optString("type", CustomSourceType.DIRECT_STREAM.name)
                    val type = runCatching { CustomSourceType.valueOf(typeName) }
                        .getOrDefault(CustomSourceType.DIRECT_STREAM)
                    add(
                        CustomStreamSource(
                            id = obj.optString("id", url.hashCode().toString()),
                            name = obj.optString("name", "Custom Stream"),
                            url = url,
                            type = type,
                            apiKey = obj.optString("apiKey", ""),
                            addedAtMs = obj.optLong("addedAtMs", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun StreamItem.toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("year", year)
        put("genre", genre)
        put("description", description)
        put("posterUrl", posterUrl)
        put("backdropUrl", backdropUrl)
        put("durationText", durationText)
        put("qualityBadge", qualityBadge)
        put("sourceLabel", sourceLabel)
        put("archiveIdentifier", archiveIdentifier ?: "")
        put("directUrl", directUrl ?: "")
        put("streamType", streamType.name)
        put("isCustomSource", isCustomSource)
    }

    private fun JSONObject.toStreamItem(): StreamItem {
        val typeName = optString("streamType", StreamType.MP4.name)
        val type = runCatching { StreamType.valueOf(typeName) }.getOrDefault(StreamType.MP4)
        return StreamItem(
            id = optString("id"),
            title = optString("title", "Untitled"),
            year = optString("year", ""),
            genre = optString("genre", "Classic"),
            description = optString("description", ""),
            posterUrl = optString("posterUrl", ""),
            backdropUrl = optString("backdropUrl", ""),
            durationText = optString("durationText", ""),
            qualityBadge = optString("qualityBadge", "HD"),
            sourceLabel = optString("sourceLabel", "Internet Archive"),
            archiveIdentifier = optString("archiveIdentifier").takeIf { it.isNotBlank() },
            directUrl = optString("directUrl").takeIf { it.isNotBlank() },
            streamType = type,
            isCustomSource = optBoolean("isCustomSource", false)
        )
    }
}
