package com.example.ui.stream

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.QuantumApp
import com.example.stream.BuiltInCatalogs
import com.example.stream.CatalogOption
import com.example.stream.CustomSourceType
import com.example.stream.CustomStreamSource
import com.example.stream.InstalledAddon
import com.example.stream.M3uChannel
import com.example.stream.M3uPlaylistConfig
import com.example.stream.M3uPlaylistManager
import com.example.stream.ResolvedAddonStream
import com.example.stream.StreamCacheProvider
import com.example.stream.StreamItem
import com.example.stream.StreamSubTab
import com.example.stream.StreamType
import com.example.stream.WatchProgress
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import java.util.UUID

@Immutable
data class StreamUiState(
    val activeSubTab: StreamSubTab = StreamSubTab.HOME,
    val featuredItem: StreamItem? = null,
    val top10: List<StreamItem> = emptyList(),
    val popularMovies: List<StreamItem> = emptyList(),
    val popularSeries: List<StreamItem> = emptyList(),
    val topRatedMovies: List<StreamItem> = emptyList(),
    val classicCinema: List<StreamItem> = emptyList(),
    val sciFiMystery: List<StreamItem> = emptyList(),
    val documentaries: List<StreamItem> = emptyList(),
    val extraAddonRows: List<Pair<String, List<StreamItem>>> = emptyList(),
    val catalogOptions: List<CatalogOption> = BuiltInCatalogs.all,
    val selectedCatalog: CatalogOption = BuiltInCatalogs.all.first(),
    val selectedCatalogItems: List<StreamItem> = emptyList(),
    val isLoadingSelectedCatalog: Boolean = false,
    val isLoadingNextPage: Boolean = false,
    val selectedCatalogPage: Int = 0,
    val canLoadMoreSelectedCatalog: Boolean = true,
    // Shiopa-style Discover Wall state (unlimited skip-based pagination)
    val discoverItems: List<StreamItem> = emptyList(),
    val filteredDiscoverItems: List<StreamItem> = emptyList(),
    val discoverFilterQuery: String = "",
    val discoverMediaType: String = "all",
    val discoverSkipOffset: Int = 0,
    val isLoadingDiscover: Boolean = false,
    val isLoadingMoreDiscover: Boolean = false,
    val canLoadMoreDiscover: Boolean = true,
    // Free-to-air Legal M3U/M3U8 Live TV & Movies state
    val m3uPlaylists: List<M3uPlaylistConfig> = emptyList(),
    val m3uChannels: List<M3uChannel> = emptyList(),
    val filteredM3uChannels: List<M3uChannel> = emptyList(),
    val selectedM3uCategory: String = M3uPlaylistManager.CATEGORY_ALL,
    val m3uSearchQuery: String = "",
    val isLoadingM3u: Boolean = false,
    val isRefreshingM3u: Boolean = false,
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
        get() = (selectedCatalogItems + discoverItems + popularMovies + popularSeries + topRatedMovies + customItems + top10 + classicCinema + sciFiMystery + documentaries)
            .distinctBy { it.id }
}

class StreamViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuantumApp
    private val store = app.streamStore
    private val repo = app.streamCatalogRepository
    private val addonManager = app.addonManager
    private val m3uManager = app.m3uPlaylistManager

    private val _uiState = MutableStateFlow(StreamUiState())
    val uiState: StateFlow<StreamUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var detailJob: Job? = null
    private var selectedCatalogJob: Job? = null
    private var discoverLoadJob: Job? = null
    private var discoverFilterJob: Job? = null
    private var m3uSyncJob: Job? = null
    private var m3uFilterJob: Job? = null
    private var loadedSourcesSnapshot: List<CustomStreamSource> = emptyList()
    private var loadedAddonsKey: String = ""
    private var loadedM3uKey: String = ""
    private var restoredCatalogId: String? = null
    private var discoverStaleHits: Int = 0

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
            store.selectedCatalogId.collect { savedId ->
                if (restoredCatalogId == savedId) return@collect
                restoredCatalogId = savedId
                val option = _uiState.value.catalogOptions.firstOrNull { it.id == savedId }
                    ?: BuiltInCatalogs.all.first()
                _uiState.update { it.copy(selectedCatalog = option) }
                if (option.id != BuiltInCatalogs.DEFAULT_ID) {
                    loadSelectedCatalog(option, forceRefresh = false)
                }
            }
        }
        viewModelScope.launch {
            addonManager.addons.collect { addons ->
                val newKey = addons.joinToString("|") { "${it.id}:${it.isEnabled}:${it.orderIndex}" }
                val options = addonManager.buildCatalogOptions(addons)
                _uiState.update { state ->
                    val currentOpt = options.firstOrNull { it.id == state.selectedCatalog.id }
                        ?: options.first()
                    state.copy(
                        installedAddons = addons,
                        catalogOptions = options,
                        selectedCatalog = currentOpt
                    )
                }
                if (loadedAddonsKey.isNotEmpty() && newKey != loadedAddonsKey) {
                    refreshCatalog(forceRefresh = false)
                }
                loadedAddonsKey = newKey
            }
        }
        // Stale-while-revalidate: render cached snapshot in ~0ms first, then revalidate in background
        viewModelScope.launch {
            val cached = repo.loadCachedSnapshot()
            if (cached != null) {
                preloadTopPosters(cached.top10.ifEmpty { cached.popularMovies })
                _uiState.update {
                    it.copy(
                        featuredItem = cached.featuredItem ?: it.featuredItem,
                        top10 = cached.top10,
                        popularMovies = cached.popularMovies,
                        popularSeries = cached.popularSeries,
                        topRatedMovies = cached.topRatedMovies,
                        isLoading = false
                    )
                }
            }
            refreshCatalog(forceRefresh = false, showSpinner = cached == null)
        }
        // Warm Discover Wall silently so switching to Discover is instant
        viewModelScope.launch {
            loadDiscoverInitial(mediaType = "all", forceRefresh = false)
        }
        // Observe M3U playlists and load 6h disk cache immediately (~0ms), then sync stale/missing silently
        viewModelScope.launch {
            m3uManager.playlists.collect { configs ->
                val newKey = configs.joinToString("|") { "${it.id}:${it.isEnabled}:${it.url}" }
                _uiState.update { state ->
                    val countMap = state.m3uPlaylists.associate { it.id to (it.channelCount to it.isLoaded) }
                    val merged = configs.map { cfg ->
                        val prev = countMap[cfg.id]
                        if (prev != null) cfg.copy(channelCount = prev.first, isLoaded = prev.second) else cfg
                    }
                    state.copy(m3uPlaylists = merged)
                }
                if (newKey != loadedM3uKey) {
                    val isInitial = loadedM3uKey.isEmpty()
                    loadedM3uKey = newKey
                    syncM3uPlaylistsInternal(configs, forceRefresh = false, readCacheFirst = isInitial)
                }
            }
        }
    }

    fun selectSubTab(tab: StreamSubTab) {
        _uiState.update { it.copy(activeSubTab = tab) }
        if (tab == StreamSubTab.DISCOVER && _uiState.value.discoverItems.isEmpty() && !_uiState.value.isLoadingDiscover) {
            loadDiscoverInitial(_uiState.value.discoverMediaType, forceRefresh = false)
        } else if (tab == StreamSubTab.LIVE && _uiState.value.m3uChannels.isEmpty() && !_uiState.value.isLoadingM3u) {
            refreshM3uPlaylists(forceRefresh = false)
        }
    }

    fun selectM3uCategory(category: String) {
        _uiState.update { it.copy(selectedM3uCategory = category) }
        recomputeM3uFilter()
    }

    fun updateM3uSearchQuery(query: String) {
        _uiState.update { it.copy(m3uSearchQuery = query) }
        recomputeM3uFilter()
    }

    fun toggleM3uPlaylist(playlistId: String) {
        viewModelScope.launch {
            m3uManager.togglePlaylist(playlistId)
        }
    }

    fun addCustomM3uPlaylist(name: String, url: String) {
        viewModelScope.launch {
            m3uManager.addCustomPlaylist(name, url)
                .onSuccess { added ->
                    _events.tryEmit("Added M3U playlist: ${added.name}")
                }
                .onFailure { err ->
                    _events.tryEmit(err.message ?: "Invalid M3U playlist URL")
                }
        }
    }

    fun removeCustomM3uPlaylist(playlistId: String) {
        viewModelScope.launch {
            m3uManager.removeCustomPlaylist(playlistId)
            _events.tryEmit("Removed M3U playlist")
        }
    }

    fun refreshM3uPlaylists(forceRefresh: Boolean = true) {
        val current = _uiState.value.m3uPlaylists
        if (current.isEmpty()) return
        syncM3uPlaylistsInternal(current, forceRefresh = forceRefresh, readCacheFirst = !forceRefresh)
    }

    private fun syncM3uPlaylistsInternal(
        configs: List<M3uPlaylistConfig>,
        forceRefresh: Boolean,
        readCacheFirst: Boolean
    ) {
        m3uSyncJob?.cancel()
        m3uSyncJob = viewModelScope.launch {
            val enabledCount = configs.count { it.isEnabled }
            if (enabledCount == 0) {
                _uiState.update { state ->
                    state.copy(
                        m3uPlaylists = state.m3uPlaylists.map { it.copy(channelCount = 0, isLoaded = true) },
                        m3uChannels = emptyList(),
                        filteredM3uChannels = emptyList(),
                        isLoadingM3u = false,
                        isRefreshingM3u = false
                    )
                }
                return@launch
            }

            if (readCacheFirst) {
                val cached = m3uManager.loadCachedChannels(configs)
                if (cached.channels.isNotEmpty()) {
                    _uiState.update { state ->
                        state.copy(
                            m3uPlaylists = state.m3uPlaylists.map { cfg ->
                                val count = cached.countsByPlaylist[cfg.id]
                                if (count != null) cfg.copy(channelCount = count, isLoaded = true)
                                else cfg.copy(channelCount = 0, isLoaded = false)
                            },
                            m3uChannels = cached.channels,
                            isLoadingM3u = false
                        )
                    }
                    recomputeM3uFilter()
                    if (!forceRefresh && !cached.hasStalePlaylists) return@launch
                } else {
                    _uiState.update { it.copy(isLoadingM3u = true) }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isRefreshingM3u = true,
                        isLoadingM3u = it.m3uChannels.isEmpty()
                    )
                }
            }

            val result = m3uManager.loadAndSyncPlaylists(
                activePlaylists = configs,
                forceRefresh = forceRefresh
            )
            _uiState.update { state ->
                state.copy(
                    m3uPlaylists = state.m3uPlaylists.map { cfg ->
                        val count = result.countsByPlaylist[cfg.id]
                        if (count != null) cfg.copy(channelCount = count, isLoaded = true)
                        else cfg.copy(channelCount = 0, isLoaded = false)
                    },
                    m3uChannels = result.channels,
                    isLoadingM3u = false,
                    isRefreshingM3u = false
                )
            }
            recomputeM3uFilter()
            if (forceRefresh) {
                _events.tryEmit("Synced ${result.channels.size} live channels")
            }
        }
    }

    private fun recomputeM3uFilter() {
        m3uFilterJob?.cancel()
        m3uFilterJob = viewModelScope.launch {
            val state = _uiState.value
            val channels = state.m3uChannels
            val category = state.selectedM3uCategory
            val query = state.m3uSearchQuery.trim()
            val filtered = withContext(Dispatchers.Default) {
                channels.filter { ch ->
                    val matchesCategory = category == M3uPlaylistManager.CATEGORY_ALL ||
                        ch.category.equals(category, ignoreCase = true) ||
                        ch.groupTitle.contains(category, ignoreCase = true) ||
                        (category == "Bengali" && (ch.playlistId == "m3u_bengali" || ch.name.contains("bangla", ignoreCase = true) || ch.name.contains("bengali", ignoreCase = true))) ||
                        (category == "Bangladesh" && ch.playlistId == "m3u_bangladesh") ||
                        (category == "Free-TV HD" && ch.playlistId == "m3u_free_tv") ||
                        (category == "India" && ch.playlistId == "m3u_india")
                    if (!matchesCategory) return@filter false
                    if (query.isEmpty()) return@filter true
                    ch.name.contains(query, ignoreCase = true) ||
                        ch.groupTitle.contains(query, ignoreCase = true) ||
                        ch.playlistName.contains(query, ignoreCase = true)
                }
            }
            _uiState.update { it.copy(filteredM3uChannels = filtered) }
        }
    }

    fun selectDiscoverMediaType(mediaType: String) {
        if (_uiState.value.discoverMediaType == mediaType && _uiState.value.discoverItems.isNotEmpty()) return
        _uiState.update {
            it.copy(
                discoverMediaType = mediaType,
                discoverSkipOffset = 0,
                canLoadMoreDiscover = true
            )
        }
        loadDiscoverInitial(mediaType, forceRefresh = false)
    }

    fun updateDiscoverFilterQuery(query: String) {
        _uiState.update { it.copy(discoverFilterQuery = query) }
        recomputeDiscoverFilter()
    }

    fun refreshDiscoverWall() {
        loadDiscoverInitial(_uiState.value.discoverMediaType, forceRefresh = true)
    }

    private fun loadDiscoverInitial(mediaType: String, forceRefresh: Boolean) {
        discoverLoadJob?.cancel()
        discoverStaleHits = 0
        discoverLoadJob = viewModelScope.launch {
            val cached = if (!forceRefresh) repo.loadDiscoverWallCached(mediaType) else null
            if (cached != null && cached.items.isNotEmpty()) {
                prefetchRowPosters(cached.items, startIndex = 0, count = 12)
                _uiState.update {
                    it.copy(
                        discoverItems = cached.items,
                        discoverSkipOffset = 0,
                        isLoadingDiscover = false,
                        canLoadMoreDiscover = true
                    )
                }
                recomputeDiscoverFilter()
                if (!cached.isStale) return@launch
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingDiscover = true,
                        discoverItems = emptyList(),
                        filteredDiscoverItems = emptyList()
                    )
                }
            }

            runCatching {
                repo.loadDiscoverWallPage(
                    mediaType = mediaType,
                    skip = 0,
                    forceRefresh = forceRefresh || cached?.isStale == true
                )
            }.onSuccess { items ->
                val deduped = withContext(Dispatchers.Default) {
                    items.distinctBy { it.id }
                }
                prefetchRowPosters(deduped, startIndex = 0, count = 12)
                _uiState.update {
                    it.copy(
                        discoverItems = deduped,
                        discoverSkipOffset = 0,
                        isLoadingDiscover = false,
                        canLoadMoreDiscover = deduped.isNotEmpty()
                    )
                }
                recomputeDiscoverFilter()
            }.onFailure {
                _uiState.update { it.copy(isLoadingDiscover = false) }
            }
        }
    }

    fun loadNextDiscoverPage() {
        val state = _uiState.value
        if (state.discoverFilterQuery.isNotBlank()) return
        if (state.isLoadingDiscover || state.isLoadingMoreDiscover || !state.canLoadMoreDiscover) return

        val nextOffset = state.discoverSkipOffset + 20
        val mediaType = state.discoverMediaType
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMoreDiscover = true) }
            runCatching {
                repo.loadDiscoverWallPage(mediaType = mediaType, skip = nextOffset)
            }.onSuccess { more ->
                if (more.isEmpty()) {
                    _uiState.update { it.copy(isLoadingMoreDiscover = false, canLoadMoreDiscover = false) }
                    return@onSuccess
                }
                val merged = withContext(Dispatchers.Default) {
                    (_uiState.value.discoverItems + more).distinctBy { it.id }
                }
                val addedCount = merged.size - _uiState.value.discoverItems.size
                if (addedCount == 0) {
                    discoverStaleHits++
                } else {
                    discoverStaleHits = 0
                }
                val startPrefetch = _uiState.value.discoverItems.size
                prefetchRowPosters(merged, startIndex = startPrefetch, count = 9)
                _uiState.update {
                    it.copy(
                        discoverItems = merged,
                        discoverSkipOffset = nextOffset,
                        isLoadingMoreDiscover = false,
                        canLoadMoreDiscover = discoverStaleHits < 3
                    )
                }
                recomputeDiscoverFilter()
            }.onFailure {
                _uiState.update { it.copy(isLoadingMoreDiscover = false) }
            }
        }
    }

    private fun recomputeDiscoverFilter() {
        discoverFilterJob?.cancel()
        discoverFilterJob = viewModelScope.launch {
            val state = _uiState.value
            val query = state.discoverFilterQuery.trim()
            val pool = if (query.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    (state.discoverItems + state.allLoadedItems).distinctBy { it.id }
                }
            } else {
                state.discoverItems
            }
            val filtered = repo.filterItemsOffMain(
                items = pool,
                query = query,
                mediaType = state.discoverMediaType
            )
            _uiState.update { it.copy(filteredDiscoverItems = filtered) }
        }
    }

    fun prefetchRowPosters(items: List<StreamItem>, startIndex: Int = 0, count: Int = 9) {
        if (items.isEmpty()) return
        val safeStart = startIndex.coerceIn(0, items.lastIndex)
        val safeEnd = (safeStart + count).coerceAtMost(items.size)
        val loader = app.imageLoader
        for (i in safeStart until safeEnd) {
            val url = items[i].posterUrl
            if (url.isBlank()) continue
            val request = ImageRequest.Builder(app)
                .data(url)
                .size(300, 450)
                .allowRgb565(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            loader.enqueue(request)
        }
    }

    fun selectCatalog(option: CatalogOption) {
        _uiState.update {
            it.copy(
                selectedCatalog = option,
                selectedCatalogPage = 0,
                canLoadMoreSelectedCatalog = true
            )
        }
        restoredCatalogId = option.id
        viewModelScope.launch {
            store.setSelectedCatalogId(option.id)
        }
        if (option.id == BuiltInCatalogs.DEFAULT_ID) {
            _uiState.update { it.copy(selectedCatalogItems = emptyList(), isLoadingSelectedCatalog = false) }
            return
        }
        loadSelectedCatalog(option, forceRefresh = false)
    }

    private fun loadSelectedCatalog(option: CatalogOption, forceRefresh: Boolean) {
        selectedCatalogJob?.cancel()
        selectedCatalogJob = viewModelScope.launch {
            // 0ms stale-while-revalidate cache read first
            val cached = if (!forceRefresh) repo.loadSelectedCatalogCached(option) else null
            if (cached != null && cached.items.isNotEmpty()) {
                val slice = cached.items.take(24)
                preloadTopPosters(slice)
                _uiState.update {
                    it.copy(
                        selectedCatalogItems = slice,
                        isLoadingSelectedCatalog = false,
                        selectedCatalogPage = 0,
                        canLoadMoreSelectedCatalog = cached.items.size >= 16
                    )
                }
                if (!cached.isStale) return@launch
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingSelectedCatalog = true,
                        selectedCatalogItems = emptyList()
                    )
                }
            }

            runCatching {
                repo.loadSelectedCatalogPage(
                    option = option,
                    page = 0,
                    pageSize = 24,
                    forceRefresh = forceRefresh || cached?.isStale == true
                )
            }.onSuccess { items ->
                preloadTopPosters(items)
                _uiState.update {
                    it.copy(
                        selectedCatalogItems = items,
                        isLoadingSelectedCatalog = false,
                        selectedCatalogPage = 0,
                        canLoadMoreSelectedCatalog = items.size >= 16
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoadingSelectedCatalog = false) }
                if (cached == null) {
                    _events.tryEmit(err.message ?: "Failed to load ${option.label}")
                }
            }
        }
    }

    fun loadNextPageForSelectedCatalog() {
        val state = _uiState.value
        if (state.selectedCatalog.id == BuiltInCatalogs.DEFAULT_ID) return
        if (state.isLoadingSelectedCatalog || state.isLoadingNextPage || !state.canLoadMoreSelectedCatalog) return

        val nextPage = state.selectedCatalogPage + 1
        val option = state.selectedCatalog
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingNextPage = true) }
            runCatching {
                repo.loadSelectedCatalogPage(option = option, page = nextPage, pageSize = 24)
            }.onSuccess { more ->
                val merged = (state.selectedCatalogItems + more).distinctBy { it.id }
                val addedCount = merged.size - state.selectedCatalogItems.size
                _uiState.update {
                    it.copy(
                        selectedCatalogItems = merged,
                        selectedCatalogPage = nextPage,
                        isLoadingNextPage = false,
                        canLoadMoreSelectedCatalog = addedCount > 0 && more.isNotEmpty()
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingNextPage = false, canLoadMoreSelectedCatalog = false) }
            }
        }
    }

    fun refreshCatalog(forceRefresh: Boolean = false, showSpinner: Boolean = true) {
        viewModelScope.launch {
            if (showSpinner) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            if (forceRefresh) {
                addonManager.clearJsonCache()
            }
            runCatching { repo.loadCatalog(forceRefresh = forceRefresh) }
                .onSuccess { snapshot ->
                    preloadTopPosters(snapshot.top10.ifEmpty { snapshot.popularMovies })
                    val empty = snapshot.top10.isEmpty() &&
                        snapshot.popularMovies.isEmpty() &&
                        snapshot.popularSeries.isEmpty() &&
                        snapshot.classicCinema.isEmpty() &&
                        snapshot.sciFiMystery.isEmpty() &&
                        snapshot.documentaries.isEmpty()
                    _uiState.update {
                        it.copy(
                            featuredItem = snapshot.featuredItem ?: it.featuredItem,
                            top10 = snapshot.top10.ifEmpty { it.top10 },
                            popularMovies = snapshot.popularMovies.ifEmpty { it.popularMovies },
                            popularSeries = snapshot.popularSeries.ifEmpty { it.popularSeries },
                            topRatedMovies = snapshot.topRatedMovies.ifEmpty { it.topRatedMovies },
                            classicCinema = snapshot.classicCinema.ifEmpty { it.classicCinema },
                            sciFiMystery = snapshot.sciFiMystery.ifEmpty { it.sciFiMystery },
                            documentaries = snapshot.documentaries.ifEmpty { it.documentaries },
                            extraAddonRows = snapshot.extraAddonRows,
                            isLoading = false,
                            errorMessage = if (empty && it.top10.isEmpty()) {
                                "Unable to reach catalogs. Check your connection or enabled addons."
                            } else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = if (it.top10.isEmpty()) {
                                err.message ?: "Failed to load Stream Hub catalogs"
                            } else null
                        )
                    }
                }
        }
    }

    private fun preloadTopPosters(items: List<StreamItem>) {
        val loader = app.imageLoader
        items.take(6).forEach { item ->
            val url = item.posterUrl.takeIf { it.isNotBlank() } ?: return@forEach
            val request = ImageRequest.Builder(app)
                .data(url)
                .size(300, 450)
                .allowRgb565(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            loader.enqueue(request)
        }
    }

    fun installAddonFromUrl(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isInstallingAddon = true, addonInstallError = null) }
            addonManager.installAddonFromUrl(url)
                .onSuccess { addon ->
                    _uiState.update { it.copy(isInstallingAddon = false, addonInstallError = null) }
                    _events.tryEmit("Installed addon: ${addon.name} v${addon.version}")
                    refreshCatalog(forceRefresh = false, showSpinner = false)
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

            val m3uMatches = withContext(Dispatchers.Default) {
                state.m3uChannels
                    .asSequence()
                    .filter { ch ->
                        query.isNotEmpty() && (
                            ch.name.contains(query, ignoreCase = true) ||
                                ch.groupTitle.contains(query, ignoreCase = true) ||
                                ch.playlistName.contains(query, ignoreCase = true)
                            )
                    }
                    .take(40)
                    .map { M3uPlaylistManager.toStreamItem(it) }
                    .toList()
            }

            val remoteMatches = repo.searchAllCatalogs(
                query = query,
                genreFilter = genre,
                yearFilter = year
            )
            val combined = (localMatches + m3uMatches + remoteMatches).distinctBy { it.id }
            _uiState.update { it.copy(searchResults = combined, isSearching = false) }
        }
    }

    fun resolveStream(
        item: StreamItem,
        forceFreshAddonLookup: Boolean = false,
        onNoDirectStream: ((StreamItem) -> Unit)? = null,
        onResolved: (url: String, type: StreamType, headers: Map<String, String>) -> Unit
    ) {
        viewModelScope.launch {
            val shouldBypassDirect = forceFreshAddonLookup &&
                !item.isCustomSource &&
                (!item.imdbId.isNullOrBlank() || !item.archiveIdentifier.isNullOrBlank())
            if (!shouldBypassDirect && StreamCacheProvider.isPlayableStreamUrl(item.directUrl)) {
                onResolved(item.directUrl!!, item.streamType, item.headers)
                return@launch
            }
            _uiState.update { it.copy(isResolvingStream = true) }
            if (!item.archiveIdentifier.isNullOrBlank()) {
                repo.resolvePlayableStreamUrl(item)
                    .onSuccess { (url, type) ->
                        _uiState.update { it.copy(isResolvingStream = false) }
                        if (StreamCacheProvider.isPlayableStreamUrl(url)) {
                            onResolved(url, type, emptyMap())
                        } else {
                            onNoDirectStream?.invoke(item)
                                ?: _events.tryEmit("No playable stream source found for ${item.title}")
                        }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(isResolvingStream = false) }
                        onNoDirectStream?.invoke(item)
                            ?: _events.tryEmit(err.message ?: "Could not resolve playable stream")
                    }
                return@launch
            }
            if (!item.imdbId.isNullOrBlank()) {
                val streams = addonManager.fetchStreamsFromAllAddons(item.mediaType, item.imdbId)
                _uiState.update { it.copy(isResolvingStream = false) }
                val playable = streams.firstOrNull {
                    !it.isExternal && StreamCacheProvider.isPlayableStreamUrl(it.url)
                }
                if (playable != null) {
                    onResolved(playable.url, playable.streamType, playable.headers)
                } else {
                    onNoDirectStream?.invoke(item)
                        ?: _events.tryEmit("Install a Stremio stream addon or add a direct URL to play ${item.title}")
                }
                return@launch
            }
            _uiState.update { it.copy(isResolvingStream = false) }
            onNoDirectStream?.invoke(item)
                ?: _events.tryEmit("No playable stream source found for ${item.title}")
        }
    }
}
