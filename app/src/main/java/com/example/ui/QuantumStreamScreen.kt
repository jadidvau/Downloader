package com.example.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import com.example.stream.StreamItem
import com.example.stream.StreamType
import com.example.stream.WatchProgress
import com.example.ui.stream.ManageSourcesSheet
import com.example.ui.stream.StreamColors
import com.example.ui.stream.StreamDetailSheet
import com.example.ui.stream.StreamPosterImage
import com.example.ui.stream.StreamSearchOverlay
import com.example.ui.stream.StreamViewModel
import com.example.ui.stream.rememberStreamShimmerBrush

@Composable
fun QuantumStreamScreen(
    streamViewModel: StreamViewModel,
    onPlayStream: (item: StreamItem, resolvedUrl: String, streamType: StreamType, initialPositionMs: Long) -> Unit,
    onDownloadOffline: (item: StreamItem, resolvedUrl: String) -> Unit,
    onShareStream: (item: StreamItem, url: String) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by streamViewModel.uiState.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var showSourcesSheet by remember { mutableStateOf(false) }
    var selectedDetailItem by remember { mutableStateOf<StreamItem?>(null) }

    val playItem: (StreamItem, Long) -> Unit = { item, resumePos ->
        streamViewModel.resolveStream(item) { url, type ->
            selectedDetailItem = null
            onPlayStream(item, url, type, resumePos)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Full-bleed Featured Hero Banner
            item(key = "hero_banner") {
                FeaturedHeroBanner(
                    featured = uiState.featuredItem,
                    isLoading = uiState.isLoading,
                    isInMyList = uiState.featuredItem?.id in uiState.myListIds,
                    onPlay = { uiState.featuredItem?.let { playItem(it, 0L) } },
                    onToggleMyList = { uiState.featuredItem?.let(streamViewModel::toggleMyList) },
                    onInfo = { uiState.featuredItem?.let { selectedDetailItem = it } },
                    onSearchClick = { showSearch = true },
                    onSourcesClick = { showSourcesSheet = true },
                    onSettingsClick = onOpenSettings
                )
            }

            // Error banner if offline / archive unreachable
            if (!uiState.errorMessage.isNullOrBlank() && uiState.top10.isEmpty()) {
                item(key = "catalog_error") {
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
                        IconButton(onClick = streamViewModel::refreshCatalog) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_browser_reload),
                                tint = StreamColors.Crimson
                            )
                        }
                    }
                }
            }

            // Continue Watching (only visible when user has playback history)
            if (uiState.continueWatching.isNotEmpty()) {
                item(key = "continue_watching_section") {
                    Spacer(modifier = Modifier.height(14.dp))
                    SectionHeader(title = "Continue Watching")
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(uiState.continueWatching, key = { it.itemId }) { progress ->
                            ContinueWatchingCard(
                                progress = progress,
                                onPlay = { playItem(progress.item, progress.positionMs) },
                                onRemove = { streamViewModel.removeWatchProgress(progress.itemId) }
                            )
                        }
                    }
                }
            }

            // Top 10 Featured Row (stylized oversized rank numbers overlapping 2:3 posters)
            item(key = "top10_section") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = "Top 10 Featured")
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.isLoading && uiState.top10.isEmpty()) {
                    ShimmerPosterRow()
                } else {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(uiState.top10, key = { _, it -> "top_${it.id}" }) { index, item ->
                            Top10PosterCard(
                                rank = index + 1,
                                item = item,
                                onClick = { selectedDetailItem = item }
                            )
                        }
                    }
                }
            }

            // My List Row
            if (uiState.myList.isNotEmpty()) {
                item(key = "my_list_section") {
                    Spacer(modifier = Modifier.height(22.dp))
                    SectionHeader(title = "My List")
                    Spacer(modifier = Modifier.height(10.dp))
                    PosterCarouselRow(
                        items = uiState.myList,
                        onClickItem = { selectedDetailItem = it }
                    )
                }
            }

            // My Custom Sources Row
            if (uiState.customItems.isNotEmpty()) {
                item(key = "custom_sources_section") {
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
                        onClickItem = { selectedDetailItem = it }
                    )
                }
            }

            // Classic Cinema
            item(key = "classic_section") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = "Classic Cinema")
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.isLoading && uiState.classicCinema.isEmpty()) {
                    ShimmerPosterRow()
                } else {
                    PosterCarouselRow(
                        items = uiState.classicCinema,
                        onClickItem = { selectedDetailItem = it }
                    )
                }
            }

            // Sci-Fi & Mystery
            item(key = "scifi_section") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = "Sci-Fi & Mystery")
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.isLoading && uiState.sciFiMystery.isEmpty()) {
                    ShimmerPosterRow()
                } else {
                    PosterCarouselRow(
                        items = uiState.sciFiMystery,
                        onClickItem = { selectedDetailItem = it }
                    )
                }
            }

            // Documentaries
            item(key = "docs_section") {
                Spacer(modifier = Modifier.height(22.dp))
                SectionHeader(title = "Documentaries")
                Spacer(modifier = Modifier.height(10.dp))
                if (uiState.isLoading && uiState.documentaries.isEmpty()) {
                    ShimmerPosterRow()
                } else {
                    PosterCarouselRow(
                        items = uiState.documentaries,
                        onClickItem = { selectedDetailItem = it }
                    )
                }
            }

            // Subtle Manage Sources CTA Card at bottom
            item(key = "add_source_cta") {
                Spacer(modifier = Modifier.height(26.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(StreamColors.Card)
                        .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
                        .clickable { showSourcesSheet = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("stream_add_sources_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Add Your Own Streams & Playlists",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = StreamColors.TextPrimary
                        )
                        Text(
                            text = "Connect direct MP4/HLS/DASH URLs, M3U playlists, Jellyfin, Emby, or WebDAV.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StreamColors.TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(StreamColors.Crimson),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_stream_sources),
                            tint = StreamColors.TextPrimary
                        )
                    }
                }
            }
        }

        // Loading overlay while resolving lazy Internet Archive MP4 URL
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
                onSelectItem = { item ->
                    selectedDetailItem = item
                },
                onClose = { showSearch = false }
            )
        }
    }

    // Netflix-Style Detail Sheet
    selectedDetailItem?.let { detailItem ->
        StreamDetailSheet(
            item = detailItem,
            isInMyList = detailItem.id in uiState.myListIds,
            isResolving = uiState.isResolvingStream,
            moreLikeThis = uiState.allLoadedItems,
            onPlay = { playItem(it, 0L) },
            onDownloadOffline = { target ->
                streamViewModel.resolveStream(target) { url, _ ->
                    selectedDetailItem = null
                    onDownloadOffline(target, url)
                }
            },
            onToggleMyList = streamViewModel::toggleMyList,
            onShare = { target ->
                streamViewModel.resolveStream(target) { url, _ ->
                    onShareStream(target, url)
                }
            },
            onSelectRelated = { related ->
                selectedDetailItem = related
            },
            onPlayerInfoHint = onShowMessage,
            onDismiss = { selectedDetailItem = null }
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
            onDismiss = { showSourcesSheet = false }
        )
    }
}

@Composable
private fun FeaturedHeroBanner(
    featured: StreamItem?,
    isLoading: Boolean,
    isInMyList: Boolean,
    onPlay: () -> Unit,
    onToggleMyList: () -> Unit,
    onInfo: () -> Unit,
    onSearchClick: () -> Unit,
    onSourcesClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val shimmer = rememberStreamShimmerBrush()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(430.dp)
            .background(StreamColors.Canvas)
    ) {
        if (featured != null) {
            StreamPosterImage(
                url = featured.backdropUrl.ifBlank { featured.posterUrl },
                contentDescription = featured.title,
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
                            Color.Black.copy(alpha = 0.78f),
                            Color.Transparent
                        )
                    )
                )
        )

        // Bottom gradient fade seamlessly into #0A0A0A pitch black canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(230.dp)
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

        // Floating translucent top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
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
                    onClick = onSourcesClick,
                    modifier = Modifier.testTag("stream_sources_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cast,
                        contentDescription = stringResource(R.string.cd_stream_sources),
                        tint = StreamColors.TextPrimary
                    )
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
                    text = listOf(featured.genre, featured.year, "Public Domain", "HD")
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
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp
        ),
        color = StreamColors.TextPrimary,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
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
                modifier = Modifier.fillMaxSize()
            )
            // Quick Play overlay circle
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
            // Thin Crimson Progress Bar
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
            .width(154.dp)
            .height(176.dp)
            .clickable(onClick = onClick)
    ) {
        // Crisp 2:3 poster shifted right so stylized rank number overlaps the bottom-left edge
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(114.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(8.dp))
        ) {
            StreamPosterImage(
                url = item.posterUrl,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize()
            )
        }
        // Oversized outlined + dark-filled cinema rank numeral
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
private fun PosterCarouselRow(
    items: List<StreamItem>,
    onClickItem: (StreamItem) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(items, key = { it.id }) { item ->
            Column(
                modifier = Modifier
                    .width(116.dp)
                    .clickable { onClickItem(item) }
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
                        modifier = Modifier.fillMaxSize()
                    )
                    if (item.isCustomSource) {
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
    }
}

@Composable
private fun ShimmerPosterRow() {
    val brush = rememberStreamShimmerBrush()
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(5) {
            Box(
                modifier = Modifier
                    .width(116.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(brush)
            )
        }
    }
}
