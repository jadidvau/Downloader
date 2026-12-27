package com.example.ui.stream

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.QuantumApp
import com.example.stream.CustomSourceType
import com.example.stream.CustomStreamSource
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
    val classicCinema: List<StreamItem> = emptyList(),
    val sciFiMystery: List<StreamItem> = emptyList(),
    val documentaries: List<StreamItem> = emptyList(),
    val customItems: List<StreamItem> = emptyList(),
    val myList: List<StreamItem> = emptyList(),
    val continueWatching: List<WatchProgress> = emptyList(),
    val customSources: List<CustomStreamSource> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshingSources: Boolean = false,
    val isResolvingStream: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val selectedGenreFilter: String = "All",
    val selectedYearFilter: String = "All",
    val searchResults: List<StreamItem> = emptyList(),
    val isSearching: Boolean = false
) {
    val myListIds: Set<String>
        get() = myList.mapTo(mutableSetOf()) { it.id }

    val allLoadedItems: List<StreamItem>
        get() = (customItems + top10 + classicCinema + sciFiMystery + documentaries).distinctBy { it.id }
}

class StreamViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as QuantumApp
    private val store = app.streamStore
    private val repo = app.streamCatalogRepository

    private val _uiState = MutableStateFlow(StreamUiState())
    val uiState: StateFlow<StreamUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var searchJob: Job? = null
    private var loadedSourcesSnapshot: List<CustomStreamSource> = emptyList()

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
        refreshCatalog()
    }

    fun refreshCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { repo.loadCatalog() }
                .onSuccess { snapshot ->
                    val empty = snapshot.top10.isEmpty() &&
                        snapshot.classicCinema.isEmpty() &&
                        snapshot.sciFiMystery.isEmpty() &&
                        snapshot.documentaries.isEmpty()
                    _uiState.update {
                        it.copy(
                            featuredItem = snapshot.featuredItem,
                            top10 = snapshot.top10,
                            classicCinema = snapshot.classicCinema,
                            sciFiMystery = snapshot.sciFiMystery,
                            documentaries = snapshot.documentaries,
                            isLoading = false,
                            errorMessage = if (empty) "Unable to reach Internet Archive catalog. Check connection and retry." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load public-domain catalog"
                        )
                    }
                }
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

            val remoteMatches = repo.searchArchive(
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
        onResolved: (url: String, type: StreamType) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isResolvingStream = true) }
            repo.resolvePlayableStreamUrl(item)
                .onSuccess { (url, type) ->
                    _uiState.update { it.copy(isResolvingStream = false) }
                    onResolved(url, type)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isResolvingStream = false) }
                    _events.tryEmit(err.message ?: "Could not resolve playable stream")
                }
        }
    }
}
