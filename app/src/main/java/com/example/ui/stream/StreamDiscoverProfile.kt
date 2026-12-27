package com.example.ui.stream

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.stream.StreamItem
import com.example.stream.StreamSubTab
import com.example.stream.WatchProgress

@Composable
fun StreamSubTabPillBar(
    selectedTab: StreamSubTab,
    onSelectTab: (StreamSubTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xB3141418))
            .border(1.dp, Color(0x26FFFFFF), RoundedCornerShape(999.dp))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        StreamSubTab.entries.forEach { tab ->
            val active = tab == selectedTab
            val bgColor by animateColorAsState(
                targetValue = if (active) StreamColors.TextPrimary else Color.Transparent,
                animationSpec = spring(stiffness = 500f),
                label = "subtab_bg"
            )
            val txtColor by animateColorAsState(
                targetValue = if (active) StreamColors.Canvas else StreamColors.TextSecondary,
                animationSpec = spring(stiffness = 500f),
                label = "subtab_txt"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(999.dp))
                    .background(bgColor)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 10.5.dp, vertical = 7.dp)
                    .testTag("stream_subtab_${tab.name.lowercase()}")
            ) {
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    ),
                    color = txtColor,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun DiscoverPosterWall(
    items: List<StreamItem>,
    totalLoadedCount: Int,
    filterQuery: String,
    mediaType: String,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    canLoadMore: Boolean,
    onFilterQueryChange: (String) -> Unit,
    onSelectMediaType: (String) -> Unit,
    onLoadMore: () -> Unit,
    onPrefetchAhead: (startIndex: Int, count: Int) -> Unit,
    onRefresh: () -> Unit,
    onSelectItem: (StreamItem) -> Unit,
    onOpenAddons: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()

    val lastVisibleIndex by remember {
        derivedStateOf {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
        }
    }
    val totalGridCount by remember {
        derivedStateOf { gridState.layoutInfo.totalItemsCount }
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            filterQuery.isBlank() &&
                totalGridCount > 0 &&
                lastVisibleIndex >= (totalGridCount - 9)
        }
    }

    LaunchedEffect(shouldLoadMore, items.size) {
        if (shouldLoadMore && canLoadMore && !isLoadingMore) {
            onLoadMore()
        }
    }

    LaunchedEffect(lastVisibleIndex, items.size) {
        if (items.isNotEmpty()) {
            onPrefetchAhead(lastVisibleIndex + 1, 9)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Ultra-compact top filter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DiscoverMediaChip(
                        label = "All",
                        selected = mediaType == "all",
                        onClick = { onSelectMediaType("all") }
                    )
                    DiscoverMediaChip(
                        label = "Movies",
                        selected = mediaType == "movie",
                        onClick = { onSelectMediaType("movie") }
                    )
                    DiscoverMediaChip(
                        label = "Series",
                        selected = mediaType == "series",
                        onClick = { onSelectMediaType("series") }
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (totalLoadedCount > 0) {
                        Text(
                            text = if (filterQuery.isBlank()) "$totalLoadedCount" else "${items.size}/$totalLoadedCount",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = StreamColors.TextMuted,
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_browser_reload),
                            tint = StreamColors.TextSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            when {
                isLoading && items.isEmpty() -> {
                    DiscoverShimmerGrid()
                }

                items.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (filterQuery.isNotBlank()) {
                                    "No matches for \"$filterQuery\""
                                } else {
                                    "Discover wall is waiting for catalogs"
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = StreamColors.TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (filterQuery.isNotBlank()) {
                                    "Try a shorter title, genre, or year."
                                } else {
                                    "Ensure Cinemeta or another catalog addon is enabled."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = StreamColors.TextSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(StreamColors.Crimson)
                                    .clickable(onClick = if (filterQuery.isNotBlank()) ({ onFilterQueryChange("") }) else onOpenAddons)
                                    .padding(horizontal = 18.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = if (filterQuery.isNotBlank()) "Clear Filter" else "Open Addons",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = StreamColors.TextPrimary
                                )
                            }
                        }
                    }
                }

                else -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(
                            start = 6.dp,
                            end = 6.dp,
                            top = 4.dp,
                            bottom = 104.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("discover_poster_grid")
                    ) {
                        items(
                            items = items,
                            key = { it.id },
                            contentType = { "discover_poster" }
                        ) { item ->
                            DiscoverWallPosterTile(
                                item = item,
                                onClick = { onSelectItem(item) }
                            )
                        }

                        if (isLoadingMore) {
                            item(
                                key = "discover_loading_more",
                                span = { GridItemSpan(3) },
                                contentType = "discover_loader"
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            color = StreamColors.Crimson,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Loading more titles...",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StreamColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom ambient fade so floating frosted pill pops cleanly over posters
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            StreamColors.Canvas.copy(alpha = 0.72f),
                            StreamColors.Canvas.copy(alpha = 0.94f)
                        )
                    )
                )
        )

        // Floating Frosted Bottom Pill Bar ("Search anything")
        FloatingFrostedSearchPill(
            query = filterQuery,
            matchCount = if (filterQuery.isNotBlank()) items.size else null,
            onQueryChange = onFilterQueryChange,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun DiscoverWallPosterTile(
    item: StreamItem,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .clip(RoundedCornerShape(10.dp))
            .background(StreamColors.Card)
            .border(0.75.dp, Color(0x14FFFFFF), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        StreamPosterImage(
            url = item.posterUrl,
            contentDescription = item.title,
            fallbackTitle = item.title,
            targetWidthPx = 300,
            targetHeightPx = 450,
            modifier = Modifier.fillMaxSize()
        )
        // Subtle minimal rating badge only (zero clutter Shiopa-style wall)
        if (item.rating.isNotBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.68f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = item.rating,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = StreamColors.SpeedMedium
                )
            }
        }
    }
}

@Composable
private fun FloatingFrostedSearchPill(
    query: String,
    matchCount: Int?,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .shadow(
                elevation = 16.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = Color.Black.copy(alpha = 0.65f),
                spotColor = Color.Black.copy(alpha = 0.65f)
            )
            .clip(RoundedCornerShape(999.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xD91A1A22),
                        Color(0xCC141418),
                        Color(0xD91A1A22)
                    )
                )
            )
            .border(1.dp, Color(0x30FFFFFF), RoundedCornerShape(999.dp))
            .padding(start = 16.dp, end = 6.dp)
            .testTag("discover_floating_search_pill")
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = stringResource(R.string.cd_stream_search),
            tint = if (query.isNotBlank()) StreamColors.Crimson else StreamColors.TextSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Search anything",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = StreamColors.TextSecondary.copy(alpha = 0.85f),
                    maxLines = 1
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                cursorBrush = SolidColor(StreamColors.Crimson),
                textStyle = TextStyle(
                    color = StreamColors.TextPrimary,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discover_search_input")
            )
        }
        if (matchCount != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(StreamColors.Crimson.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = matchCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = StreamColors.TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.testTag("discover_search_clear")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cd_clear_url),
                    tint = StreamColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun DiscoverMediaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) StreamColors.TextPrimary else StreamColors.Surface)
            .border(
                1.dp,
                if (selected) StreamColors.TextPrimary else StreamColors.HairlineBorder,
                RoundedCornerShape(999.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                fontSize = 11.5.sp
            ),
            color = if (selected) StreamColors.Canvas else StreamColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun DiscoverShimmerGrid() {
    val brush = rememberStreamShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(18, key = { "shimmer_$it" }, contentType = { "shimmer" }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(brush)
            )
        }
    }
}

@Composable
fun StreamProfileView(
    downloadsCount: Int,
    myList: List<StreamItem>,
    continueWatching: List<WatchProgress>,
    installedAddonsCount: Int,
    enabledAddonsCount: Int,
    onOpenDownloads: () -> Unit,
    onOpenAddons: () -> Unit,
    onOpenSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onSelectItem: (StreamItem) -> Unit,
    onPlayProgress: (WatchProgress) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
            .testTag("stream_profile_view"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Local Profile Card
        item(key = "profile_header", contentType = "profile_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF1A1416), StreamColors.Card)
                        )
                    )
                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(StreamColors.Crimson.copy(alpha = 0.2f))
                        .border(1.5.dp, StreamColors.Crimson, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = StreamColors.TextPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quantum Library",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = StreamColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Local offline-first profile • 150 MB cache active",
                        style = MaterialTheme.typography.labelSmall,
                        color = StreamColors.TextSecondary
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = StreamColors.TextSecondary
                    )
                }
            }
        }

        // Compact Library Counters Row
        item(key = "profile_stats", contentType = "profile_stats") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProfileStatPill(
                    label = "Downloads",
                    value = downloadsCount.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDownloads
                )
                ProfileStatPill(
                    label = "My List",
                    value = myList.size.toString(),
                    modifier = Modifier.weight(1f),
                    onClick = { myList.firstOrNull()?.let(onSelectItem) }
                )
                ProfileStatPill(
                    label = "Addons",
                    value = "$enabledAddonsCount/$installedAddonsCount",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenAddons
                )
            }
        }

        // Action List Card
        item(key = "profile_actions", contentType = "profile_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(StreamColors.Card)
                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(16.dp))
            ) {
                ProfileActionRow(
                    icon = Icons.Rounded.Download,
                    title = "Downloads",
                    subtitle = "$downloadsCount saved file(s) in Quantum Downloader",
                    onClick = onOpenDownloads,
                    testTag = "profile_downloads_row"
                )
                HorizontalDivider(color = StreamColors.HairlineBorder)
                ProfileActionRow(
                    icon = Icons.Rounded.Bookmark,
                    title = "My List",
                    subtitle = if (myList.isEmpty()) "Save movies or series for quick access" else "${myList.size} saved title(s)",
                    onClick = { myList.firstOrNull()?.let(onSelectItem) },
                    testTag = "profile_mylist_row"
                )
                HorizontalDivider(color = StreamColors.HairlineBorder)
                ProfileActionRow(
                    icon = Icons.Rounded.History,
                    title = "Continue Watching",
                    subtitle = if (continueWatching.isEmpty()) "Nothing in progress yet" else "${continueWatching.size} title(s) ready to resume",
                    onClick = { continueWatching.firstOrNull()?.let(onPlayProgress) },
                    testTag = "profile_continue_row"
                )
                HorizontalDivider(color = StreamColors.HairlineBorder)
                ProfileActionRow(
                    icon = Icons.Rounded.Extension,
                    title = "Installed Addons",
                    subtitle = "$enabledAddonsCount enabled • Manage Stremio manifests & playlists",
                    onClick = onOpenAddons,
                    testTag = "profile_addons_row"
                )
                HorizontalDivider(color = StreamColors.HairlineBorder)
                ProfileActionRow(
                    icon = Icons.Rounded.SystemUpdate,
                    title = "Check for Updates",
                    subtitle = "Verify latest Quantum Downloader release",
                    onClick = onCheckForUpdates,
                    testTag = "profile_updates_row"
                )
            }
        }

        // My List Preview Carousel
        if (myList.isNotEmpty()) {
            item(key = "profile_mylist_preview", contentType = "profile_carousel") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Saved in My List",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StreamColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = myList,
                        key = { "prof_ml_${it.id}" },
                        contentType = { "profile_poster" }
                    ) { item ->
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.75.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectItem(item) }
                        ) {
                            StreamPosterImage(
                                url = item.posterUrl,
                                contentDescription = item.title,
                                fallbackTitle = item.title,
                                targetWidthPx = 300,
                                targetHeightPx = 450,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }

        // Continue Watching Preview Carousel
        if (continueWatching.isNotEmpty()) {
            item(key = "profile_cw_preview", contentType = "profile_cw_carousel") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Continue Watching",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StreamColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = continueWatching,
                        key = { "prof_cw_${it.itemId}" },
                        contentType = { "profile_cw_card" }
                    ) { progress ->
                        Box(
                            modifier = Modifier
                                .width(176.dp)
                                .height(98.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(0.75.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .clickable { onPlayProgress(progress) }
                        ) {
                            StreamPosterImage(
                                url = progress.item.backdropUrl.ifBlank { progress.item.posterUrl },
                                contentDescription = progress.item.title,
                                fallbackTitle = progress.item.title,
                                targetWidthPx = 360,
                                targetHeightPx = 220,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_stream_play),
                                    tint = StreamColors.TextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(Color.White.copy(alpha = 0.2f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress.progressFraction.coerceAtLeast(0.05f))
                                        .height(3.dp)
                                        .background(StreamColors.Crimson)
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "profile_bottom_spacer", contentType = "spacer") {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ProfileStatPill(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(StreamColors.Card)
            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Black,
                fontFeatureSettings = "tnum"
            ),
            color = StreamColors.TextPrimary,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StreamColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StreamColors.Surface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = StreamColors.Crimson,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = StreamColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = StreamColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = StreamColors.TextMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}
