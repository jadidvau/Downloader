package com.example.ui.stream

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.stream.M3uChannel
import com.example.stream.M3uPlaylistConfig
import com.example.stream.M3uPlaylistManager
import com.example.stream.StreamType

@Composable
fun LiveM3uView(
    channels: List<M3uChannel>,
    totalChannelsCount: Int,
    selectedCategory: String,
    searchQuery: String,
    isLoading: Boolean,
    isRefreshing: Boolean,
    enabledPlaylistCount: Int,
    onSelectCategory: (String) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPlayChannel: (M3uChannel) -> Unit,
    onRefresh: () -> Unit,
    onOpenManage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
            .testTag("stream_live_m3u_view")
    ) {
        // Compact Live TV Header Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(StreamColors.Crimson)
                )
                Column {
                    Text(
                        text = "Live TV & Free M3U",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = StreamColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isRefreshing) {
                            "Syncing $enabledPlaylistCount playlists..."
                        } else {
                            "${channels.size} / $totalChannelsCount streams • $enabledPlaylistCount playlists"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum"
                        ),
                        color = StreamColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenManage,
                    modifier = Modifier.testTag("m3u_manage_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.cd_m3u_manage),
                        tint = StreamColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isRefreshing,
                    modifier = Modifier.testTag("m3u_refresh_button")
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
                            contentDescription = stringResource(R.string.cd_m3u_refresh),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // Instant Search Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(StreamColors.Card)
                .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
                .padding(start = 14.dp, end = 4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(R.string.cd_m3u_search),
                tint = if (searchQuery.isNotBlank()) StreamColors.Crimson else StreamColors.TextSecondary,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search channels, movies, news, sports...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StreamColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    singleLine = true,
                    cursorBrush = SolidColor(StreamColors.Crimson),
                    textStyle = TextStyle(
                        color = StreamColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("m3u_search_input")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = { onSearchQueryChange("") },
                    modifier = Modifier.testTag("m3u_search_clear")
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

        // Category Filter Chips Row
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = M3uPlaylistManager.UI_CATEGORIES,
                key = { "m3u_cat_$it" }
            ) { category ->
                val selected = category == selectedCategory
                val bg by animateColorAsState(
                    targetValue = if (selected) StreamColors.Crimson else StreamColors.Surface,
                    animationSpec = tween(160),
                    label = "m3u_chip_bg"
                )
                val border by animateColorAsState(
                    targetValue = if (selected) StreamColors.Crimson else StreamColors.HairlineBorder,
                    animationSpec = tween(160),
                    label = "m3u_chip_border"
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(bg)
                        .border(1.dp, border, RoundedCornerShape(999.dp))
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("m3u_category_${category.lowercase().replace(' ', '_')}")
                ) {
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) StreamColors.TextPrimary else StreamColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        when {
            isLoading && channels.isEmpty() -> {
                M3uShimmerGrid()
            }

            channels.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(StreamColors.Card)
                                .border(1.dp, StreamColors.HairlineBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LiveTv,
                                contentDescription = null,
                                tint = StreamColors.Crimson,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = when {
                                enabledPlaylistCount == 0 -> "All M3U playlists are turned off"
                                searchQuery.isNotBlank() -> "No channels match \"$searchQuery\""
                                else -> "No streams in $selectedCategory right now"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = StreamColors.TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when {
                                enabledPlaylistCount == 0 -> "Enable built-in free-to-air playlists or add your own .m3u/.m3u8 URL."
                                searchQuery.isNotBlank() -> "Try another keyword or switch category to All."
                                else -> "Pull fresh playlists or pick another category above."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StreamColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                when {
                                    enabledPlaylistCount == 0 -> onOpenManage()
                                    searchQuery.isNotBlank() -> onSearchQueryChange("")
                                    else -> onRefresh()
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = StreamColors.Crimson,
                                contentColor = StreamColors.TextPrimary
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(
                                text = when {
                                    enabledPlaylistCount == 0 -> "Manage Playlists"
                                    searchQuery.isNotBlank() -> "Clear Search"
                                    else -> "Refresh Playlists"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            else -> {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 28.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("m3u_channel_grid")
                ) {
                    items(
                        items = channels,
                        key = { it.id },
                        contentType = { "m3u_channel_card" }
                    ) { channel ->
                        M3uChannelCard(
                            channel = channel,
                            onClick = { onPlayChannel(channel) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun M3uChannelCard(
    channel: M3uChannel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StreamColors.Card)
            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("m3u_card_${channel.id}")
    ) {
        // Logo Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF1A1A20), Color(0xFF101014))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (channel.logoUrl.isNotBlank()) {
                val request = remember(channel.logoUrl) {
                    ImageRequest.Builder(context)
                        .data(channel.logoUrl)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .size(280, 180)
                        .crossfade(true)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    loading = { M3uLogoFallback() },
                    error = { M3uLogoFallback() },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            } else {
                M3uLogoFallback()
            }

            // LIVE / HLS Badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(StreamColors.Crimson.copy(alpha = 0.92f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (channel.streamType == StreamType.MP4) "MP4" else "LIVE / HLS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.4.sp
                    ),
                    color = StreamColors.TextPrimary
                )
            }
        }

        // Metadata Area
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp)
        ) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp
                ),
                color = StreamColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.height(32.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(StreamColors.Surface)
                        .border(0.75.dp, StreamColors.HairlineBorder, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = channel.category,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = StreamColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val groupShort = channel.groupTitle
                if (groupShort.isNotBlank() && !groupShort.equals(channel.category, ignoreCase = true)) {
                    Text(
                        text = groupShort,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = StreamColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun M3uLogoFallback() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LiveTv,
            contentDescription = null,
            tint = StreamColors.TextMuted.copy(alpha = 0.55f),
            modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun M3uShimmerGrid() {
    val brush = rememberStreamShimmerBrush()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 158.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        items(10, key = { "m3u_shimmer_$it" }, contentType = { "shimmer" }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StreamColors.Card)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .background(brush)
                )
                Column(modifier = Modifier.padding(10.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(brush)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(brush)
                    )
                }
            }
        }
    }
}

@Composable
fun ManageM3uPlaylistsSection(
    playlists: List<M3uPlaylistConfig>,
    isRefreshing: Boolean,
    onTogglePlaylist: (String) -> Unit,
    onAddCustomPlaylist: (name: String, url: String) -> Unit,
    onRemoveCustomPlaylist: (String) -> Unit,
    onRefreshPlaylists: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nameInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StreamColors.Card)
            .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("manage_m3u_section")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = StreamColors.Crimson,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Manage M3U Playlists",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = StreamColors.TextPrimary
                    )
                    val enabled = playlists.count { it.isEnabled }
                    val totalCh = playlists.filter { it.isEnabled }.sumOf { it.channelCount }
                    Text(
                        text = "$enabled/${playlists.size} active • $totalCh cached channels",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = StreamColors.TextSecondary
                    )
                }
            }
            IconButton(
                onClick = onRefreshPlaylists,
                enabled = !isRefreshing,
                modifier = Modifier.testTag("manage_m3u_refresh_button")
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
                        contentDescription = stringResource(R.string.cd_m3u_refresh),
                        tint = StreamColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Add Custom M3U / M3U8 URL Form
        val tfColors = OutlinedTextFieldDefaults.colors(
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
            placeholder = {
                Text("Playlist name (optional)", color = StreamColors.TextMuted, maxLines = 1)
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = tfColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("m3u_custom_name_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = urlInput,
            onValueChange = { urlInput = it },
            placeholder = {
                Text(
                    "https://.../playlist.m3u or .m3u8",
                    color = StreamColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = tfColors,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("m3u_custom_url_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = {
                if (urlInput.isNotBlank()) {
                    onAddCustomPlaylist(nameInput.trim(), urlInput.trim())
                    nameInput = ""
                    urlInput = ""
                }
            },
            enabled = urlInput.isNotBlank(),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = StreamColors.Crimson,
                contentColor = StreamColors.TextPrimary,
                disabledContainerColor = StreamColors.Surface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("m3u_custom_add_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Add Custom M3U Playlist",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = StreamColors.HairlineBorder)
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            playlists.forEach { playlist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(StreamColors.Surface)
                        .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(10.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("m3u_playlist_row_${playlist.id}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = StreamColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countLabel = if (playlist.isLoaded) {
                            "${playlist.channelCount} ch"
                        } else {
                            playlist.category
                        }
                        val kindLabel = if (playlist.isBuiltIn) "Free-to-air" else "Custom"
                        Text(
                            text = "$kindLabel • $countLabel",
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = StreamColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                    if (!playlist.isBuiltIn) {
                        IconButton(
                            onClick = { onRemoveCustomPlaylist(playlist.id) },
                            modifier = Modifier.testTag("m3u_remove_${playlist.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(R.string.cd_m3u_remove),
                                tint = StreamColors.SpeedSlow,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Switch(
                        checked = playlist.isEnabled,
                        onCheckedChange = { onTogglePlaylist(playlist.id) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = StreamColors.TextPrimary,
                            checkedTrackColor = StreamColors.Crimson,
                            uncheckedThumbColor = StreamColors.TextSecondary,
                            uncheckedTrackColor = StreamColors.Card
                        ),
                        modifier = Modifier.testTag("m3u_toggle_${playlist.id}")
                    )
                }
            }
        }
    }
}
