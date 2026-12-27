package com.example.ui.stream

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QuantumApp
import com.example.stream.CustomSourceType
import com.example.stream.CustomStreamSource
import com.example.stream.InstalledAddon
import com.example.stream.ResolvedAddonStream
import com.example.stream.StreamItem
import com.example.stream.StreamType
import com.example.stream.WatchProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class StreamUiState(
    val featuredItem: StreamItem? = null,
    val top10: List<StreamItem> = emptyList(),
    val popularMovies: List<StreamItem> = emptyList(),
    val popularSeries: List<StreamItem> = emptyList(),
    val topRatedMovies: List<StreamItem> = emptyList(),
    val classicCinema: List<StreamItem> = emptyList(),
    val sciFiMystery: List<StreamItem> = emptyList(),
    val documentaries: List<StreamItem> = emptyList(),
    val extraAddonRows: List<Pair<String, List<StreamItem>>> = emptyList(),
    val customItems: List<StreamItem> = emptyList(),
    val myList: List<StreamItem> = emptyList(),
    val continueWatching: List<WatchProgress> = emptyList(),
    val customSources: List<CustomStreamSource> = emptyList(),
    val installedAddons: List<InstalledAddon> = emptyList(),
    val isInstallingAddon: Boolean = false,
    val addonInstallError: String? = null,
    val isLoading: Boolean = true,
    val isRefreshingSources: Boolean = false,
    val isResolvingStream: Boolean = false,
    val isLoadingDetailStreams: Boolean = false,
    val detailStreams: List<ResolvedAddonStream> = emptyList(),
    val detailMetaItem: StreamItem? = null,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val selectedGenreFilter: String = "All",
    val selectedYearFilter: String = "All",
    val searchResults: List<StreamItem> = emptyList(),
    val isSearching: Boolean = false
) {
    val myListIds: Set<String>
        get() = myList.mapTo(mutableSetOf()) { it.id }

    val enabledAddonCount: Int
        get() = installedAddons.count { it.isEnabled }

    val allLoadedItems: List<StreamItem>
        get() = (popularMovies + popularSeries + topRatedMovies + customItems + top10 + classicCinema + sciFiMystery + documentaries)
            .distinctBy { it.id }
}

class StreamViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuantumApp
    private val store = app.streamStore
    private val repo = app.streamCatalogRepository
    private val addonManager = app.addonManager

    private val _uiState = MutableStateFlow(StreamUiState())
    val uiState: StateFlow<StreamUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var loadedSourcesSnapshot: List<CustomStreamSource> = emptyList()
    private var loadedAddonsKey: String = ""

    init {
        viewModelScope.launch {
            store.myList.collect { list ->
                _uiState.update { it.copy(myList = list) }
            }
        }
        viewModelScope.launch {
            store.continueWatching.collect { progress ->
                _uiState.update { it.copy(continueWatching = progress) }
            }
        }
        viewModelScope.launch {
            store.customSources.collect { sources ->
                val changed = sources != loadedSourcesSnapshot
                loadedSourcesSnapshot = sources
                _uiState.update { it.copy(customSources = sources) }
                if (changed) {
                    refreshCustomSources(sources, silent = true)
                }
            }
        }
        viewModelScope.launch {
            addonManager.addons.collect { addons ->
                val newKey = addons.joinToString("|") { "${it.id}:${it.isEnabled}:${it.orderIndex}" }
                _uiState.update { it.copy(installedAddons = addons) }
                if (loadedAddonsKey.isNotEmpty() && newKey != loadedAddonsKey) {
                    refreshCatalog(forceRefresh = false)
                }
                loadedAddonsKey = newKey
            }
        }
        refreshCatalog(forceRefresh = false)
    }

    fun refreshCatalog(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            if (forceRefresh) {
                addonManager.clearJsonCache()
            }
            runCatching { repo.loadCatalog(forceRefresh = forceRefresh) }
                .onSuccess { snapshot ->
                    val empty = snapshot.top10.isEmpty() &&
                        snapshot.popularMovies.isEmpty() &&
                        snapshot.popularSeries.isEmpty() &&
                        snapshot.classicCinema.isEmpty() &&
                        snapshot.sciFiMystery.isEmpty() &&
                        snapshot.documentaries.isEmpty()
                    _uiState.update {
                        it.copy(
                            featuredItem = snapshot.featuredItem,
                            top10 = snapshot.top10,
                            popularMovies = snapshot.popularMovies,
                            popularSeries = snapshot.popularSeries,
                            topRatedMovies = snapshot.topRatedMovies,
                            classicCinema = snapshot.classicCinema,
                            sciFiMystery = snapshot.sciFiMystery,
                            documentaries = snapshot.documentaries,
                            extraAddonRows = snapshot.extraAddonRows,
                            isLoading = false,
                            errorMessage = if (empty) "Unable to reach catalogs. Check your connection or enabled addons." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load Stream Hub catalogs"
                        )
                    }
                }
        }
    }

    fun installAddonFromUrl(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isInstallingAddon = true, addonInstallError = null) }
            addonManager.installAddonFromUrl(url)
                .onSuccess { addon ->
                    _uiState.update { it.copy(isInstallingAddon = false, addonInstallError = null) }
                    _events.tryEmit("Installed addon: ${addon.name} v${addon.version}")
                    refreshCatalog(forceRefresh = false)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isInstallingAddon = false,
                            addonInstallError = err.message ?: "Could not install addon"
                        )
                    }
                }
        }
    }

    fun toggleAddonEnabled(addonId: String) {
        viewModelScope.launch { addonManager.toggleAddonEnabled(addonId) }
    }

    fun uninstallAddon(addonId: String) {
        viewModelScope.launch {
            addonManager.uninstallAddon(addonId)
            _events.tryEmit("Addon removed")
        }
    }

    fun moveAddonUp(addonId: String) {
        viewModelScope.launch { addonManager.moveAddon(addonId, -1) }
    }

    fun moveAddonDown(addonId: String) {
        viewModelScope.launch { addonManager.moveAddon(addonId, 1) }
    }

    fun configureAddon(addon: InstalledAddon) {
        if (!addonManager.openAddonConfigure(addon)) {
            _events.tryEmit("No configuration page available for ${addon.name}")
        }
    }

    fun loadDetailContext(item: StreamItem) {
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                detailMetaItem = item,
                detailStreams = emptyList(),
                isLoadingDetailStreams = false
            )
        }
        detailJob = viewModelScope.launch {
            // Enrich metadata from Stremio /meta/{type}/{id}.json if applicable
            if (!item.imdbId.isNullOrBlank()) {
                launch {
                    val enriched = addonManager.fetchMeta(item)
                    if (enriched != null) {
                        _uiState.update { state ->
                            if (state.detailMetaItem?.id == item.id) {
                                state.copy(detailMetaItem = enriched)
                            } else state
                        }
                    }
                }
                // Query ALL enabled stream-providing addons in parallel
                _uiState.update { it.copy(isLoadingDetailStreams = true) }
                val addonStreams = addonManager.fetchStreamsFromAllAddons(
                    type = item.mediaType,
                    imdbId = item.imdbId
                )
                _uiState.update { state ->
                    if (state.detailMetaItem?.id == item.id) {
                        state.copy(
                            detailStreams = addonStreams,
                            isLoadingDetailStreams = false
                        )
                    } else state
                }
            }
        }
    }

    fun clearDetailContext() {
        detailJob?.cancel()
        _uiState.update {
            it.copy(
                detailMetaItem = null,
                detailStreams = emptyList(),
                isLoadingDetailStreams = false
            )
        }
    }

    fun toggleMyList(item: StreamItem) {
        viewModelScope.launch {
            val added = store.toggleMyList(item)
            _events.tryEmit(if (added) "Added to My List" else "Removed from My List")
        }
    }

    fun saveWatchProgress(
        item: StreamItem,
        resolvedUrl: String,
        positionMs: Long,
        durationMs: Long
    ) {
        viewModelScope.launch {
            store.saveWatchProgress(item, resolvedUrl, positionMs, durationMs)
        }
    }

    fun removeWatchProgress(itemId: String) {
        viewModelScope.launch {
            store.removeWatchProgress(itemId)
        }
    }

    fun addCustomSource(
        name: String,
        rawUrl: String,
        type: CustomSourceType,
        apiKey: String = ""
    ) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            _events.tryEmit("Enter a valid http:// or https:// URL")
            return
        }
        val source = CustomStreamSource(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank {
                when (type) {
                    CustomSourceType.DIRECT_STREAM -> "Direct Stream"
                    CustomSourceType.M3U_PLAYLIST -> "Custom Playlist"
                    CustomSourceType.SERVER_ENDPOINT -> "Media Server"
                }
            },
            url = url,
            type = type,
            apiKey = apiKey.trim()
        )
        viewModelScope.launch {
            store.addCustomSource(source)
            _events.tryEmit("Added source: ${source.name}")
        }
    }

    fun removeCustomSource(sourceId: String) {
        viewModelScope.launch {
            store.removeCustomSource(sourceId)
            _events.tryEmit("Source removed")
        }
    }

    fun refreshCustomSources(
        sources: List<CustomStreamSource> = _uiState.value.customSources,
        silent: Boolean = false
    ) {
        if (sources.isEmpty()) {
            _uiState.update { it.copy(customItems = emptyList(), isRefreshingSources = false) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingSources = true) }
            val merged = mutableListOf<StreamItem>()
            var failCount = 0
            for (source in sources) {
                repo.loadCustomSourceItems(source)
                    .onSuccess { merged.addAll(it) }
                    .onFailure {
                        failCount++
                        if (!silent) {
                            _events.tryEmit("${source.name}: ${it.message ?: "failed to load"}")
                        }
                    }
            }
            _uiState.update {
                it.copy(
                    customItems = merged,
                    isRefreshingSources = false
                )
            }
            if (!silent && failCount == 0) {
                _events.tryEmit("Synced ${merged.size} custom stream(s)")
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        scheduleSearch()
    }

    fun updateGenreFilter(genre: String) {
        _uiState.update { it.copy(selectedGenreFilter = genre) }
        scheduleSearch()
    }

    fun updateYearFilter(year: String) {
        _uiState.update { it.copy(selectedYearFilter = year) }
        scheduleSearch()
    }

    private fun scheduleSearch() {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val state = _uiState.value
            val query = state.searchQuery.trim()
            val genre = state.selectedGenreFilter
            val year = state.selectedYearFilter
            if (query.isEmpty() && genre == "All" && year == "All") {
                _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
                return@launch
            }
            _uiState.update { it.copy(isSearching = true) }
            delay(360L)

            val localMatches = (state.customItems + state.myList).distinctBy { it.id }.filter { item ->
                val matchesQ = query.isEmpty() ||
                    item.title.contains(query, ignoreCase = true) ||
                    item.genre.contains(query, ignoreCase = true) ||
                    item.sourceLabel.contains(query, ignoreCase = true)
                val matchesGenre = genre == "All" || item.genre.contains(genre, ignoreCase = true)
                val matchesYear = year == "All" || item.year == year
                matchesQ && matchesGenre && matchesYear
            }

            val remoteMatches = repo.searchAllCatalogs(
                query = query,
                genreFilter = genre,
                yearFilter = year
            )
            val combined = (localMatches + remoteMatches).distinctBy { it.id }
            _uiState.update { it.copy(searchResults = combined, isSearching = false) }
        }
    }

    fun resolveStream(
        item: StreamItem,
        onNoDirectStream: ((StreamItem) -> Unit)? = null,
        onResolved: (url: String, type: StreamType) -> Unit
    ) {
        viewModelScope.launch {
            if (!item.directUrl.isNullOrBlank()) {
                onResolved(item.directUrl, item.streamType)
                return@launch
            }
            _uiState.update { it.copy(isResolvingStream = true) }
            if (!item.archiveIdentifier.isNullOrBlank()) {
                repo.resolvePlayableStreamUrl(item)
                    .onSuccess { (url, type) ->
                        _uiState.update { it.copy(isResolvingStream = false) }
                        onResolved(url, type)
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(isResolvingStream = false) }
                        _events.tryEmit(err.message ?: "Could not resolve playable stream")
                    }
                return@launch
            }
            // Cinemeta / Stremio catalog item: query enabled stream addons in parallel
            if (!item.imdbId.isNullOrBlank()) {
                val streams = addonManager.fetchStreamsFromAllAddons(item.mediaType, item.imdbId)
                _uiState.update { it.copy(isResolvingStream = false) }
                val playable = streams.firstOrNull { !it.isExternal }
                if (playable != null) {
                    onResolved(playable.url, playable.streamType)
                } else {
                    onNoDirectStream?.invoke(item)
                        ?: _events.tryEmit("Install a Stremio stream addon or add a direct URL to play ${item.title}")
                }
                return@launch
            }
            _uiState.update { it.copy(isResolvingStream = false) }
            _events.tryEmit("No playable stream source found for ${item.title}")
        }
    }
}
