package com.sujalwagholikar.ferrous.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val FerrousDarkColorScheme = darkColorScheme(
    primary = AccentOrange,
    onPrimary = DarkBackground,
    secondary = AccentOrangeMuted,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkOnSurfaceMuted,
    outline = DarkOutline,
    error = ErrorRed,
)

private val FerrousLightColorScheme = lightColorScheme(
    primary = AccentOrange,
    onPrimary = LightSurface,
    secondary = AccentOrangeMuted,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightOnSurfaceMuted,
    outline = LightOutline,
    error = ErrorRed,
)

/**
 * [themeMode] comes from the Settings > Appearance preference (DataStore),
 * NOT read directly from system dark mode here — the product requirement
 * is a user-togglable light/dark switch inside the app, with "Follow
 * system" as one of the three options. See SettingsViewModel.
 */
enum class FerrousThemeMode { LIGHT, DARK, SYSTEM }

@Composable
fun FerrousTheme(
    themeMode: FerrousThemeMode = FerrousThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDarkTheme = when (themeMode) {
        FerrousThemeMode.LIGHT -> false
        FerrousThemeMode.DARK -> true
        FerrousThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) FerrousDarkColorScheme else FerrousLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = FerrousTypography,
        content = content,
    )
}
