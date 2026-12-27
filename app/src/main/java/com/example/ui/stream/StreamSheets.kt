package com.example.ui.stream

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.stream.CustomSourceType
import com.example.stream.CustomStreamSource
import com.example.stream.ResolvedAddonStream
import com.example.stream.StreamItem

private val GENRE_FILTERS = listOf("All", "Classic", "Sci-Fi", "Mystery", "Documentary", "Comedy", "Drama")
private val YEAR_FILTERS = listOf("All", "Pre-1950", "1950s", "1960s", "1970s+")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StreamDetailSheet(
    item: StreamItem,
    isInMyList: Boolean,
    isResolving: Boolean,
    isLoadingStreams: Boolean = false,
    addonStreams: List<ResolvedAddonStream> = emptyList(),
    moreLikeThis: List<StreamItem>,
    onPlay: (StreamItem) -> Unit,
    onPlayResolvedStream: (StreamItem, ResolvedAddonStream) -> Unit = { _, _ -> },
    onDownloadOffline: (StreamItem) -> Unit,
    onDownloadResolvedStream: (StreamItem, ResolvedAddonStream) -> Unit = { _, _ -> },
    onToggleMyList: (StreamItem) -> Unit,
    onShare: (StreamItem) -> Unit,
    onSelectRelated: (StreamItem) -> Unit,
    onOpenAddons: () -> Unit = {},
    onPlayerInfoHint: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StreamColors.Card,
        contentColor = StreamColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            // Widescreen backdrop preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .background(StreamColors.Canvas)
            ) {
                StreamPosterImage(
                    url = item.backdropUrl.ifBlank { item.posterUrl },
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    StreamColors.Card
                                )
                            )
                        )
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .testTag("stream_detail_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_dialog),
                        tint = StreamColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                if (isResolving) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.7f))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = StreamColors.Crimson,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Resolving stream...",
                                style = MaterialTheme.typography.labelLarge,
                                color = StreamColors.TextPrimary
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = StreamColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.year.isNotBlank()) {
                        Text(
                            text = item.year,
                            style = MaterialTheme.typography.labelMedium,
                            color = StreamColors.TextSecondary
                        )
                    }
                    if (item.durationText.isNotBlank()) {
                        Text(
                            text = "• ${item.durationText}",
                            style = MaterialTheme.typography.labelMedium,
                            color = StreamColors.TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(StreamColors.Surface)
                            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = item.qualityBadge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp
                            ),
                            color = StreamColors.TextPrimary
                        )
                    }
                    Text(
                        text = item.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = StreamColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Solid White Full-Width Play CTA
                Button(
                    onClick = { onPlay(item) },
                    enabled = !isResolving,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StreamColors.TextPrimary,
                        contentColor = StreamColors.Canvas,
                        disabledContainerColor = StreamColors.TextSecondary.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stream_detail_play_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_stream_play),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Secondary Dark Download Offline CTA (routes directly into Quantum download engine)
                Button(
                    onClick = { onDownloadOffline(item) },
                    enabled = !isResolving,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = StreamColors.SecondaryButton,
                        contentColor = StreamColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("stream_detail_download_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_stream_download_offline),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Download Offline",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.5.sp
                        )
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = item.description.ifBlank { "Available for instant streaming and offline download." },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    color = StreamColors.TextSecondary
                )

                // Parallel Addon Streams Section (for Cinemeta / Stremio catalog entries)
                if (!item.imdbId.isNullOrBlank() && item.archiveIdentifier.isNullOrBlank() && item.directUrl.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Available Addon Streams",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = StreamColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    when {
                        isLoadingStreams -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StreamColors.Surface)
                                    .padding(horizontal = 14.dp, vertical = 12.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = StreamColors.Crimson,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Querying enabled addons in parallel...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StreamColors.TextSecondary
                                )
                            }
                        }

                        addonStreams.isEmpty() -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(StreamColors.Surface)
                                    .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = "No stream addon matched this title yet.",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StreamColors.TextPrimary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Cinemeta provides official movie & series catalogs and metadata. Install any legal Stremio-compatible stream addon or add a custom link to play.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StreamColors.TextSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = onOpenAddons,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .testTag("stream_detail_open_addons_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Extension,
                                        contentDescription = null,
                                        tint = StreamColors.Crimson,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Open Addon Manager",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StreamColors.TextPrimary
                                    )
                                }
                            }
                        }

                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                addonStreams.take(10).forEachIndexed { idx, stream ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(StreamColors.Surface)
                                            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                                            .clickable { onPlayResolvedStream(item, stream) }
                                            .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp)
                                            .testTag("stream_detail_addon_stream_$idx"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(StreamColors.Crimson.copy(alpha = 0.18f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = stream.qualityLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = StreamColors.TextPrimary
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stream.title,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = StreamColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (stream.description.isNotBlank()) {
                                                Text(
                                                    text = stream.description,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = StreamColors.TextSecondary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        IconButton(
                                            onClick = { onDownloadResolvedStream(item, stream) },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = stringResource(R.string.cd_stream_download_offline),
                                                tint = StreamColors.TextSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Quick Action Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    DetailQuickAction(
                        icon = if (isInMyList) Icons.Rounded.Check else Icons.Rounded.Add,
                        label = if (isInMyList) "Saved" else "My List",
                        onClick = { onToggleMyList(item) },
                        testTag = "stream_detail_mylist_button"
                    )
                    DetailQuickAction(
                        icon = Icons.Rounded.Audiotrack,
                        label = "Audio",
                        onClick = { onPlayerInfoHint("Switch audio tracks live inside the player controls") },
                        testTag = "stream_detail_audio_button"
                    )
                    DetailQuickAction(
                        icon = Icons.Rounded.Subtitles,
                        label = "Subtitles",
                        onClick = { onPlayerInfoHint("Select embedded or load .srt/.vtt subtitles inside the player") },
                        testTag = "stream_detail_subtitles_button"
                    )
                    DetailQuickAction(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = { onShare(item) },
                        testTag = "stream_detail_share_button"
                    )
                }

                if (moreLikeThis.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(22.dp))
                    HorizontalDivider(color = StreamColors.HairlineBorder)
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "More Like This",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = StreamColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    // 3-column poster grid
                    val gridItems = moreLikeThis.filterNot { it.id == item.id }.take(9)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        gridItems.chunked(3).forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { rel ->
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(2f / 3f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(8.dp))
                                            .clickable { onSelectRelated(rel) }
                                    ) {
                                        StreamPosterImage(
                                            url = rel.posterUrl,
                                            contentDescription = rel.title,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun DetailQuickAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = StreamColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = StreamColors.TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
fun StreamSearchOverlay(
    uiState: StreamUiState,
    onQueryChange: (String) -> Unit,
    onGenreSelect: (String) -> Unit,
    onYearSelect: (String) -> Unit,
    onPlayItem: (StreamItem) -> Unit,
    onSelectItem: (StreamItem) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val showingQueryResults = uiState.searchQuery.isNotBlank() ||
        uiState.selectedGenreFilter != "All" ||
        uiState.selectedYearFilter != "All"
    val displayedItems = if (showingQueryResults) uiState.searchResults else uiState.top10

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("stream_search_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back),
                    tint = StreamColors.TextPrimary
                )
            }
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onQueryChange,
                placeholder = {
                    Text(
                        text = "Search classic films, sci-fi, playlists...",
                        color = StreamColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = StreamColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (uiState.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_url),
                                tint = StreamColors.TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StreamColors.Surface,
                    unfocusedContainerColor = StreamColors.Surface,
                    focusedBorderColor = StreamColors.Crimson,
                    unfocusedBorderColor = StreamColors.HairlineBorder,
                    focusedTextColor = StreamColors.TextPrimary,
                    unfocusedTextColor = StreamColors.TextPrimary,
                    cursorColor = StreamColors.Crimson
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("stream_search_input")
            )
        }

        // Genre chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GENRE_FILTERS.forEach { genre ->
                val selected = uiState.selectedGenreFilter == genre
                FilterChipPill(
                    label = genre,
                    selected = selected,
                    onClick = { onGenreSelect(genre) }
                )
            }
        }

        // Year chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            YEAR_FILTERS.forEach { yr ->
                val selected = uiState.selectedYearFilter == yr
                FilterChipPill(
                    label = yr,
                    selected = selected,
                    onClick = { onYearSelect(yr) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (showingQueryResults) "Search Results" else "Top Searches",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = StreamColors.TextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
        )

        if (uiState.isSearching) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = StreamColors.Crimson,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
        } else if (displayedItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (showingQueryResults) {
                        "No titles matched your filter. Try a broader keyword or clear filters."
                    } else {
                        "Top titles are still loading."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = StreamColors.TextSecondary
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(displayedItems, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(StreamColors.Card)
                            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                            .clickable { onSelectItem(item) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(104.dp)
                                .height(60.dp)
                                .clip(RoundedCornerShape(6.dp))
                        ) {
                            StreamPosterImage(
                                url = item.posterUrl,
                                contentDescription = item.title,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = StreamColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = listOf(item.year, item.sourceLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = StreamColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onPlayItem(item) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stream_search_play_${item.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, StreamColors.TextPrimary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_stream_play),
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

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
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
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = if (selected) StreamColors.Canvas else StreamColors.TextSecondary,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageSourcesSheet(
    sources: List<CustomStreamSource>,
    isRefreshing: Boolean,
    onAddSource: (name: String, url: String, type: CustomSourceType, apiKey: String) -> Unit,
    onRemoveSource: (String) -> Unit,
    onRefreshSources: () -> Unit,
    onDismiss: () -> Unit,
    m3uPlaylists: List<com.example.stream.M3uPlaylistConfig> = emptyList(),
    isRefreshingM3u: Boolean = false,
    onToggleM3uPlaylist: (String) -> Unit = {},
    onAddCustomM3uPlaylist: (name: String, url: String) -> Unit = { _, _ -> },
    onRemoveCustomM3uPlaylist: (String) -> Unit = {},
    onRefreshM3uPlaylists: () -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(CustomSourceType.DIRECT_STREAM) }
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var apiKeyInput by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StreamColors.Card,
        contentColor = StreamColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Manage Stream Sources",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = StreamColors.TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshSources,
                        enabled = !isRefreshing && sources.isNotEmpty()
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                color = StreamColors.Crimson,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_stream_refresh_sources),
                                tint = StreamColors.TextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_dialog),
                            tint = StreamColors.TextSecondary
                        )
                    }
                }
            }

            Text(
                text = "Add direct MP4 / HLS (.m3u8) / DASH (.mpd) links, IPTV/M3U playlists, or your own Jellyfin, Emby, or WebDAV server.",
                style = MaterialTheme.typography.bodySmall,
                color = StreamColors.TextSecondary
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Source Type Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CustomSourceType.entries.forEach { type ->
                    val selected = selectedType == type
                    val icon = when (type) {
                        CustomSourceType.DIRECT_STREAM -> Icons.Rounded.Link
                        CustomSourceType.M3U_PLAYLIST -> Icons.Rounded.PlaylistPlay
                        CustomSourceType.SERVER_ENDPOINT -> Icons.Rounded.Storage
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) StreamColors.Crimson.copy(alpha = 0.16f) else StreamColors.Surface)
                            .border(
                                1.dp,
                                if (selected) StreamColors.Crimson else StreamColors.HairlineBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedType = type }
                            .padding(vertical = 10.dp, horizontal = 6.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (selected) StreamColors.Crimson else StreamColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = type.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) StreamColors.TextPrimary else StreamColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            val textFieldColors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = StreamColors.Surface,
                unfocusedContainerColor = StreamColors.Surface,
                focusedBorderColor = StreamColors.Crimson,
                unfocusedBorderColor = StreamColors.HairlineBorder,
                focusedTextColor = StreamColors.TextPrimary,
                unfocusedTextColor = StreamColors.TextPrimary,
                cursorColor = StreamColors.Crimson
            )

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("Display Name") },
                placeholder = { Text("e.g. Home Jellyfin or Sci-Fi Stream", color = StreamColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = textFieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stream_source_name_input")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                label = { Text("Stream / Playlist / Server URL") },
                placeholder = { Text(selectedType.hint, color = StreamColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = textFieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stream_source_url_input")
            )

            if (selectedType == CustomSourceType.SERVER_ENDPOINT) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("API Key (optional)") },
                    placeholder = { Text("Jellyfin / Emby API token", color = StreamColors.TextMuted) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = textFieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    if (urlInput.isNotBlank()) {
                        onAddSource(nameInput, urlInput, selectedType, apiKeyInput)
                        nameInput = ""
                        urlInput = ""
                        apiKeyInput = ""
                    }
                },
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = StreamColors.Crimson,
                    contentColor = StreamColors.TextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("stream_source_add_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Add Source",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }

            if (sources.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(color = StreamColors.HairlineBorder)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Saved Sources (${sources.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = StreamColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { src ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StreamColors.Surface)
                                .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = src.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StreamColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${src.type.label} • ${src.url}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StreamColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onRemoveSource(src.id) },
                                modifier = Modifier.testTag("stream_source_remove_${src.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_stream_remove_source),
                                    tint = StreamColors.TextMuted
                                )
                            }
                        }
                    }
                }
            }

            if (m3uPlaylists.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                HorizontalDivider(color = StreamColors.HairlineBorder)
                Spacer(modifier = Modifier.height(14.dp))
                ManageM3uPlaylistsSection(
                    playlists = m3uPlaylists,
                    isRefreshing = isRefreshingM3u,
                    onTogglePlaylist = onToggleM3uPlaylist,
                    onAddCustomPlaylist = onAddCustomM3uPlaylist,
                    onRemoveCustomPlaylist = onRemoveCustomM3uPlaylist,
                    onRefreshPlaylists = onRefreshM3uPlaylists
                )
            }
        }
    }
}
