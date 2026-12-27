package com.example.ui

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.net.TrafficStats
import android.os.Process
import android.util.Rational
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.DownloadCategory
import com.example.data.DownloadEntity
import com.example.stream.StreamCacheProvider
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumBorderGlow
import com.example.ui.theme.QuantumObsidian
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumSurfaceElevated
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
private val QUALITY_PRESET_CAPS = listOf(
    "4K" to Pair(3840, 2160),
    "1080p" to Pair(1920, 1080),
    "720p" to Pair(1280, 720),
    "480p" to Pair(854, 480)
)

private enum class AspectRatioMode(val label: String, val resizeMode: Int) {
    FIT("FIT", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    FILL("FILL", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    ZOOM("ZOOM", AspectRatioFrameLayout.RESIZE_MODE_ZOOM);

    fun next(): AspectRatioMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

private data class MediaTrackItem(
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)

private data class VideoQualityTrackItem(
    val group: Tracks.Group,
    val trackIndex: Int,
    val label: String,
    val detail: String?,
    val height: Int,
    val isSelected: Boolean
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantumPlayerScreen(
    item: DownloadEntity,
    mediaUri: Uri,
    isInPipMode: Boolean,
    onOpenExternally: (DownloadEntity) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    initialPositionMs: Long = 0L,
    streamMimeTypeHint: String? = null,
    streamHeaders: Map<String, String> = emptyMap(),
    onSaveWatchProgress: ((positionMs: Long, durationMs: Long) -> Unit)? = null
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context.findActivity() }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val isAudio = remember(item.fileName, item.mimeType) {
        DownloadCategory.isAudioFile(item.fileName, item.mimeType)
    }

    // Persist playback position across configuration/orientation/PiP transitions
    var savedPositionMs by rememberSaveable(mediaUri.toString()) {
        mutableLongStateOf(initialPositionMs.coerceAtLeast(0L))
    }
    var selectedSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var isFullscreen by rememberSaveable { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(AspectRatioMode.FIT) }

    var showControls by remember { mutableStateOf(true) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showTrackSheet by remember { mutableStateOf(false) }
    var interactionTick by remember { mutableIntStateOf(0) }

    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackErrorTitle by remember(mediaUri) { mutableStateOf<String?>(null) }
    var playbackErrorDetail by remember(mediaUri) { mutableStateOf<String?>(null) }
    var playbackErrorCode by remember(mediaUri) { mutableIntStateOf(0) }
    val errorHost = remember(mediaUri) {
        mediaUri.host?.removePrefix("www.")?.takeIf { it.isNotBlank() }
    }
    var stripRefererFallback by remember(mediaUri) { mutableStateOf(false) }
    var triedNoRefererFallback by remember(mediaUri) { mutableStateOf(false) }
    var currentPositionMs by remember { mutableLongStateOf(savedPositionMs) }
    var totalDurationMs by remember { mutableLongStateOf(0L) }
    var isLiveStream by remember(mediaUri) { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    val seekInteractionSource = remember { MutableInteractionSource() }

    // Available video quality, audio & subtitle tracks from Media3
    var videoQualityTracks by remember { mutableStateOf<List<VideoQualityTrackItem>>(emptyList()) }
    var autoQualitySelected by remember { mutableStateOf(true) }
    var manualQualityCapLabel by remember { mutableStateOf<String?>(null) }
    var audioTracks by remember { mutableStateOf<List<MediaTrackItem>>(emptyList()) }
    var subtitleTracks by remember { mutableStateOf<List<MediaTrackItem>>(emptyList()) }
    var subtitlesDisabled by remember { mutableStateOf(false) }
    var externalSubtitleUri by remember { mutableStateOf<Uri?>(null) }

    // Live streaming speed meter state (DefaultBandwidthMeter + TrafficStats byte-rate)
    val isRemoteStream = remember(mediaUri) {
        val scheme = mediaUri.scheme?.lowercase().orEmpty()
        scheme == "http" || scheme == "https"
    }
    var liveSpeedBytesPerSec by remember { mutableLongStateOf(0L) }
    var liveBufferPercent by remember { mutableIntStateOf(0) }
    var liveResolutionLabel by remember { mutableStateOf<String?>(null) }

    // Gesture HUD state (brightness / volume)
    var gestureHudLabel by remember { mutableStateOf<String?>(null) }
    var gestureHudIsBrightness by remember { mutableStateOf(true) }
    var gestureHudFraction by remember { mutableFloatStateOf(0.5f) }
    var gestureSeq by remember { mutableIntStateOf(0) }

    // Double-tap seek feedback
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var seekFeedbackIsForward by remember { mutableStateOf(true) }
    var seekFeedbackSeq by remember { mutableIntStateOf(0) }

    var brightnessLevel by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (current in 0f..1f) current else 0.5f)
    }

    val buildMediaItem: (Uri?) -> MediaItem = remember(mediaUri, streamMimeTypeHint) {
        { extSubUri ->
            val builder = MediaItem.Builder().setUri(mediaUri)
            val resolvedMime = when {
                !streamMimeTypeHint.isNullOrBlank() -> streamMimeTypeHint
                mediaUri.toString().substringBefore('?').endsWith(".m3u8", ignoreCase = true) ->
                    MimeTypes.APPLICATION_M3U8
                mediaUri.toString().substringBefore('?').endsWith(".mpd", ignoreCase = true) ->
                    MimeTypes.APPLICATION_MPD
                else -> null
            }
            if (resolvedMime != null) {
                builder.setMimeType(resolvedMime)
            }
            if (extSubUri != null) {
                val subPath = extSubUri.toString().lowercase()
                val subMime = if (subPath.endsWith(".vtt")) MimeTypes.TEXT_VTT else MimeTypes.APPLICATION_SUBRIP
                val subConfig = MediaItem.SubtitleConfiguration.Builder(extSubUri)
                    .setMimeType(subMime)
                    .setLanguage("en")
                    .setLabel("External Subtitle")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
                builder.setSubtitleConfigurations(listOf(subConfig))
            }
            builder.build()
        }
    }

    val bandwidthMeter = remember(context) {
        DefaultBandwidthMeter.Builder(context).build()
    }

    val trackSelector = remember(context) {
        DefaultTrackSelector(context, AdaptiveTrackSelection.Factory()).apply {
            parameters = buildUponParameters()
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .setExceedVideoConstraintsIfNecessary(false)
                .build()
        }
    }

    val exoPlayer = remember(mediaUri, streamHeaders, stripRefererFallback) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs — anti-buffering cushion for mobile data
                60_000, // maxBufferMs — deep forward buffer without re-fetching
                1_200,  // bufferForPlaybackMs — fast startup
                2_500   // bufferForPlaybackAfterRebufferMs — quick stall recovery
            )
            .build()
        val builder = ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setBandwidthMeter(bandwidthMeter)
            .setLoadControl(loadControl)
        if (isRemoteStream) {
            val cacheDataSourceFactory = StreamCacheProvider.createCacheDataSourceFactory(
                context = context,
                streamUrl = mediaUri.toString(),
                streamHeaders = streamHeaders,
                stripReferer = stripRefererFallback
            )
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
        }
        builder.build().apply {
            setMediaItem(buildMediaItem(externalSubtitleUri))
            if (savedPositionMs > 0L) {
                seekTo(savedPositionMs)
            }
            prepare()
            playWhenReady = true
        }
    }

    val externalSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val wasPlaying = exoPlayer.playWhenReady
            externalSubtitleUri = uri
            subtitlesDisabled = false
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            exoPlayer.setMediaItem(buildMediaItem(uri), resumePos)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = wasPlaying
            showTrackSheet = false
            interactionTick++
        }
    }

    // Listen to Media3 playback state & tracks (HLS/DASH quality, dual-audio, embedded subtitles)
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                    onSaveWatchProgress?.invoke(pos, dur)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING && playbackErrorTitle == null
                if (playbackState == Player.STATE_READY) {
                    playbackErrorTitle = null
                    playbackErrorDetail = null
                    playbackErrorCode = 0
                }
                val dur = exoPlayer.duration
                if (dur > 0L && dur != C.TIME_UNSET) {
                    totalDurationMs = dur
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode ?: 0
                // Automatic 403 fallback: retry once with NO Referer/Origin header before showing error
                if (isRemoteStream && httpCode == 403 && !triedNoRefererFallback && !stripRefererFallback) {
                    triedNoRefererFallback = true
                    savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(savedPositionMs)
                    playbackErrorTitle = null
                    playbackErrorDetail = null
                    playbackErrorCode = 0
                    isBuffering = true
                    stripRefererFallback = true
                    return
                }
                isBuffering = false
                isPlaying = false
                playbackErrorCode = httpCode
                val (title, detail) = describePlaybackError(error)
                playbackErrorTitle = title
                playbackErrorDetail = detail
            }

            override fun onTracksChanged(tracks: Tracks) {
                videoQualityTracks = extractVideoQualityTracks(tracks)
                autoQualitySelected = !exoPlayer.trackSelectionParameters.overrides.keys
                    .any { it.type == C.TRACK_TYPE_VIDEO }
                audioTracks = extractTracks(tracks, C.TRACK_TYPE_AUDIO, "Audio")
                subtitleTracks = extractTracks(tracks, C.TRACK_TYPE_TEXT, "Subtitle")
                subtitlesDisabled = exoPlayer.trackSelectionParameters.disabledTrackTypes
                    .contains(C.TRACK_TYPE_TEXT)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            savedPositionMs = pos
            onSaveWatchProgress?.invoke(pos, dur)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Poll playback position smoothly every 250ms, persist Continue Watching every ~3s, and sample live stream speed
    LaunchedEffect(exoPlayer, isScrubbing, isRemoteStream) {
        var tickCount = 0
        val uid = Process.myUid()
        var lastRxBytes = TrafficStats.getUidRxBytes(uid)
        var lastSampleTimeMs = System.currentTimeMillis()
        while (true) {
            if (!isScrubbing) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                currentPositionMs = pos
                savedPositionMs = pos
            }
            val dur = exoPlayer.duration
            if (dur > 0L && dur != C.TIME_UNSET) {
                totalDurationMs = dur
            }
            isLiveStream = exoPlayer.isCurrentMediaItemLive
            liveBufferPercent = exoPlayer.bufferedPercentage.coerceIn(0, 100)
            exoPlayer.videoFormat?.height?.takeIf { it > 0 }?.let { h ->
                liveResolutionLabel = when {
                    h >= 2160 -> "4K"
                    h >= 1440 -> "1440p"
                    h >= 1080 -> "1080p"
                    h >= 720 -> "720p"
                    h >= 480 -> "480p"
                    else -> "${h}p"
                }
            }
            tickCount++
            if (isRemoteStream && tickCount % 4 == 0) {
                val now = System.currentTimeMillis()
                val elapsedMs = (now - lastSampleTimeMs).coerceAtLeast(1L)
                val currentRxBytes = TrafficStats.getUidRxBytes(uid)
                val measured = if (currentRxBytes != TrafficStats.UNSUPPORTED.toLong() &&
                    lastRxBytes != TrafficStats.UNSUPPORTED.toLong() &&
                    currentRxBytes >= lastRxBytes
                ) {
                    ((currentRxBytes - lastRxBytes) * 1000L) / elapsedMs
                } else {
                    (bandwidthMeter.bitrateEstimate / 8L).coerceAtLeast(0L)
                }
                liveSpeedBytesPerSec = measured
                lastRxBytes = currentRxBytes
                lastSampleTimeMs = now
            }
            if (tickCount % 12 == 0 && exoPlayer.isPlaying && onSaveWatchProgress != null) {
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val safeDur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
                onSaveWatchProgress.invoke(pos, safeDur)
            }
            delay(250L)
        }
    }

    LaunchedEffect(selectedSpeed) {
        exoPlayer.setPlaybackSpeed(selectedSpeed)
    }

    LaunchedEffect(isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    // Auto-hide controls smoothly after 3.5 seconds while playing and unlocked
    LaunchedEffect(showControls, isPlaying, isLocked, showSpeedMenu, showTrackSheet, interactionTick) {
        if (showControls && isPlaying && !isLocked && !showSpeedMenu && !showTrackSheet) {
            delay(3_500L)
            showControls = false
        }
    }

    // Auto-hide unlock pill after 3 seconds when locked
    LaunchedEffect(showControls, isLocked, interactionTick) {
        if (showControls && isLocked) {
            delay(3_000L)
            showControls = false
        }
    }

    LaunchedEffect(gestureSeq) {
        if (gestureHudLabel != null) {
            delay(900L)
            gestureHudLabel = null
        }
    }

    LaunchedEffect(seekFeedbackSeq) {
        if (seekFeedbackText != null) {
            delay(650L)
            seekFeedbackText = null
        }
    }

    // Immersive landscape fullscreen toggle
    LaunchedEffect(isFullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Restore system orientation, bars, and window brightness on exit
    DisposableEffect(Unit) {
        onDispose {
            activity?.let { act ->
                act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                val controller = WindowCompat.getInsetsController(act.window, view)
                controller.show(WindowInsetsCompat.Type.systemBars())
                val params = act.window.attributes
                params.screenBrightness = -1f
                act.window.attributes = params
            }
        }
    }

    BackHandler {
        when {
            isLocked -> {
                showControls = true
                interactionTick++
            }
            isFullscreen -> isFullscreen = false
            else -> {
                savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                onClose()
            }
        }
    }

    val skipBy: (Long) -> Unit = { deltaMs ->
        val dur = exoPlayer.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = (exoPlayer.currentPosition + deltaMs).coerceIn(0L, dur)
        exoPlayer.seekTo(target)
        currentPositionMs = target
        savedPositionMs = target
        seekFeedbackIsForward = deltaMs > 0L
        seekFeedbackText = if (deltaMs > 0L) "+10s" else "-10s"
        seekFeedbackSeq++
        interactionTick++
    }

    val enterPip = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            val pipParams = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            runCatching { activity.enterPictureInPictureMode(pipParams) }
        }
    }

    val displayPositionMs = if (isScrubbing) scrubPositionMs else currentPositionMs
    val safeDurationMs = totalDurationMs.coerceAtLeast(0L)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video Surface (custom Compose overlay replaces default ExoPlayer chrome)
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    resizeMode = aspectMode.resizeMode
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { playerView ->
                if (playerView.player !== exoPlayer) {
                    playerView.player = exoPlayer
                }
                playerView.useController = false
                playerView.resizeMode = aspectMode.resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // Minimalist Audio Artwork Backdrop for audio-only files
        if (isAudio && !isInPipMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(QuantumObsidian, Color(0xFF101320), QuantumObsidian)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 32.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(116.dp)
                            .clip(CircleShape)
                            .background(QuantumSurfaceElevated)
                            .border(1.dp, ElectricViolet.copy(alpha = 0.45f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = ElectricVioletSoft,
                            modifier = Modifier.size(52.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = item.fileName,
                        style = MaterialTheme.typography.titleMedium,
                        color = QuantumTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "QUANTUM AUDIO",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 1.4.sp
                        ),
                        color = QuantumTextMuted
                    )
                }
            }
        }

        // Gesture Layer: Tap to toggle controls, Double-Tap left/right ±10s, Vertical Swipe L=Brightness / R=Volume
        if (!isInPipMode) {
            Row(modifier = Modifier.fillMaxSize()) {
                // Left Half: Brightness swipe + Double-tap -10s
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(isLocked) {
                            detectTapGestures(
                                onTap = {
                                    showControls = !showControls
                                    if (showControls) interactionTick++
                                },
                                onDoubleTap = {
                                    if (!isLocked) skipBy(-10_000L)
                                    else {
                                        showControls = true
                                        interactionTick++
                                    }
                                }
                            )
                        }
                        .pointerInput(isLocked) {
                            if (!isLocked) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    val delta = -dragAmount / 520f
                                    val next = (brightnessLevel + delta).coerceIn(0.05f, 1.0f)
                                    brightnessLevel = next
                                    activity?.window?.let { window ->
                                        val lp = window.attributes
                                        lp.screenBrightness = next
                                        window.attributes = lp
                                    }
                                    gestureHudIsBrightness = true
                                    gestureHudFraction = next
                                    gestureHudLabel = "${(next * 100).roundToInt()}%"
                                    gestureSeq++
                                }
                            }
                        }
                )
                // Right Half: Volume swipe + Double-tap +10s
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(isLocked) {
                            detectTapGestures(
                                onTap = {
                                    showControls = !showControls
                                    if (showControls) interactionTick++
                                },
                                onDoubleTap = {
                                    if (!isLocked) skipBy(10_000L)
                                    else {
                                        showControls = true
                                        interactionTick++
                                    }
                                }
                            )
                        }
                        .pointerInput(isLocked) {
                            if (!isLocked) {
                                detectVerticalDragGestures { _, dragAmount ->
                                    val maxVol = audioManager
                                        .getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                        .coerceAtLeast(1)
                                    val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val currentFrac = currentVol.toFloat() / maxVol.toFloat()
                                    val delta = -dragAmount / 480f
                                    val nextFrac = (currentFrac + delta).coerceIn(0f, 1f)
                                    val targetVol = (nextFrac * maxVol).roundToInt()
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    if (nextFrac > 0f && isMuted) isMuted = false
                                    gestureHudIsBrightness = false
                                    gestureHudFraction = nextFrac
                                    gestureHudLabel = "${(nextFrac * 100).roundToInt()}%"
                                    gestureSeq++
                                }
                            }
                        }
                )
            }
        }

        // Double-tap seek pill animation
        AnimatedVisibility(
            visible = seekFeedbackText != null && !isInPipMode,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .align(if (seekFeedbackIsForward) Alignment.CenterEnd else Alignment.CenterStart)
                .padding(horizontal = 44.dp)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black.copy(alpha = 0.62f))
                    .border(1.dp, QuantumBorderGlow, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = if (seekFeedbackIsForward) Icons.Rounded.Forward10 else Icons.Rounded.Replay10,
                    contentDescription = null,
                    tint = QuantumTextPrimary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = seekFeedbackText.orEmpty(),
                    style = MaterialTheme.typography.labelLarge,
                    color = QuantumTextPrimary
                )
            }
        }

        // Centered Brightness / Volume HUD Pill (only visible while dragging)
        AnimatedVisibility(
            visible = gestureHudLabel != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .width(204.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(QuantumSurface.copy(alpha = 0.88f))
                    .border(1.dp, QuantumBorderGlow, RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = if (gestureHudIsBrightness) {
                        Icons.Rounded.Brightness6
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    },
                    contentDescription = null,
                    tint = if (gestureHudIsBrightness) NeonCyan else NeonEmerald,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                LinearProgressIndicator(
                    progress = { gestureHudFraction },
                    color = if (gestureHudIsBrightness) NeonCyan else NeonEmerald,
                    trackColor = QuantumBorderGlow,
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = gestureHudLabel.orEmpty(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    color = QuantumTextPrimary
                )
            }
        }

        // Buffering spinner when stream is loading (hidden while error card is shown)
        if (isBuffering && playbackErrorTitle == null && !isInPipMode) {
            CircularProgressIndicator(
                color = ElectricViolet,
                trackColor = QuantumBorderGlow,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
            )
        }

        // Sleek Playback Error Overlay Card (surfaces real HTTP/network/format errors)
        if (playbackErrorTitle != null && !isInPipMode) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .zIndex(10f)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xEE141418))
                    .border(1.dp, Color(0x40FF5C8A), RoundedCornerShape(18.dp))
                    .padding(horizontal = 22.dp, vertical = 20.dp)
                    .testTag("player_error_card")
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0x26FF5C8A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF5C8A),
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = playbackErrorTitle.orEmpty(),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = QuantumTextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = playbackErrorDetail.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = QuantumTextSecondary,
                    textAlign = TextAlign.Center
                )
                if (!errorHost.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Source: $errorHost",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = QuantumTextMuted,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("player_error_source_host")
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(savedPositionMs)
                            playbackErrorTitle = null
                            playbackErrorDetail = null
                            isBuffering = true
                            if (playbackErrorCode == 403 && isRemoteStream) {
                                // Toggle Referer stripping on manual 403 retry
                                stripRefererFallback = !stripRefererFallback
                            } else {
                                exoPlayer.setMediaItem(buildMediaItem(externalSubtitleUri), savedPositionMs)
                                exoPlayer.prepare()
                                exoPlayer.playWhenReady = true
                            }
                            interactionTick++
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE50914),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_retry_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                    OutlinedButton(
                        onClick = { onOpenExternally(item) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, QuantumBorderGlow),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("player_error_external_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = QuantumTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open Externally",
                            style = MaterialTheme.typography.labelLarge,
                            color = QuantumTextPrimary,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(savedPositionMs)
                        onClose()
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("player_error_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_player_back),
                        tint = QuantumTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Back",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = QuantumTextSecondary
                    )
                }
            }
        }

        // Screen-Locked Floating Unlock Button Only
        if (!isInPipMode && isLocked) {
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .background(QuantumSurface.copy(alpha = 0.88f))
                        .border(1.dp, QuantumBorderGlow, RoundedCornerShape(999.dp))
                        .clickable {
                            isLocked = false
                            showControls = true
                            interactionTick++
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("player_unlock_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_player_unlock),
                        tint = ElectricVioletSoft,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Unlock",
                        style = MaterialTheme.typography.labelLarge,
                        color = QuantumTextPrimary
                    )
                }
            }
        }

        // Full Cinema Controls Overlay (Auto-Hides after 3.5s)
        if (!isInPipMode && !isLocked) {
            AnimatedVisibility(
                visible = showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Subtle Top Bar with Gradient Scrim
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xD908090D),
                                        Color(0x6608090D),
                                        Color.Transparent
                                    )
                                )
                            )
                            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (isFullscreen) {
                                    isFullscreen = false
                                } else {
                                    savedPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                    onClose()
                                }
                            },
                            modifier = Modifier.testTag("player_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_player_back),
                                tint = QuantumTextPrimary
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = item.fileName,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                ),
                                color = QuantumTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isRemoteStream) {
                                Spacer(modifier = Modifier.height(2.dp))
                                LiveSpeedPill(
                                    bytesPerSec = liveSpeedBytesPerSec,
                                    resolutionLabel = liveResolutionLabel,
                                    bufferPercent = liveBufferPercent,
                                    isBuffering = isBuffering
                                )
                            }
                        }

                        // Compact Speed Dropdown Pill (no horizontal overflow!)
                        Box {
                            val speedLabel = formatSpeedLabel(selectedSpeed)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(QuantumSurfaceElevated.copy(alpha = 0.85f))
                                    .border(1.dp, QuantumBorderGlow, RoundedCornerShape(999.dp))
                                    .clickable {
                                        showSpeedMenu = true
                                        interactionTick++
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("player_speed_menu_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = stringResource(R.string.cd_player_speed),
                                    tint = ElectricVioletSoft,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = QuantumTextPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = {
                                    showSpeedMenu = false
                                    interactionTick++
                                },
                                containerColor = QuantumSurfaceElevated
                            ) {
                                PLAYBACK_SPEEDS.forEach { speed ->
                                    val selected = speed == selectedSpeed
                                    val label = formatSpeedLabel(speed)
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFeatureSettings = "tnum"
                                                ),
                                                color = if (selected) ElectricVioletSoft else QuantumTextPrimary
                                            )
                                        },
                                        trailingIcon = if (selected) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = ElectricVioletSoft,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        } else null,
                                        onClick = {
                                            selectedSpeed = speed
                                            showSpeedMenu = false
                                            interactionTick++
                                        },
                                        modifier = Modifier.testTag("player_speed_$label")
                                    )
                                }
                            }
                        }

                        // Audio / Subtitle Tracks Selector Button (dual-audio .mkv & embedded subtitles)
                        IconButton(
                            onClick = {
                                showTrackSheet = true
                                interactionTick++
                            },
                            modifier = Modifier.testTag("player_tracks_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Subtitles,
                                contentDescription = stringResource(R.string.cd_player_tracks),
                                tint = if (audioTracks.size > 1 || subtitleTracks.isNotEmpty()) {
                                    ElectricVioletSoft
                                } else {
                                    QuantumTextSecondary
                                },
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = { onOpenExternally(item) },
                            modifier = Modifier.testTag("player_external_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = stringResource(R.string.cd_player_external),
                                tint = QuantumTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Center Frosted Playback Controls (-10s • Play/Pause • +10s)
                    if (!isBuffering && playbackErrorTitle == null) {
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(28.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .border(1.dp, QuantumBorderGlow, CircleShape)
                                    .clickable { skipBy(-10_000L) }
                                    .testTag("player_rewind_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = stringResource(R.string.cd_player_rewind_10),
                                    tint = QuantumTextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(QuantumSurfaceElevated.copy(alpha = 0.78f))
                                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                    .clickable {
                                        if (exoPlayer.isPlaying) {
                                            exoPlayer.pause()
                                        } else {
                                            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                                exoPlayer.seekTo(0L)
                                            }
                                            exoPlayer.play()
                                        }
                                        interactionTick++
                                    }
                                    .testTag("player_play_pause_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_player_play_pause),
                                    tint = QuantumTextPrimary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .border(1.dp, QuantumBorderGlow, CircleShape)
                                    .clickable { skipBy(10_000L) }
                                    .testTag("player_forward_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = stringResource(R.string.cd_player_forward_10),
                                    tint = QuantumTextPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }

                    // Bottom Bar with Gradient Scrim, Seekbar, Timers, & Action Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color(0x9908090D),
                                        Color(0xE608090D)
                                    )
                                )
                            )
                            .navigationBarsPadding()
                            .windowInsetsPadding(WindowInsets.displayCutout)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        // Elapsed / Total Duration (tabular-nums)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isLiveStream) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFFE50914))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                            .testTag("player_live_badge")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(Color.White)
                                        )
                                        Text(
                                            text = "LIVE",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Black,
                                                fontSize = 9.5.sp,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = Color.White
                                        )
                                    }
                                }
                                Text(
                                    text = if (isLiveStream && safeDurationMs <= 0L) {
                                        formatPlayerTime(displayPositionMs)
                                    } else {
                                        "${formatPlayerTime(displayPositionMs)} / ${formatPlayerTime(safeDurationMs)}"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = QuantumTextPrimary,
                                    modifier = Modifier.testTag("player_timer_text")
                                )
                            }
                            if (aspectMode != AspectRatioMode.FIT && !isAudio) {
                                Text(
                                    text = aspectMode.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = ElectricVioletSoft
                                )
                            }
                        }

                        // Interactive Precision Seekbar (clean circular thumb, zero stray vertical bar artifact)
                        Slider(
                            value = if (safeDurationMs > 0L) {
                                (displayPositionMs.toFloat() / safeDurationMs.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            },
                            onValueChange = { fraction ->
                                isScrubbing = true
                                scrubPositionMs = (fraction * safeDurationMs).toLong()
                                interactionTick++
                            },
                            onValueChangeFinished = {
                                if (safeDurationMs > 0L) {
                                    exoPlayer.seekTo(scrubPositionMs)
                                    currentPositionMs = scrubPositionMs
                                    savedPositionMs = scrubPositionMs
                                }
                                isScrubbing = false
                                interactionTick++
                            },
                            enabled = safeDurationMs > 0L,
                            interactionSource = seekInteractionSource,
                            thumb = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (safeDurationMs > 0L) ElectricVioletSoft
                                            else Color.White.copy(alpha = 0.45f)
                                        )
                                )
                            },
                            track = { sliderState ->
                                SliderDefaults.Track(
                                    sliderState = sliderState,
                                    enabled = safeDurationMs > 0L,
                                    colors = SliderDefaults.colors(
                                        thumbColor = ElectricVioletSoft,
                                        activeTrackColor = ElectricViolet,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                                        disabledActiveTrackColor = ElectricViolet.copy(alpha = 0.45f),
                                        disabledInactiveTrackColor = Color.White.copy(alpha = 0.18f)
                                    ),
                                    drawStopIndicator = null,
                                    thumbTrackGapSize = 0.dp,
                                    modifier = Modifier.height(4.dp)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_seek_slider")
                        )

                        // Bottom Control Strip: Lock • Mute • Aspect Ratio • Rotate/Fullscreen • PiP
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        isLocked = true
                                        showControls = true
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_lock_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LockOpen,
                                        contentDescription = stringResource(R.string.cd_player_lock),
                                        tint = QuantumTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        isMuted = !isMuted
                                        interactionTick++
                                    },
                                    modifier = Modifier.testTag("player_mute_button")
                                ) {
                                    Icon(
                                        imageVector = if (isMuted) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = stringResource(R.string.cd_player_mute),
                                        tint = if (isMuted) ElectricVioletSoft else QuantumTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (!isAudio) {
                                    // Aspect Ratio Pill (FIT / FILL / ZOOM)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(QuantumSurfaceElevated.copy(alpha = 0.72f))
                                            .border(1.dp, QuantumBorderGlow, RoundedCornerShape(999.dp))
                                            .clickable {
                                                aspectMode = aspectMode.next()
                                                interactionTick++
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                            .testTag("player_aspect_ratio_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AspectRatio,
                                            contentDescription = stringResource(R.string.cd_player_aspect_ratio),
                                            tint = QuantumTextSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = aspectMode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.SemiBold
                                            ),
                                            color = QuantumTextPrimary
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            isFullscreen = !isFullscreen
                                            interactionTick++
                                        },
                                        modifier = Modifier.testTag("player_fullscreen_button")
                                    ) {
                                        Icon(
                                            imageVector = if (isFullscreen) {
                                                Icons.Rounded.FullscreenExit
                                            } else {
                                                Icons.Rounded.Fullscreen
                                            },
                                            contentDescription = stringResource(R.string.cd_player_fullscreen),
                                            tint = QuantumTextPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        IconButton(
                                            onClick = enterPip,
                                            modifier = Modifier.testTag("player_pip_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.PictureInPictureAlt,
                                                contentDescription = stringResource(R.string.cd_player_pip),
                                                tint = QuantumTextSecondary,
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
        }
    }

    // Video Quality, Audio & Subtitle Track Selector Modal Sheet
    if (showTrackSheet) {
        TrackSelectorSheet(
            videoQualityTracks = videoQualityTracks,
            autoQualitySelected = autoQualitySelected && manualQualityCapLabel == null,
            manualQualityCapLabel = manualQualityCapLabel,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            subtitlesDisabled = subtitlesDisabled,
            hasExternalSubtitle = externalSubtitleUri != null,
            onSelectAutoQuality = {
                val params = trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .clearVideoSizeConstraints()
                    .setMaxVideoBitrate(Int.MAX_VALUE)
                    .build()
                trackSelector.parameters = params
                autoQualitySelected = true
                manualQualityCapLabel = null
                showTrackSheet = false
                interactionTick++
            },
            onSelectQualityPreset = { label, maxW, maxH ->
                val params = trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .setMaxVideoSize(maxW, maxH)
                    .build()
                trackSelector.parameters = params
                autoQualitySelected = false
                manualQualityCapLabel = label
                showTrackSheet = false
                interactionTick++
            },
            onSelectQuality = { quality ->
                val params = trackSelector.buildUponParameters()
                    .clearOverridesOfType(C.TRACK_TYPE_VIDEO)
                    .clearVideoSizeConstraints()
                    .setOverrideForType(
                        TrackSelectionOverride(quality.group.mediaTrackGroup, quality.trackIndex)
                    )
                    .build()
                trackSelector.parameters = params
                autoQualitySelected = false
                manualQualityCapLabel = null
                showTrackSheet = false
                interactionTick++
            },
            onSelectAudio = { track ->
                val params = exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .setOverrideForType(
                        TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex)
                    )
                    .build()
                exoPlayer.trackSelectionParameters = params
                showTrackSheet = false
                interactionTick++
            },
            onSelectSubtitle = { track ->
                val params = exoPlayer.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setOverrideForType(
                        TrackSelectionOverride(track.group.mediaTrackGroup, track.trackIndex)
                    )
                    .build()
                exoPlayer.trackSelectionParameters = params
                subtitlesDisabled = false
                showTrackSheet = false
                interactionTick++
            },
            onDisableSubtitles = {
                val params = exoPlayer.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .build()
                exoPlayer.trackSelectionParameters = params
                subtitlesDisabled = true
                showTrackSheet = false
                interactionTick++
            },
            onLoadExternalSubtitle = {
                externalSubtitleLauncher.launch(
                    arrayOf("text/*", "application/x-subrip", "application/octet-stream")
                )
            },
            onDismiss = {
                showTrackSheet = false
                interactionTick++
            }
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@OptIn(UnstableApi::class)
@Composable
private fun TrackSelectorSheet(
    videoQualityTracks: List<VideoQualityTrackItem>,
    autoQualitySelected: Boolean,
    manualQualityCapLabel: String?,
    audioTracks: List<MediaTrackItem>,
    subtitleTracks: List<MediaTrackItem>,
    subtitlesDisabled: Boolean,
    hasExternalSubtitle: Boolean,
    onSelectAutoQuality: () -> Unit,
    onSelectQualityPreset: (label: String, maxW: Int, maxH: Int) -> Unit,
    onSelectQuality: (VideoQualityTrackItem) -> Unit,
    onSelectAudio: (MediaTrackItem) -> Unit,
    onSelectSubtitle: (MediaTrackItem) -> Unit,
    onDisableSubtitles: () -> Unit,
    onLoadExternalSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = QuantumSurface,
        contentColor = QuantumTextPrimary,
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
                    text = "Quality, Audio & Subtitles",
                    style = MaterialTheme.typography.titleLarge,
                    color = QuantumTextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_close_dialog),
                        tint = QuantumTextSecondary
                    )
                }
            }

            // Video Quality Section (Auto Adaptive + Manual Cap Presets + Detected Stream Tracks)
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.HighQuality,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "VIDEO QUALITY",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.8.sp
                    ),
                    color = QuantumTextMuted
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TrackOptionRow(
                    label = "Auto (Adaptive)",
                    subtitle = "Picks highest smooth quality for your bandwidth",
                    selected = autoQualitySelected && manualQualityCapLabel == null,
                    onClick = onSelectAutoQuality
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    QUALITY_PRESET_CAPS.forEach { (presetLabel, dims) ->
                        val selected = manualQualityCapLabel == presetLabel
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) ElectricViolet.copy(alpha = 0.2f) else QuantumSurfaceElevated
                                )
                                .border(
                                    1.dp,
                                    if (selected) ElectricViolet else QuantumBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectQualityPreset(presetLabel, dims.first, dims.second) }
                                .padding(vertical = 10.dp)
                                .testTag("player_quality_preset_$presetLabel")
                        ) {
                            Text(
                                text = presetLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (selected) QuantumTextPrimary else QuantumTextSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
                if (videoQualityTracks.isNotEmpty()) {
                    videoQualityTracks.forEach { q ->
                        TrackOptionRow(
                            label = q.label,
                            subtitle = q.detail,
                            selected = !autoQualitySelected && manualQualityCapLabel == null && q.isSelected,
                            onClick = { onSelectQuality(q) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = QuantumBorder)

            Spacer(modifier = Modifier.height(14.dp))

            // Audio Tracks Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Audiotrack,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "AUDIO / VOICE TRACKS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.8.sp
                    ),
                    color = QuantumTextMuted
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (audioTracks.isEmpty()) {
                Text(
                    text = "Default audio stream active",
                    style = MaterialTheme.typography.bodyMedium,
                    color = QuantumTextSecondary,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    audioTracks.forEach { track ->
                        TrackOptionRow(
                            label = track.label,
                            subtitle = track.language,
                            selected = track.isSelected,
                            onClick = { onSelectAudio(track) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = QuantumBorder)
            Spacer(modifier = Modifier.height(16.dp))

            // Subtitles Section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Subtitles,
                    contentDescription = null,
                    tint = ElectricVioletSoft,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "SUBTITLES",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        letterSpacing = 0.8.sp
                    ),
                    color = QuantumTextMuted
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                TrackOptionRow(
                    label = "Off",
                    subtitle = "Hide subtitles",
                    selected = subtitlesDisabled || subtitleTracks.none { it.isSelected },
                    onClick = onDisableSubtitles
                )
                subtitleTracks.forEach { track ->
                    TrackOptionRow(
                        label = track.label,
                        subtitle = track.language,
                        selected = !subtitlesDisabled && track.isSelected,
                        onClick = { onSelectSubtitle(track) }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(QuantumSurfaceElevated)
                        .border(1.dp, QuantumBorderGlow, RoundedCornerShape(12.dp))
                        .clickable(onClick = onLoadExternalSubtitle)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("player_load_external_subtitle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = stringResource(R.string.cd_player_load_subtitle),
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasExternalSubtitle) "Replace .srt / .vtt Subtitle" else "Load .srt / .vtt File",
                            style = MaterialTheme.typography.titleSmall,
                            color = QuantumTextPrimary
                        )
                        Text(
                            text = "Attach subtitles from device storage",
                            style = MaterialTheme.typography.labelSmall,
                            color = QuantumTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ElectricViolet.copy(alpha = 0.14f) else QuantumSurfaceElevated)
            .border(
                1.dp,
                if (selected) ElectricViolet.copy(alpha = 0.45f) else QuantumBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) QuantumTextPrimary else QuantumTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = QuantumTextMuted
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = ElectricVioletSoft,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun extractVideoQualityTracks(tracks: Tracks): List<VideoQualityTrackItem> {
    val result = mutableListOf<VideoQualityTrackItem>()
    tracks.groups.forEach { group ->
        if (group.type == C.TRACK_TYPE_VIDEO) {
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val h = format.height
                val w = format.width
                if (h <= 0) continue
                val label = when {
                    h >= 2160 -> "2160p • 4K UHD"
                    h >= 1440 -> "1440p • QHD"
                    h >= 1080 -> "1080p • Full HD"
                    h >= 720 -> "720p • HD"
                    h >= 480 -> "480p • SD"
                    else -> "${h}p"
                }
                val bitrateMbps = if (format.bitrate > 0) {
                    String.format(Locale.US, " • %.1f Mbps", format.bitrate / 1_000_000f)
                } else {
                    ""
                }
                val detail = if (w > 0) "${w}x${h}$bitrateMbps" else bitrateMbps.removePrefix(" • ").ifBlank { null }
                result.add(
                    VideoQualityTrackItem(
                        group = group,
                        trackIndex = i,
                        label = label,
                        detail = detail,
                        height = h,
                        isSelected = group.isTrackSelected(i)
                    )
                )
            }
        }
    }
    return result
        .sortedByDescending { it.height }
        .distinctBy { it.height }
}

@OptIn(UnstableApi::class)
private fun extractTracks(
    tracks: Tracks,
    trackType: Int,
    fallbackPrefix: String
): List<MediaTrackItem> {
    val result = mutableListOf<MediaTrackItem>()
    var counter = 1
    tracks.groups.forEach { group ->
        if (group.type == trackType) {
            for (i in 0 until group.length) {
                val format = group.getTrackFormat(i)
                val lang = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val rawLabel = format.label?.takeIf { it.isNotBlank() }
                val displayName = rawLabel
                    ?: lang?.let { Locale(it).displayLanguage.replaceFirstChar { c -> c.uppercase(Locale.US) } }
                    ?: "$fallbackPrefix $counter"
                result.add(
                    MediaTrackItem(
                        group = group,
                        trackIndex = i,
                        label = displayName,
                        language = lang,
                        isSelected = group.isTrackSelected(i)
                    )
                )
                counter++
            }
        }
    }
    return result
}

private fun formatSpeedLabel(speed: Float): String {
    return if (speed == 1.0f) "1x"
    else if (speed == 2.0f) "2x"
    else "${speed}x"
}

private fun formatPlayerTime(positionMs: Long): String {
    val totalSeconds = (positionMs.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

@Composable
private fun LiveSpeedPill(
    bytesPerSec: Long,
    resolutionLabel: String?,
    bufferPercent: Int,
    isBuffering: Boolean
) {
    val speedMbPerSec = bytesPerSec / (1024f * 1024f)
    val speedColor = when {
        isBuffering || speedMbPerSec < 0.5f -> Color(0xFFFF5C8A)
        speedMbPerSec < 2.0f -> Color(0xFFFFB300)
        else -> Color(0xFF00E676)
    }
    val speedText = when {
        bytesPerSec >= 1024L * 1024L -> String.format(Locale.US, "%.2f MB/s", speedMbPerSec)
        bytesPerSec >= 1024L -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024f)
        else -> "0.0 MB/s"
    }
    val segments = buildList {
        add(speedText)
        if (!resolutionLabel.isNullOrBlank()) add(resolutionLabel)
        add("Buffer $bufferPercent%")
    }.joinToString(" • ")

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.62f))
            .border(1.dp, speedColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .testTag("player_live_speed_pill")
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(speedColor)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = segments,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            color = QuantumTextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(UnstableApi::class)
private fun describePlaybackError(error: PlaybackException): Pair<String, String> {
    val cause = error.cause
    if (cause is HttpDataSource.InvalidResponseCodeException) {
        val code = cause.responseCode
        val title = when (code) {
            401 -> "Authentication Required (HTTP 401)"
            403 -> "Stream Access Denied (HTTP 403)"
            404 -> "Stream Not Found (HTTP 404)"
            410 -> "Stream Link Expired (HTTP 410)"
            416 -> "Seek Range Error (HTTP 416)"
            in 500..599 -> "Server Error (HTTP $code)"
            else -> "HTTP Error $code"
        }
        val detail = when (code) {
            403 -> "The server blocked this request or the signed stream URL expired. Try refreshing or opening externally."
            404 -> "The video file is missing or moved on the host server."
            else -> "Remote server returned HTTP $code (${error.errorCodeName})."
        }
        return title to detail
    }
    if (cause is java.net.UnknownHostException ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    ) {
        return "No Network Connection" to "Unable to reach the stream server. Check Wi-Fi or mobile data and tap Retry."
    }
    if (cause is java.net.SocketTimeoutException ||
        error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
    ) {
        return "Connection Timed Out" to "The stream server took too long to respond. Tap Retry to reconnect."
    }
    return when (error.errorCode) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            "Unsupported Format" to "This link isn't a valid MP4/HLS/DASH video stream (${error.errorCodeName})."

        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
            "Video Codec Unsupported" to "Your device decoder cannot play this format. Try Open Externally (${error.errorCodeName})."

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            "Invalid Stream Response" to "The server rejected the stream request (${error.errorCodeName})."

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            "Stream File Not Found" to "The media path could not be opened (${error.errorCodeName})."

        else ->
            "Playback Failed" to (error.localizedMessage?.take(140) ?: error.errorCodeName)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
