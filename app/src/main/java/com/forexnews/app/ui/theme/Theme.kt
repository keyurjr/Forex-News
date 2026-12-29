package com.forexnews.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.forexnews.app.domain.Settings
import com.forexnews.app.domain.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4C9AFF),
    onPrimary = Color(0xFF06121F),
    primaryContainer = Color(0xFF13315C),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = Color(0xFF22C55E),
    onSecondary = Color(0xFF06121F),
    tertiary = Color(0xFFFF9800),
    onTertiary = Color(0xFF1A1200),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
    surfaceVariant = Color(0xFF1F2630),
    onSurfaceVariant = Color(0xFF9DA7B3),
    outline = Color(0xFF2D333B),
    error = Color(0xFFFF5252),
    onError = Color(0xFF2A0505),
    errorContainer = Color(0xFF3A1414),
    onErrorContainer = Color(0xFFFFDAD6)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B6EF3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E4FF),
    onPrimaryContainer = Color(0xFF0A2E6B),
    secondary = Color(0xFF15803D),
    onSecondary = Color(0xFFFFFFFF),
    tertiary = Color(0xFFB45309),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF6F8FA),
    onBackground = Color(0xFF1B2330),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1B2330),
    surfaceVariant = Color(0xFFE9EDF2),
    onSurfaceVariant = Color(0xFF5A6675),
    outline = Color(0xFFCBD2DA),
    error = Color(0xFFD32F2F),
    onError = Color(0xFFFFFFFF)
)

private val PureBlackColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF0B0B0B)
)

@Composable
fun ForexNewsTheme(
    settings: Settings,
    content: @Composable () -> Unit
) {
    val darkTheme = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = when {
        darkTheme && settings.pureBlack -> PureBlackColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colors,
        typography = Typography(),
        content = content
    )
}
