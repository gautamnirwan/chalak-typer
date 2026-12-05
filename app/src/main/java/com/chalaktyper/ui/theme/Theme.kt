package com.chalaktyper.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.chalaktyper.data.AppearanceMode

@Immutable
data class ChalakExtendedColors(
    val isDark: Boolean,
    val success: Color,
    val warning: Color,
    val glassHighlight: Color,
    val surfaceLowest: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val outlineMuted: Color
)

val LocalExtendedColors = staticCompositionLocalOf {
    ChalakExtendedColors(
        isDark = true,
        success = DarkSuccess,
        warning = DarkWarning,
        glassHighlight = Color.White.copy(alpha = 0.12f),
        surfaceLowest = DarkSurfaceLowest,
        surfaceLow = DarkSurfaceLow,
        surfaceContainer = DarkSurfaceContainer,
        surfaceHigh = DarkSurfaceHigh,
        surfaceHighest = DarkSurfaceHighest,
        outlineMuted = DarkOutline
    )
}

private val KeyFlowDarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkBackground,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceLow,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutlineVariant,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer
)

private val KeyFlowLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightBackground,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurfaceLowest,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = LightSurfaceContainer,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutlineVariant,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightOnErrorContainer
)

@Composable
fun ChalakTyperTheme(
    appearanceMode: AppearanceMode = AppearanceMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (appearanceMode) {
        AppearanceMode.DARK -> true
        AppearanceMode.LIGHT -> false
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (isDark) KeyFlowDarkColorScheme else KeyFlowLightColorScheme
    val extended = if (isDark) {
        ChalakExtendedColors(
            isDark = true,
            success = DarkSuccess,
            warning = DarkWarning,
            glassHighlight = Color.White.copy(alpha = 0.12f),
            surfaceLowest = DarkSurfaceLowest,
            surfaceLow = DarkSurfaceLow,
            surfaceContainer = DarkSurfaceContainer,
            surfaceHigh = DarkSurfaceHigh,
            surfaceHighest = DarkSurfaceHighest,
            outlineMuted = DarkOutline
        )
    } else {
        ChalakExtendedColors(
            isDark = false,
            success = LightSuccess,
            warning = LightWarning,
            glassHighlight = Color.White.copy(alpha = 0.85f),
            surfaceLowest = LightSurfaceLowest,
            surfaceLow = LightSurfaceLow,
            surfaceContainer = LightSurfaceContainer,
            surfaceHigh = LightSurfaceHigh,
            surfaceHighest = LightSurfaceHighest,
            outlineMuted = LightOutline
        )
    }

    CompositionLocalProvider(
        LocalExtendedColors provides extended,
        LocalContentColor provides colorScheme.onBackground
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
