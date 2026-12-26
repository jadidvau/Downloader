package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorBorderContainer = androidx.compose.ui.graphics.Color(0xFF20293B)

private val QuantumDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = QuantumTextPrimary,
    primaryContainer = ElectricVioletDim,
    onPrimaryContainer = ElectricVioletSoft,
    secondary = NeonCyan,
    onSecondary = QuantumObsidianDeep,
    secondaryContainer = NeonCyanDim,
    onSecondaryContainer = NeonCyan,
    tertiary = NeonEmerald,
    onTertiary = QuantumObsidianDeep,
    tertiaryContainer = NeonEmeraldDim,
    onTertiaryContainer = NeonEmerald,
    background = QuantumObsidian,
    onBackground = QuantumTextPrimary,
    surface = QuantumSurface,
    onSurface = QuantumTextPrimary,
    surfaceVariant = QuantumSurfaceElevated,
    onSurfaceVariant = QuantumTextSecondary,
    surfaceContainerLowest = QuantumObsidianDeep,
    surfaceContainerLow = QuantumObsidian,
    surfaceContainer = QuantumSurface,
    surfaceContainerHigh = QuantumSurfaceElevated,
    surfaceContainerHighest = ColorBorderContainer,
    outline = QuantumBorder,
    outlineVariant = QuantumBorderGlow,
    error = QuantumCoral,
    onError = QuantumObsidianDeep,
    errorContainer = QuantumCoralDim,
    onErrorContainer = QuantumCoral
)

val QuantumShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun QuantumTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = QuantumDarkColorScheme,
        typography = QuantumTypography,
        shapes = QuantumShapes,
        content = content
    )
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    QuantumTheme(content = content)
}
