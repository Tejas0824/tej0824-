package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DetectiveDarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = NavyAbyss,
    primaryContainer = CyanContainer,
    onPrimaryContainer = OnCyanContainer,
    secondary = IndigoSoft,
    onSecondary = NavyAbyss,
    secondaryContainer = IndigoContainer,
    onSecondaryContainer = OnIndigoContainer,
    tertiary = EmeraldBright,
    onTertiary = NavyAbyss,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = OnEmeraldContainer,
    error = CoralLost,
    onError = NavyAbyss,
    errorContainer = CoralContainer,
    onErrorContainer = OnCoralContainer,
    background = NavyAbyss,
    onBackground = SlateWhite,
    surface = NavyMidnight,
    onSurface = SlateWhite,
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = NavyAbyss,
    surfaceContainerLow = NavyMidnight,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceVariant,
    surfaceContainerHighest = NavySurfaceElevated,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle
)

private val DetectiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun LostFoundDetectiveTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = DetectiveDarkColorScheme,
        typography = DetectiveTypography,
        shapes = DetectiveShapes,
        content = content
    )
}
