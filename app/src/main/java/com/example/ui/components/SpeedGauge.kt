package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.FormatUtils
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletSoft
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.QuantumBorder
import com.example.ui.theme.QuantumSurface
import com.example.ui.theme.QuantumTextMuted
import com.example.ui.theme.QuantumTextPrimary
import com.example.ui.theme.QuantumTextSecondary
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun QuantumSpeedGauge(
    totalSpeedBps: Long,
    wifiSpeedBps: Long,
    mobileSpeedBps: Long,
    peakSpeedBps: Long,
    activeThreads: Int,
    maxThreads: Int,
    isAggregating: Boolean,
    modifier: Modifier = Modifier
) {
    // Dynamically scale gauge ceiling so both moderate and ultra-fast speeds read clearly
    val dynamicMaxBps = when {
        peakSpeedBps > 80L * 1024 * 1024 -> 200L * 1024 * 1024
        peakSpeedBps > 40L * 1024 * 1024 -> 100L * 1024 * 1024
        peakSpeedBps > 15L * 1024 * 1024 -> 50L * 1024 * 1024
        else -> 25L * 1024 * 1024
    }.toFloat()

    val targetTotalFraction = (totalSpeedBps.toFloat() / dynamicMaxBps).coerceIn(0f, 1f)
    val targetWifiFraction = (wifiSpeedBps.toFloat() / dynamicMaxBps).coerceIn(0f, 1f)
    val targetMobileFraction = (mobileSpeedBps.toFloat() / dynamicMaxBps).coerceIn(0f, 1f)

    val animatedTotal by animateFloatAsState(
        targetValue = targetTotalFraction,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 220f),
        label = "total_speed_arc"
    )
    val animatedWifi by animateFloatAsState(
        targetValue = targetWifiFraction,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "wifi_speed_arc"
    )
    val animatedMobile by animateFloatAsState(
        targetValue = targetMobileFraction,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 240f),
        label = "mobile_speed_arc"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.14f,
        targetValue = if (totalSpeedBps > 0L) 0.42f else 0.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "gauge_glow"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        QuantumSurface.copy(alpha = 0.96f),
                        Color(0xFF0F141D).copy(alpha = 0.98f)
                    )
                )
            )
            .border(1.dp, QuantumBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top telemetry strip: status badge + peak readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (isAggregating) ElectricViolet.copy(alpha = 0.18f)
                            else Color(0xFF1D2535)
                        )
                        .border(
                            1.dp,
                            if (isAggregating) ElectricViolet.copy(alpha = 0.55f) else QuantumBorder,
                            RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isAggregating -> NeonEmerald
                                    totalSpeedBps > 0L -> NeonCyan
                                    else -> QuantumTextMuted
                                }
                            )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            isAggregating -> "DUAL-LINK ACTIVE"
                            activeThreads > 0 -> "UNCAPPED ENGINE"
                            else -> "ENGINE STANDBY"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = if (isAggregating) ElectricVioletSoft else QuantumTextSecondary
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if (peakSpeedBps > 0L) NeonCyan else QuantumTextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "PEAK ${FormatUtils.formatSpeedMBps(peakSpeedBps)} MB/s",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (peakSpeedBps > 0L) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = if (peakSpeedBps > 0L) NeonCyan else QuantumTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Radial Speed Gauge Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.74f)
                    .aspectRatio(1.14f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val canvasWidth = size.width
                    val canvasHeight = size.height
                    val diameter = minOf(canvasWidth, canvasHeight) * 0.90f
                    val center = Offset(canvasWidth / 2f, canvasHeight * 0.54f)
                    val radius = diameter / 2f
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(diameter, diameter)

                    val startAngle = 145f
                    val sweepTotal = 250f
                    val outerStroke = 14.dp.toPx()
                    val innerStroke = 5.dp.toPx()

                    // Ambient electric violet radial halo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ElectricViolet.copy(alpha = glowAlpha),
                                NeonCyan.copy(alpha = glowAlpha * 0.25f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius * 1.15f
                        ),
                        radius = radius * 1.15f,
                        center = center
                    )

                    // Outer dial ticks
                    val tickCount = 24
                    for (i in 0..tickCount) {
                        val frac = i.toFloat() / tickCount
                        val angleDeg = startAngle + frac * sweepTotal
                        val angleRad = Math.toRadians(angleDeg.toDouble())
                        val isMajor = i % 4 == 0
                        val innerR = radius + 12.dp.toPx()
                        val outerR = innerR + if (isMajor) 7.dp.toPx() else 3.5.dp.toPx()
                        val p1 = Offset(
                            center.x + (innerR * cos(angleRad)).toFloat(),
                            center.y + (innerR * sin(angleRad)).toFloat()
                        )
                        val p2 = Offset(
                            center.x + (outerR * cos(angleRad)).toFloat(),
                            center.y + (outerR * sin(angleRad)).toFloat()
                        )
                        val tickColor = if (frac <= animatedTotal && animatedTotal > 0.01f) {
                            ElectricVioletSoft.copy(alpha = 0.85f)
                        } else {
                            Color(0xFF28344B)
                        }
                        drawLine(
                            color = tickColor,
                            start = p1,
                            end = p2,
                            strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Outer combined speed track
                    drawArc(
                        color = Color(0xFF1E2636),
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                    )

                    // Outer combined speed active gradient arc
                    if (animatedTotal > 0.005f) {
                        // Subtle glow under arc
                        drawArc(
                            color = ElectricViolet.copy(alpha = 0.28f),
                            startAngle = startAngle,
                            sweepAngle = sweepTotal * animatedTotal,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = outerStroke + 10.dp.toPx(), cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(NeonCyan, ElectricViolet, NeonEmerald, NeonCyan),
                                center = center
                            ),
                            startAngle = startAngle,
                            sweepAngle = sweepTotal * animatedTotal,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = outerStroke, cap = StrokeCap.Round)
                        )
                    }

                    // Inner dual-interface arc (Wi-Fi cyan + Mobile emerald)
                    val innerInset = 18.dp.toPx()
                    val innerTopLeft = Offset(topLeft.x + innerInset, topLeft.y + innerInset)
                    val innerSize = Size(
                        (arcSize.width - innerInset * 2f).coerceAtLeast(10f),
                        (arcSize.height - innerInset * 2f).coerceAtLeast(10f)
                    )
                    drawArc(
                        color = Color(0xFF1A2231),
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                    )

                    if (animatedWifi > 0.004f) {
                        drawArc(
                            color = NeonCyan,
                            startAngle = startAngle,
                            sweepAngle = sweepTotal * animatedWifi,
                            useCenter = false,
                            topLeft = innerTopLeft,
                            size = innerSize,
                            style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                        )
                    }
                    if (animatedMobile > 0.004f) {
                        val mobileStart = startAngle + sweepTotal * animatedWifi
                        val mobileSweep = (sweepTotal * animatedMobile).coerceAtMost(
                            (startAngle + sweepTotal) - mobileStart
                        )
                        if (mobileSweep > 0.5f) {
                            drawArc(
                                color = NeonEmerald,
                                startAngle = mobileStart,
                                sweepAngle = mobileSweep,
                                useCenter = false,
                                topLeft = innerTopLeft,
                                size = innerSize,
                                style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                }

                // Center digital speed readout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 18.dp)
                ) {
                    Text(
                        text = FormatUtils.formatSpeedMBps(totalSpeedBps),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 46.sp,
                            lineHeight = 48.sp
                        ),
                        color = QuantumTextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = "MB / SEC",
                        style = MaterialTheme.typography.labelMedium.copy(
                            letterSpacing = 2.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ElectricVioletSoft
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "SCALE ${(dynamicMaxBps / (1024f * 1024f)).toInt()} MB/s • UNCAPPED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp
                        ),
                        color = QuantumTextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Active thread counter & channel legend row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1A2233))
                        .border(1.dp, QuantumBorder, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = if (activeThreads > 0) ElectricVioletSoft else QuantumTextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$activeThreads / $maxThreads",
                        style = MaterialTheme.typography.labelLarge,
                        color = QuantumTextPrimary
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "THREADS",
                        style = MaterialTheme.typography.labelSmall,
                        color = QuantumTextSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot(color = NeonCyan, label = "Wi-Fi")
                    LegendDot(color = NeonEmerald, label = "Mobile")
                    LegendDot(color = ElectricViolet, label = "Total")
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = QuantumTextSecondary
        )
    }
}
