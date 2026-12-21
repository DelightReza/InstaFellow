package com.insta.fellow.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FollowerCheckerDarkColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = TextPrimary,
    primaryContainer = VioletContainer,
    onPrimaryContainer = VioletLight,
    secondary = VioletLight,
    onSecondary = BgCanvas,
    background = BgCanvas,
    onBackground = TextPrimary,
    surface = SurfaceCard,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHover,
    onSurfaceVariant = TextMuted,
    outline = BorderMuted,
    outlineVariant = BorderSubtle,
    error = ErrorRed,
    onError = BgCanvas,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
)

@Composable
fun FollowerCheckerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = FollowerCheckerDarkColorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
