package com.example.ui.stream

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest

object StreamColors {
    val Canvas = Color(0xFF0A0A0A)
    val Card = Color(0xFF141414)
    val Surface = Color(0xFF1F1F1F)
    val SecondaryButton = Color(0xFF262626)
    val HairlineBorder = Color(0x1FFFFFFF)
    val Crimson = Color(0xFFE50914)
    val CrimsonDark = Color(0xFFB20710)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA3A3A3)
    val TextMuted = Color(0xFF6E6E6E)
    val SpeedFast = Color(0xFF00E676)
    val SpeedMedium = Color(0xFFFFB300)
    val SpeedSlow = Color(0xFFFF5C8A)
}

@Composable
fun rememberStreamShimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "stream_shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_x"
    )
    return Brush.linearGradient(
        colors = listOf(
            Color(0xFF171717),
            Color(0xFF262626),
            Color(0xFF171717)
        ),
        start = Offset(translate - 300f, 0f),
        end = Offset(translate, 300f)
    )
}

@Composable
fun StreamPosterImage(
    url: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackTitle: String? = contentDescription,
    targetWidthPx: Int = 300,
    targetHeightPx: Int = 450
) {
    val shimmer = rememberStreamShimmerBrush()
    if (url.isBlank()) {
        PosterTitleFallback(
            title = fallbackTitle,
            modifier = modifier
        )
        return
    }
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(LocalContext.current)
            .data(url)
            .size(targetWidthPx, targetHeightPx)
            .allowRgb565(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(220)
            .build(),
        contentDescription = contentDescription,
        contentScale = contentScale,
        loading = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(shimmer)
            )
        },
        error = {
            PosterTitleFallback(
                title = fallbackTitle,
                modifier = Modifier.fillMaxSize()
            )
        },
        modifier = modifier.background(StreamColors.Surface)
    )
}

@Composable
private fun PosterTitleFallback(
    title: String?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF202026),
                        Color(0xFF141418),
                        Color(0xFF0E0E11)
                    )
                )
            )
            .padding(horizontal = 10.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = StreamColors.Crimson.copy(alpha = 0.65f),
                modifier = Modifier.size(24.dp)
            )
            if (!title.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp
                    ),
                    color = StreamColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
