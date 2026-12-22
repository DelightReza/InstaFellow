package com.insta.fellow.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val FallbackDarkColorScheme = darkColorScheme(
    primary = Md3DarkPrimary,
    onPrimary = Md3DarkOnPrimary,
    primaryContainer = Md3DarkPrimaryContainer,
    onPrimaryContainer = Md3DarkOnPrimaryContainer,
    secondary = Md3DarkSecondary,
    onSecondary = Md3DarkOnSecondary,
    secondaryContainer = Md3DarkSecondaryContainer,
    onSecondaryContainer = Md3DarkOnSecondaryContainer,
    tertiary = Md3DarkTertiary,
    onTertiary = Md3DarkOnTertiary,
    tertiaryContainer = Md3DarkTertiaryContainer,
    onTertiaryContainer = Md3DarkOnTertiaryContainer,
    background = Md3DarkBackground,
    onBackground = Md3DarkOnBackground,
    surface = Md3DarkSurface,
    onSurface = Md3DarkOnSurface,
    surfaceVariant = Md3DarkSurfaceVariant,
    onSurfaceVariant = Md3DarkOnSurfaceVariant,
    outline = Md3DarkOutline,
    outlineVariant = Md3DarkOutlineVariant,
    error = Md3DarkError,
    onError = Md3DarkOnError,
    errorContainer = Md3DarkErrorContainer,
    onErrorContainer = Md3DarkOnErrorContainer,
    surfaceContainerLowest = Md3DarkSurfaceContainerLowest,
    surfaceContainerLow = Md3DarkSurfaceContainerLow,
    surfaceContainer = Md3DarkSurfaceContainer,
    surfaceContainerHigh = Md3DarkSurfaceContainerHigh,
    surfaceContainerHighest = Md3DarkSurfaceContainerHighest,
)

private val FallbackLightColorScheme = lightColorScheme(
    primary = Md3LightPrimary,
    onPrimary = Md3LightOnPrimary,
    primaryContainer = Md3LightPrimaryContainer,
    onPrimaryContainer = Md3LightOnPrimaryContainer,
    secondary = Md3LightSecondary,
    onSecondary = Md3LightOnSecondary,
    secondaryContainer = Md3LightSecondaryContainer,
    onSecondaryContainer = Md3LightOnSecondaryContainer,
    tertiary = Md3LightTertiary,
    onTertiary = Md3LightOnTertiary,
    tertiaryContainer = Md3LightTertiaryContainer,
    onTertiaryContainer = Md3LightOnTertiaryContainer,
    background = Md3LightBackground,
    onBackground = Md3LightOnBackground,
    surface = Md3LightSurface,
    onSurface = Md3LightOnSurface,
    surfaceVariant = Md3LightSurfaceVariant,
    onSurfaceVariant = Md3LightOnSurfaceVariant,
    outline = Md3LightOutline,
    outlineVariant = Md3LightOutlineVariant,
    error = Md3LightError,
    onError = Md3LightOnError,
    errorContainer = Md3LightErrorContainer,
    onErrorContainer = Md3LightOnErrorContainer,
    surfaceContainerLowest = Md3LightSurfaceContainerLowest,
    surfaceContainerLow = Md3LightSurfaceContainerLow,
    surfaceContainer = Md3LightSurfaceContainer,
    surfaceContainerHigh = Md3LightSurfaceContainerHigh,
    surfaceContainerHighest = Md3LightSurfaceContainerHighest,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FollowerCheckerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColorScheme
        else -> FallbackLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
