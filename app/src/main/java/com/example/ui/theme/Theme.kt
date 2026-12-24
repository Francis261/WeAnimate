package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WeAnimateDarkScheme = darkColorScheme(
    primary = BrandPink,
    onPrimary = TextPrimary,
    primaryContainer = BrandPinkContainer,
    onPrimaryContainer = BrandPinkSoft,
    secondary = OnionPrevBlue,
    onSecondary = StudioBlack,
    secondaryContainer = StudioSurfaceHighest,
    onSecondaryContainer = TextPrimary,
    tertiary = OnionNextGreen,
    onTertiary = StudioBlack,
    background = StudioBlack,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = StudioBlack,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceHigh,
    surfaceContainerHigh = StudioSurfaceHighest,
    surfaceContainerHighest = StudioOutline,
    outline = StudioOutline,
    outlineVariant = StudioOutlineSubtle,
    error = StudioError,
    onError = TextPrimary,
)

val WeAnimateShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun WeAnimateTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WeAnimateDarkScheme,
        typography = Typography,
        shapes = WeAnimateShapes,
        content = content,
    )
}
