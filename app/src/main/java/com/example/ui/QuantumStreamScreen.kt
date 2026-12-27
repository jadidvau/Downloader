package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.stream.BuiltInCatalogs
import com.example.stream.M3uChannel
import com.example.stream.M3uPlaylistManager
import com.example.stream.StreamCacheProvider
import com.example.stream.StreamItem
import com.example.stream.StreamSubTab
import com.example.stream.StreamType
import com.example.stream.WatchProgress
import com.example.ui.stream.AddonsScreen
import com.example.ui.stream.CatalogPickerSheet
import com.example.ui.stream.DiscoverPosterWall
import com.example.ui.stream.LiveM3uView
import com.example.ui.stream.ManageSourcesSheet
import com.example.ui.stream.M3uChannelCard
import com.example.ui.stream.StreamColors
import com.example.ui.stream.StreamDetailSheet
import com.example.ui.stream.StreamPosterImage
import com.example.ui.stream.StreamProfileView
import com.example.ui.stream.StreamSearchOverlay
import com.example.ui.stream.StreamSubTabPillBar
import com.example.ui.stream.StreamViewModel
import com.example.ui.stream.rememberStreamShimmerBrush

@Composable
fun QuantumStreamScreen(
    streamViewModel: StreamViewModel,
    onPlayStream: (item: StreamItem, resolvedUrl: String, streamType: StreamType, initialPositionMs: Long, headers: Map<String, String>) -> Unit,
    onDownloadOffline: (item: StreamItem, resolvedUrl: String) -> Unit,
    onShareStream: (item: StreamItem, url: String) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    downloadsCount: Int = 0,
    onOpenDownloads: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onSearchInBrowser: (String) -> Unit = {}
) {
    val uiState by streamViewModel.uiState.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var showAddons by remember { mutableStateOf(false) }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var selectedDetailItem by remember { mutableStateOf<StreamItem?>(null) }
    var missingSourceItem by remember { mutableStateOf<StreamItem?>(null) }
    var missingSourceReason by remember { mutableStateOf<String?>(null) }

    val openDetail: (StreamItem) -> Unit = { item ->
        selectedDetailItem = item
        streamViewModel.loadDetailContext(item)
    }

    val closeDetail: () -> Unit = {
        selectedDetailItem = null
        streamViewModel.clearDetailContext()
    }

    val safeLaunchPlayer: (StreamItem, String, StreamType, Long, Map<String, String>) -> Unit =
        { item, url, type, resumePos, headers ->
            val invalidReason = StreamCacheProvider.validatePlayableUrlReason(url)
            if (invalidReason != null) {
                missingSourceItem = item
                missingSourceReason = invalidReason
            } else {
                closeDetail()
                onPlayStream(item, url, type, resumePos, headers)
            }
        }

    val playItemWithFreshCheck: (StreamItem, Long, Boolean) -> Unit = { item, resumePos, forceFresh ->
        streamViewModel.resolveStream(
            item = item,
            forceFreshAddonLookup = forceFresh,
            onNoDirectStream = { fallbackItem ->
                missingSourceItem = fallbackItem
                missingSourceReason = null
            }
        ) { url, type, headers ->
            safeLaunchPlayer(item, url, type, resumePos, headers)
        }
    }

    val playItem: (StreamItem, Long) -> Unit = { item, resumePos ->
        playItemWithFreshCheck(item, resumePos, false)
    }

    val playM3uChannel: (M3uChannel) -> Unit = { channel ->
        val item = M3uPlaylistManager.toStreamItem(channel)
        safeLaunchPlayer(item, channel.streamUrl, channel.streamType, 0L, channel.headers)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sleek Home | Discover | Profile Pill Switcher Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StreamColors.Canvas)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StreamSubTabPillBar(
                    selectedTab = uiState.activeSubTab,
                    onSelectTab = streamViewModel::selectSubTab
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showAddons = true },
                        modifier = Modifier.testTag("stream_addons_top_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (uiState.enabledAddonCount > 0) {
                                    Badge(
                                        containerColor = StreamColors.Crimson,
                                        contentColor = StreamColors.TextPrimary
                                    ) {
                                        Text(
                                            text = uiState.enabledAddonCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = stringResource(R.string.cd_stream_addons),
                                tint = StreamColors.TextPrimary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { showSearch = true },
                        modifier = Modifier.testTag("stream_search_top_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_stream_search),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }

            Crossfade(
                targetState = uiState.activeSubTab,
                animationSpec = tween(durationMillis = 180),
                label = "stream_subtab_crossfade",
                modifier = Modifier.weight(1f)
            ) { activeTab ->
                when (activeTab) {
                    StreamSubTab.LIVE -> {
                        LiveM3uView(
                            channels = uiState.filteredM3uChannels,
                            totalChannelsCount = uiState.m3uChannels.size,
                            selectedCategory = uiState.selectedM3uCategory,
                            searchQuery = uiState.m3uSearchQuery,
                            isLoading = uiState.isLoadingM3u,
                            isRefreshing = uiState.isRefreshingM3u,
                            enabledPlaylistCount = uiState.m3uPlaylists.count { it.isEnabled },
                            onSelectCategory = streamViewModel::selectM3uCategory,
                            onSearchQueryChange = streamViewModel::updateM3uSearchQuery,
                            onPlayChannel = playM3uChannel,
                            onRefresh = { streamViewModel.refreshM3uPlaylists(forceRefresh = true) },
                            onOpenManage = { showAddons = true }
                        )
                    }

                    StreamSubTab.DISCOVER -> {
                        DiscoverPosterWall(
                            items = uiState.filteredDiscoverItems,
                            totalLoadedCount = uiState.discoverItems.size,
                            filterQuery = uiState.discoverFilterQuery,
                            mediaType = uiState.discoverMediaType,
                            isLoading = uiState.isLoadingDiscover,
                            isLoadingMore = uiState.isLoadingMoreDiscover,
                            canLoadMore = uiState.canLoadMoreDiscover,
                            onFilterQueryChange = streamViewModel::updateDiscoverFilterQuery,
                            onSelectMediaType = streamViewModel::selectDiscoverMediaType,
                            onLoadMore = streamViewModel::loadNextDiscoverPage,
                            onPrefetchAhead = { start, count ->
                                streamViewModel.prefetchRowPosters(uiState.filteredDiscoverItems, start, count)
                            },
                            onRefresh = streamViewModel::refreshDiscoverWall,
                            onSelectItem = openDetail,
                            onOpenAddons = { showAddons = true }
                        )
                    }

                    StreamSubTab.PROFILE -> {
                        StreamProfileView(
                            downloadsCount = downloadsCount,
                            myList = uiState.myList,
                            continueWatching = uiState.continueWatching,
                            installedAddonsCount = uiState.installedAddons.size,
                            enabledAddonsCount = uiState.enabledAddonCount,
                            onOpenDownloads = onOpenDownloads,
                            onOpenAddons = { showAddons = true },
                            onOpenSettings = onOpenSettings,
                            onCheckForUpdates = onCheckForUpdates,
                            onSelectItem = openDetail,
                            onPlayProgress = { progress -> playItemWithFreshCheck(progress.item, progress.positionMs, true) }
                        )
                    }

                    StreamSubTab.HOME -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 32.dp)
                        ) {
                            // Full-bleed Featured Hero Banner with Stremio-style Catalog Picker Dropdown
                            item(key = "hero_banner", contentType = "hero_banner") {
                                FeaturedHeroBanner(
                    featured = uiState.featuredItem,
                    isLoading = uiState.isLoading,
                    isInMyList = uiState.featuredItem?.id in uiState.myListIds,
                    activeAddonCount = uiState.enabledAddonCount,
                    selectedCatalogLabel = uiState.selectedCatalog.label,
                    onOpenCatalogPicker = { showCatalogPicker = true },
                    onPlay = { uiState.featuredItem?.let { playItem(it, 0L) } },
                    onToggleMyList = { uiState.featuredItem?.let(streamViewModel::toggleMyList) },
                    onInfo = { uiState.featuredItem?.let(openDetail) },
                    onSearchClick = { showSearch = true },
                    onAddonsClick = { showAddons = true },
                    onSettingsClick = onOpenSettings
                )
            }

            // Free-to-Air Live TV & M3U Preview Carousel
            if (uiState.m3uChannels.isNotEmpty()) {
                item(key = "home_live_m3u_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader(
                            title = "Live & Free M3U",
                            badge = "${uiState.m3uChannels.size} LIVE"
                        )
                        TextButton(
                            onClick = { streamViewModel.selectSubTab(StreamSubTab.LIVE) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_live_see_all_button")
                        ) {
                            Text(
                                text = "See All",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = StreamColors.Crimson
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(
                            items = uiState.m3uChannels.take(16),
                            key = { "home_m3u_${it.id}" },
                            contentType = { "m3u_home_card" }
                        ) { ch ->
                            M3uChannelCard(
                                channel = ch,
                                onClick = { playM3uChannel(ch) },
                                modifier = Modifier.width(168.dp)
                            )
                        }
                    }
                }
            }

            // Dynamic Selected Catalog Carousel (shown when user picks any non-default catalog)
            if (uiState.selectedCatalog.id != BuiltInCatalogs.DEFAULT_ID) {
                item(key = "selected_catalog_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(14.dp))
                    SectionHeader(
                        title = uiState.selectedCatalog.label,
                        badge = uiState.selectedCatalog.group
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    when {
                        uiState.isLoadingSelectedCatalog && uiState.selectedCatalogItems.isEmpty() -> {
                            ShimmerPosterRow()
                        }
                        uiState.selectedCatalogItems.isEmpty() -> {
                            Text(
                                text = "No matching entries returned for ${uiState.selectedCatalog.label}. Try another category or refresh.",
                                style = MaterialTheme.typography.bodySmall,
                                color = StreamColors.TextSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                            )
                        }
                        else -> {
                            PaginatedPosterCarouselRow(
                                items = uiState.selectedCatalogItems,
                                isLoadingMore = uiState.isLoadingNextPage,
                                onLoadMore = streamViewModel::loadNextPageForSelectedCatalog,
                                onClickItem = openDetail
                            )
                        }
                    }
                }
            }

            // Error banner if offline / catalogs unreachable
            if (!uiState.errorMessage.isNullOrBlank() && uiState.top10.isEmpty()) {
                item(key = "catalog_error", contentType = "error_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(StreamColors.Card)
                            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = StreamColors.TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        IconButton(onClick = { streamViewModel.refreshCatalog(forceRefresh = true) }) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_browser_reload),
                                tint = StreamColors.Crimson
                            )
                        }
                    }
                }
            }

            // Continue Watching
            if (uiState.continueWatching.isNotEmpty()) {
                item(key = "continue_watching_section", contentType = "cw_section") {
                    Spacer(modifier = Modifier.height(14.dp))
                    SectionHeader(title = "Continue Watching")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = uiState.continueWatching,
                            key = { it.itemId },
                            contentType = { "cw_card" }
                        ) { progress ->
                            ContinueWatchingCard(
                                progress = progress,
                                onPlay = { playItemWithFreshCheck(progress.item, progress.positionMs, true) },
                                onRemove = { streamViewModel.removeWatchProgress(progress.itemId) }
                            )
                        }
                    }
                }
            }

            // Top 10 Featured Row (Cinemeta high-res posters with stylized rank numerals)
            item(key = "top10_section", contentType = "top10_section") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = "Top 10 Featured")
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.isLoading && uiState.top10.isEmpty()) {
                    ShimmerPosterRow()
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(
                            items = uiState.top10,
                            key = { _, it -> "top_${it.id}" },
                            contentType = { _, _ -> "top10_card" }
                        ) { index, item ->
                            Top10PosterCard(
                                rank = index + 1,
                                item = item,
                                onClick = { openDetail(item) }
                            )
                        }
                    }
                }
            }

            // Popular Movies (Cinemeta)
            if (uiState.popularMovies.isNotEmpty() || uiState.isLoading) {
                item(key = "popular_movies_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Popular Movies", badge = "Cinemeta")
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.isLoading && uiState.popularMovies.isEmpty()) {
                        ShimmerPosterRow()
                    } else {
                        PosterCarouselRow(
                            items = uiState.popularMovies,
                            onPrefetchAhead = { start ->
                                streamViewModel.prefetchRowPosters(uiState.popularMovies, start, count = 6)
                            },
                            onClickItem = openDetail
                        )
                    }
                }
            }

            // Popular Series (Cinemeta)
            if (uiState.popularSeries.isNotEmpty()) {
                item(key = "popular_series_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Popular Series", badge = "Cinemeta")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.popularSeries,
                        onPrefetchAhead = { start ->
                            streamViewModel.prefetchRowPosters(uiState.popularSeries, start, count = 6)
                        },
                        onClickItem = openDetail
                    )
                }
            }

            // Top Rated Movies (Cinemeta IMDB)
            if (uiState.topRatedMovies.isNotEmpty()) {
                item(key = "top_rated_movies_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Top Rated", badge = "IMDb")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.topRatedMovies,
                        onPrefetchAhead = { start ->
                            streamViewModel.prefetchRowPosters(uiState.topRatedMovies, start, count = 6)
                        },
                        onClickItem = openDetail
                    )
                }
            }

            // Extra rows from user-installed third-party Stremio catalog addons
            items(
                items = uiState.extraAddonRows,
                key = { (title, _) -> "addon_row_$title" },
                contentType = { "carousel_section" }
            ) { (title, rowItems) ->
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = title)
                Spacer(modifier = Modifier.height(10.dp))
                PosterCarouselRow(
                    items = rowItems,
                    onPrefetchAhead = { start ->
                        streamViewModel.prefetchRowPosters(rowItems, start, count = 6)
                    },
                    onClickItem = openDetail
                )
            }

            // My List Row
            if (uiState.myList.isNotEmpty()) {
                item(key = "my_list_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "My List")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.myList,
                        onClickItem = openDetail
                    )
                }
            }

            // My Custom Sources Row
            if (uiState.customItems.isNotEmpty()) {
                item(key = "custom_sources_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "My Custom Sources",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = StreamColors.TextPrimary
                        )
                        Text(
                            text = "Manage",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = StreamColors.Crimson,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { showSourcesSheet = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    PosterCarouselRow(
                        items = uiState.customItems,
                        onClickItem = openDetail,
                        onPrefetchAhead = { start ->
                            streamViewModel.prefetchRowPosters(uiState.customItems, start, count = 6)
                        }
                    )
                }
            }

            // Expanded Public Domain Cinema (Internet Archive, rows=50)
            if (uiState.classicCinema.isNotEmpty() || uiState.isLoading) {
                item(key = "classic_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Free Public Domain Cinema", badge = "Direct MP4")
                    Spacer(modifier = Modifier.height(10.dp))
                    if (uiState.isLoading && uiState.classicCinema.isEmpty()) {
                        ShimmerPosterRow()
                    } else {
                        PosterCarouselRow(
                            items = uiState.classicCinema,
                            onClickItem = openDetail,
                            onPrefetchAhead = { start ->
                                streamViewModel.prefetchRowPosters(uiState.classicCinema, start, count = 6)
                            }
                        )
                    }
                }
            }

            // Sci-Fi & Mystery
            if (uiState.sciFiMystery.isNotEmpty()) {
                item(key = "scifi_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Sci-Fi & Mystery", badge = "Archive")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.sciFiMystery,
                        onClickItem = openDetail,
                        onPrefetchAhead = { start ->
                            streamViewModel.prefetchRowPosters(uiState.sciFiMystery, start, count = 6)
                        }
                    )
                }
            }

            // Documentaries
            if (uiState.documentaries.isNotEmpty()) {
                item(key = "docs_section", contentType = "carousel_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "Documentaries", badge = "Archive")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.documentaries,
                        onClickItem = openDetail,
                        onPrefetchAhead = { start ->
                            streamViewModel.prefetchRowPosters(uiState.documentaries, start, count = 6)
                        }
                    )
                }
            }

            // Addons & Playlists CTA Banner
            item(key = "add_source_cta", contentType = "cta_banner") {
                Spacer(modifier = Modifier.height(26.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StreamColors.Card)
                        .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
                        .clickable { showAddons = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("stream_add_sources_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Addons & Custom Playlists",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = StreamColors.TextPrimary
                        )
                        Text(
                            text = "Install Stremio manifest.json addons, M3U playlists, Jellyfin, or direct stream links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StreamColors.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(StreamColors.Crimson),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = stringResource(R.string.cd_stream_addons),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
                    }
                }
            }
        }

        // Loading overlay while resolving stream
        if (uiState.isResolvingStream && selectedDetailItem == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        color = StreamColors.Crimson,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Preparing stream...",
                        style = MaterialTheme.typography.titleSmall,
                        color = StreamColors.TextPrimary
                    )
                }
            }
        }

        // Fullscreen Search Overlay
        if (showSearch) {
            StreamSearchOverlay(
                uiState = uiState,
                onQueryChange = streamViewModel::updateSearchQuery,
                onGenreSelect = streamViewModel::updateGenreFilter,
                onYearSelect = streamViewModel::updateYearFilter,
                onPlayItem = { item ->
                    showSearch = false
                    playItem(item, 0L)
                },
                onSelectItem = openDetail,
                onClose = { showSearch = false }
            )
        }

        // Fullscreen Stremio-Compatible Addons Manager Screen
        if (showAddons) {
            AddonsScreen(
                addons = uiState.installedAddons,
                isInstalling = uiState.isInstallingAddon,
                installError = uiState.addonInstallError,
                onInstallFromUrl = streamViewModel::installAddonFromUrl,
                onToggleEnabled = streamViewModel::toggleAddonEnabled,
                onUninstall = streamViewModel::uninstallAddon,
                onMoveUp = streamViewModel::moveAddonUp,
                onMoveDown = streamViewModel::moveAddonDown,
                onConfigure = streamViewModel::configureAddon,
                onOpenCustomSources = {
                    showSourcesSheet = true
                },
                onRefreshCatalogs = {
                    streamViewModel.refreshCatalog(forceRefresh = true)
                    streamViewModel.refreshM3uPlaylists(forceRefresh = true)
                    onShowMessage("Refreshing catalogs & M3U playlists...")
                },
                onBack = { showAddons = false },
                m3uPlaylists = uiState.m3uPlaylists,
                isRefreshingM3u = uiState.isRefreshingM3u,
                onToggleM3uPlaylist = streamViewModel::toggleM3uPlaylist,
                onAddCustomM3uPlaylist = streamViewModel::addCustomM3uPlaylist,
                onRemoveCustomM3uPlaylist = streamViewModel::removeCustomM3uPlaylist,
                onRefreshM3uPlaylists = { streamViewModel.refreshM3uPlaylists(forceRefresh = true) }
            )
        }
    }

    // Netflix-Style Detail Sheet
    val displayedDetail = uiState.detailMetaItem ?: selectedDetailItem
    displayedDetail?.let { detailItem ->
        StreamDetailSheet(
            item = detailItem,
            isInMyList = detailItem.id in uiState.myListIds,
            isResolving = uiState.isResolvingStream,
            isLoadingStreams = uiState.isLoadingDetailStreams,
            addonStreams = uiState.detailStreams,
            moreLikeThis = uiState.allLoadedItems,
            onPlay = { playItem(it, 0L) },
            onPlayResolvedStream = { target, resolved ->
                if (resolved.isExternal) {
                    missingSourceItem = target
                    missingSourceReason = "External link cannot play inside the built-in player"
                } else {
                    safeLaunchPlayer(target, resolved.url, resolved.streamType, 0L, resolved.headers)
                }
            },
            onDownloadOffline = { target ->
                streamViewModel.resolveStream(
                    item = target,
                    onNoDirectStream = {
                        onShowMessage("Pick a stream below or install a stream addon in Addons")
                    }
                ) { url, _, _ ->
                    closeDetail()
                    onDownloadOffline(target, url)
                }
            },
            onDownloadResolvedStream = { target, resolved ->
                closeDetail()
                onDownloadOffline(target, resolved.url)
            },
            onToggleMyList = streamViewModel::toggleMyList,
            onShare = { target ->
                streamViewModel.resolveStream(target) { url, _, _ ->
                    onShareStream(target, url)
                }
            },
            onSelectRelated = openDetail,
            onOpenAddons = {
                closeDetail()
                showAddons = true
            },
            onPlayerInfoHint = onShowMessage,
            onDismiss = closeDetail
        )
    }

    // Stremio-Style Catalog Picker Bottom Sheet
    if (showCatalogPicker) {
        CatalogPickerSheet(
            options = uiState.catalogOptions,
            selectedOption = uiState.selectedCatalog,
            onSelect = streamViewModel::selectCatalog,
            onDismiss = { showCatalogPicker = false }
        )
    }

    // Manage Custom Sources Bottom Sheet
    if (showSourcesSheet) {
        ManageSourcesSheet(
            sources = uiState.customSources,
            isRefreshing = uiState.isRefreshingSources,
            onAddSource = streamViewModel::addCustomSource,
            onRemoveSource = streamViewModel::removeCustomSource,
            onRefreshSources = { streamViewModel.refreshCustomSources(silent = false) },
            onDismiss = { showSourcesSheet = false },
            m3uPlaylists = uiState.m3uPlaylists,
            isRefreshingM3u = uiState.isRefreshingM3u,
            onToggleM3uPlaylist = streamViewModel::toggleM3uPlaylist,
            onAddCustomM3uPlaylist = streamViewModel::addCustomM3uPlaylist,
            onRemoveCustomM3uPlaylist = streamViewModel::removeCustomM3uPlaylist,
            onRefreshM3uPlaylists = { streamViewModel.refreshM3uPlaylists(forceRefresh = true) }
        )
    }

    // Missing / Invalid Direct Stream Source Dialog (prevents black 0.0 MB/s screen)
    missingSourceItem?.let {
        AlertDialog(
            onDismissRequest = {
                missingSourceItem = null
                missingSourceReason = null
            },
            containerColor = StreamColors.Card,
            titleContentColor = StreamColors.TextPrimary,
            textContentColor = StreamColors.TextSecondary,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "No Stream Source",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "No direct stream URL is linked for this title. Choose a legal Public Domain movie, add your own M3U/MP4/HLS source in Addons, or play a downloaded file.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StreamColors.TextSecondary
                    )
                    if (!missingSourceReason.isNullOrBlank()) {
                        Text(
                            text = "Details: $missingSourceReason",
                            style = MaterialTheme.typography.labelSmall,
                            color = StreamColors.TextMuted
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        missingSourceItem = null
                        missingSourceReason = null
                        showAddons = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StreamColors.Crimson,
                        contentColor = StreamColors.TextPrimary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("stream_missing_addons_button")
                ) {
                    Text(text = "Addons", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            missingSourceItem = null
                            missingSourceReason = null
                            closeDetail()
                            onOpenDownloads()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("stream_missing_downloads_button")
                    ) {
                        Text(text = "Downloads", color = StreamColors.TextPrimary)
                    }
                    TextButton(
                        onClick = {
                            missingSourceItem = null
                            missingSourceReason = null
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("stream_missing_close_button")
                    ) {
                        Text(text = "Close", color = StreamColors.TextSecondary)
                    }
                }
            }
        )
    }
}

@Composable
private fun FeaturedHeroBanner(
    featured: StreamItem?,
    isLoading: Boolean,
    isInMyList: Boolean,
    activeAddonCount: Int,
    selectedCatalogLabel: String,
    onOpenCatalogPicker: () -> Unit,
    onPlay: () -> Unit,
    onToggleMyList: () -> Unit,
    onInfo: () -> Unit,
    onSearchClick: () -> Unit,
    onAddonsClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val shimmer = rememberStreamShimmerBrush()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(450.dp)
            .background(StreamColors.Canvas)
    ) {
        if (featured != null) {
            StreamPosterImage(
                url = featured.backdropUrl.ifBlank { featured.posterUrl },
                contentDescription = featured.title,
                fallbackTitle = featured.title,
                targetWidthPx = 720,
                targetHeightPx = 450,
                modifier = Modifier.fillMaxSize()
            )
        } else if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(shimmer)
            )
        }

        // Top gradient scrim for floating translucent top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.80f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Bottom gradient fade seamlessly into #0A0A0A pitch black canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            StreamColors.Canvas.copy(alpha = 0.78f),
                            StreamColors.Canvas
                        )
                    )
                )
        )

        // Floating translucent top bar + Catalog Picker Chip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(StreamColors.Crimson),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Q",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            ),
                            color = StreamColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Quantum Stream",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = StreamColors.TextPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.testTag("stream_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_stream_search),
                            tint = StreamColors.TextPrimary
                        )
                    }
                    IconButton(
                        onClick = onAddonsClick,
                        modifier = Modifier.testTag("stream_addons_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (activeAddonCount > 0) {
                                    Badge(
                                        containerColor = StreamColors.Crimson,
                                        contentColor = StreamColors.TextPrimary
                                    ) {
                                        Text(
                                            text = activeAddonCount.toString(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFeatureSettings = "tnum"
                                            )
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = stringResource(R.string.cd_stream_addons),
                                tint = StreamColors.TextPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.testTag("stream_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_stream_profile),
                            tint = StreamColors.TextPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Stremio-style Catalog Picker Dropdown Button ("Popular ▾")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenCatalogPicker)
                    .padding(horizontal = 14.dp, vertical = 7.dp)
                    .testTag("stream_catalog_picker_button")
            ) {
                Text(
                    text = selectedCatalogLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp
                    ),
                    color = StreamColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = StreamColors.TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Centered Title, Tags, and 3 Action Buttons over bottom fade
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (featured != null) {
                Text(
                    text = featured.title,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.5).sp
                    ),
                    color = StreamColors.TextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = listOf(
                        featured.genre,
                        featured.year,
                        if (featured.rating.isNotBlank()) "★ ${featured.rating}" else "",
                        featured.sourceLabel
                    )
                        .filter { it.isNotBlank() }
                        .joinToString("  •  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = StreamColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // + My List
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onToggleMyList)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("stream_hero_mylist_button")
                    ) {
                        Icon(
                            imageVector = if (isInMyList) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_stream_my_list),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = if (isInMyList) "Saved" else "My List",
                            style = MaterialTheme.typography.labelSmall,
                            color = StreamColors.TextPrimary
                        )
                    }

                    // Solid White Play Pill
                    Button(
                        onClick = onPlay,
                        shape = RoundedCornerShape(6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StreamColors.TextPrimary,
                            contentColor = StreamColors.Canvas
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("stream_hero_play_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(R.string.cd_stream_play),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Play",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        )
                    }

                    // Info
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onInfo)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("stream_hero_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = stringResource(R.string.cd_stream_info),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "Info",
                            style = MaterialTheme.typography.labelSmall,
                            color = StreamColors.TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, badge: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp
            ),
            color = StreamColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (!badge.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(StreamColors.Surface)
                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = StreamColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ContinueWatchingCard(
    progress: WatchProgress,
    onPlay: () -> Unit,
    onRemove: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(StreamColors.Card)
            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onPlay)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            StreamPosterImage(
                url = progress.item.backdropUrl.ifBlank { progress.item.posterUrl },
                contentDescription = progress.item.title,
                fallbackTitle = progress.item.title,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f))
                    .border(1.5.dp, StreamColors.TextPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.cd_stream_play),
                    tint = StreamColors.TextPrimary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.BottomCenter)
                    .background(Color.White.copy(alpha = 0.25f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.progressFraction.coerceAtLeast(0.04f))
                        .height(3.dp)
                        .background(StreamColors.Crimson)
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = progress.item.title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = StreamColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_stream_remove_progress),
                    tint = StreamColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun Top10PosterCard(
    rank: Int,
    item: StreamItem,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .width(158.dp)
            .height(178.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(116.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(8.dp))
        ) {
            StreamPosterImage(
                url = item.posterUrl,
                contentDescription = item.title,
                fallbackTitle = item.title,
                modifier = Modifier.fillMaxSize()
            )
        }
        val rankStyle = TextStyle(
            fontSize = 86.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-4).sp
        )
        Text(
            text = rank.toString(),
            style = rankStyle.copy(
                drawStyle = Stroke(width = 7f, join = StrokeJoin.Round)
            ),
            color = StreamColors.TextPrimary.copy(alpha = 0.85f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-2).dp, y = 12.dp)
        )
        Text(
            text = rank.toString(),
            style = rankStyle,
            color = StreamColors.Canvas,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-2).dp, y = 12.dp)
        )
    }
}

@Composable
private fun PaginatedPosterCarouselRow(
    items: List<StreamItem>,
    isLoadingMore: Boolean,
    onLoadMore: () -> Unit,
    onClickItem: (StreamItem) -> Unit
) {
    val listState = rememberLazyListState()
    val shouldLoadMore by remember {
        derivedStateOf {
            val total = listState.layoutInfo.totalItemsCount
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            total > 0 && lastVisible >= total - 4
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(
            items = items,
            key = { it.id },
            contentType = { "poster_card" }
        ) { item ->
            PosterCardTile(item = item, onClick = { onClickItem(item) })
        }
        if (isLoadingMore) {
            item(key = "loading_more_spinner", contentType = "row_loader") {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(177.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = StreamColors.Crimson,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PosterCarouselRow(
    items: List<StreamItem>,
    onClickItem: (StreamItem) -> Unit,
    onPrefetchAhead: (startIndex: Int) -> Unit = {}
) {
    val listState = rememberLazyListState()
    val lastVisible by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
    }
    LaunchedEffect(lastVisible, items.size) {
        if (items.isNotEmpty()) {
            onPrefetchAhead(lastVisible + 1)
        }
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(
            items = items,
            key = { it.id },
            contentType = { "poster_card" }
        ) { item ->
            PosterCardTile(item = item, onClick = { onClickItem(item) })
        }
    }
}

@Composable
private fun PosterCardTile(
    item: StreamItem,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(118.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(8.dp))
        ) {
            StreamPosterImage(
                url = item.posterUrl,
                contentDescription = item.title,
                fallbackTitle = item.title,
                targetWidthPx = 300,
                targetHeightPx = 450,
                modifier = Modifier.fillMaxSize()
            )
            if (item.rating.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "★ ${item.rating}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = StreamColors.SpeedMedium
                    )
                }
            } else if (item.isCustomSource) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StreamColors.Crimson)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = item.streamType.badge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = StreamColors.TextPrimary
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelSmall,
            color = StreamColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShimmerPosterRow() {
    val brush = rememberStreamShimmerBrush()
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(6) {
            Box(
                modifier = Modifier
                    .width(118.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush)
            )
        }
    }
}
