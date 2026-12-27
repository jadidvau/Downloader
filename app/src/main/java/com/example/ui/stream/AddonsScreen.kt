package com.example.ui.stream

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.stream.AddonManager
import com.example.stream.InstalledAddon
import com.example.stream.M3uPlaylistConfig

@Composable
fun AddonsScreen(
    addons: List<InstalledAddon>,
    isInstalling: Boolean,
    installError: String?,
    onInstallFromUrl: (String) -> Unit,
    onToggleEnabled: (String) -> Unit,
    onUninstall: (String) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onConfigure: (InstalledAddon) -> Unit,
    onOpenCustomSources: () -> Unit,
    onRefreshCatalogs: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    m3uPlaylists: List<M3uPlaylistConfig> = emptyList(),
    isRefreshingM3u: Boolean = false,
    onToggleM3uPlaylist: (String) -> Unit = {},
    onAddCustomM3uPlaylist: (name: String, url: String) -> Unit = { _, _ -> },
    onRemoveCustomM3uPlaylist: (String) -> Unit = {},
    onRefreshM3uPlaylists: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    var manifestUrlInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StreamColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("addons_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_navigate_back),
                    tint = StreamColors.TextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Addons",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = StreamColors.TextPrimary
                )
                Text(
                    text = "Stremio manifest.json protocol • ${addons.count { it.isEnabled }} active",
                    style = MaterialTheme.typography.labelSmall,
                    color = StreamColors.TextSecondary
                )
            }
            IconButton(
                onClick = onRefreshCatalogs,
                modifier = Modifier.testTag("addons_refresh_cache_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cached,
                    contentDescription = stringResource(R.string.cd_stream_refresh_sources),
                    tint = StreamColors.TextPrimary
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Install Addon From URL Card
            item(key = "install_addon_card") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(StreamColors.Card)
                        .border(1.dp, StreamColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Text(
                        text = "Install Addon from URL",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = StreamColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Paste any Stremio-compatible manifest.json or stremio:// URL to add catalogs, metadata, or legal stream providers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StreamColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = manifestUrlInput,
                        onValueChange = { manifestUrlInput = it },
                        placeholder = {
                            Text(
                                text = "https://example.com/manifest.json",
                                color = StreamColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                            .fillMaxWidth()
                            .testTag("addon_url_input")
                    )
                    if (!installError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = installError,
                            style = MaterialTheme.typography.labelSmall,
                            color = StreamColors.SpeedSlow
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (manifestUrlInput.isNotBlank()) {
                                onInstallFromUrl(manifestUrlInput.trim())
                                manifestUrlInput = ""
                            }
                        },
                        enabled = !isInstalling && manifestUrlInput.isNotBlank(),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = StreamColors.Crimson,
                            contentColor = StreamColors.TextPrimary,
                            disabledContainerColor = StreamColors.Surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("addon_install_button")
                    ) {
                        if (isInstalling) {
                            CircularProgressIndicator(
                                color = StreamColors.TextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Validating manifest...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_addon_install),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Install Addon",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }

            item(key = "installed_header") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Installed Addons (${addons.size})",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = StreamColors.TextPrimary
                )
            }

            itemsIndexed(addons, key = { _, addon -> addon.id }) { index, addon ->
                AddonCard(
                    addon = addon,
                    canMoveUp = index > 0,
                    canMoveDown = index < addons.lastIndex,
                    onToggleEnabled = { onToggleEnabled(addon.id) },
                    onUninstall = { onUninstall(addon.id) },
                    onMoveUp = { onMoveUp(addon.id) },
                    onMoveDown = { onMoveDown(addon.id) },
                    onConfigure = {
                        if (addon.id == AddonManager.CUSTOM_ADDON_ID) {
                            onOpenCustomSources()
                        } else {
                            onConfigure(addon)
                        }
                    }
                )
            }

            if (m3uPlaylists.isNotEmpty()) {
                item(key = "manage_m3u_playlists_section") {
                    Spacer(modifier = Modifier.height(6.dp))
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

            item(key = "addons_bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddonCard(
    addon: InstalledAddon,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onToggleEnabled: () -> Unit,
    onUninstall: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onConfigure: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StreamColors.Card)
            .border(
                1.dp,
                if (addon.isEnabled) StreamColors.HairlineBorder else StreamColors.Surface,
                RoundedCornerShape(14.dp)
            )
            .padding(14.dp)
            .testTag("addon_card_${addon.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(StreamColors.Surface),
                contentAlignment = Alignment.Center
            ) {
                val fallbackIcon = when (addon.id) {
                    AddonManager.ARCHIVE_ADDON_ID -> Icons.Rounded.Public
                    AddonManager.CUSTOM_ADDON_ID -> Icons.Rounded.PlaylistPlay
                    else -> Icons.Rounded.Extension
                }
                Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = if (addon.isEnabled) StreamColors.Crimson else StreamColors.TextMuted,
                    modifier = Modifier.size(24.dp)
                )
                if (addon.logo.isNotBlank()) {
                    AsyncImage(
                        model = addon.logo,
                        contentDescription = addon.name,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = addon.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = StreamColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(StreamColors.Surface)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "v${addon.version}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = StreamColors.TextSecondary
                        )
                    }
                }
                if (addon.isBuiltIn) {
                    Text(
                        text = "Built-in • Official / Legal",
                        style = MaterialTheme.typography.labelSmall,
                        color = StreamColors.SpeedFast.copy(alpha = 0.85f)
                    )
                }
            }

            Switch(
                checked = addon.isEnabled,
                onCheckedChange = { onToggleEnabled() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StreamColors.TextPrimary,
                    checkedTrackColor = StreamColors.Crimson,
                    uncheckedThumbColor = StreamColors.TextSecondary,
                    uncheckedTrackColor = StreamColors.Surface
                )
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = addon.description,
            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
            color = StreamColors.TextSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Types & Resources tags
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            addon.types.forEach { t ->
                val pretty = when (t.lowercase()) {
                    "movie" -> "Movies"
                    "series" -> "Series"
                    "channel" -> "Channels"
                    else -> t.replaceFirstChar { it.uppercase() }
                }
                AddonChip(text = pretty, isAccent = false)
            }
            addon.resources.forEach { r ->
                AddonChip(text = r.replaceFirstChar { it.uppercase() }, isAccent = true)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bottom Actions Row (Reorder + Configure + Uninstall)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = stringResource(R.string.cd_addon_move_up),
                        tint = if (canMoveUp) StreamColors.TextSecondary else StreamColors.TextMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = stringResource(R.string.cd_addon_move_down),
                        tint = if (canMoveDown) StreamColors.TextSecondary else StreamColors.TextMuted.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (addon.configurable || addon.id == AddonManager.CUSTOM_ADDON_ID) {
                    OutlinedButton(
                        onClick = onConfigure,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_addon_configure),
                            tint = StreamColors.TextPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (addon.id == AddonManager.CUSTOM_ADDON_ID) "Playlists" else "Configure",
                            style = MaterialTheme.typography.labelMedium,
                            color = StreamColors.TextPrimary
                        )
                    }
                }
                if (!addon.isBuiltIn) {
                    IconButton(
                        onClick = onUninstall,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .testTag("addon_uninstall_${addon.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_addon_uninstall),
                            tint = StreamColors.SpeedSlow,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddonChip(text: String, isAccent: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isAccent) StreamColors.Crimson.copy(alpha = 0.14f) else StreamColors.Surface)
            .border(
                1.dp,
                if (isAccent) StreamColors.Crimson.copy(alpha = 0.4f) else StreamColors.HairlineBorder,
                RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (isAccent) StreamColors.TextPrimary else StreamColors.TextSecondary
        )
    }
}
