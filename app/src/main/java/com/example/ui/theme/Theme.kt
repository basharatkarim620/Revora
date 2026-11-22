package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

val LocalThemeMode = compositionLocalOf { ThemeMode.SYSTEM }
val LocalIsDarkTheme = compositionLocalOf { true }

val RevoraDarkColorScheme = darkColorScheme(
    primary = RevoraBrandBlue,
    onPrimary = Color.White,
    primaryContainer = Revora2026DarkSurfaceElevated,
    onPrimaryContainer = Revora2026DarkTextPrimary,
    secondary = RevoraAccentCyan,
    onSecondary = Revora2026DarkBackground,
    secondaryContainer = Revora2026DarkSurfaceElevated,
    onSecondaryContainer = Revora2026DarkTextPrimary,
    tertiary = RevoraAccentCyan,
    onTertiary = Revora2026DarkBackground,
    background = Revora2026DarkBackground,
    onBackground = Revora2026DarkTextPrimary,
    surface = Revora2026DarkSurface,
    onSurface = Revora2026DarkTextPrimary,
    surfaceVariant = Revora2026DarkSurfaceElevated,
    onSurfaceVariant = Revora2026DarkTextSecondary,
    outline = Revora2026DarkDivider,
    outlineVariant = Revora2026DarkDivider
)

val RevoraLightColorScheme = lightColorScheme(
    primary = RevoraBrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Revora2026LightTextPrimary,
    secondary = RevoraBrandBlue,
    onSecondary = Color.White,
    secondaryContainer = Revora2026LightSurfaceElevated,
    onSecondaryContainer = Revora2026LightTextPrimary,
    tertiary = RevoraAccentCyan,
    onTertiary = Revora2026LightTextPrimary,
    background = Revora2026LightBackground,
    onBackground = Revora2026LightTextPrimary,
    surface = Revora2026LightSurface,
    onSurface = Revora2026LightTextPrimary,
    surfaceVariant = Revora2026LightSurfaceElevated,
    onSurfaceVariant = Revora2026LightTextSecondary,
    outline = Revora2026LightDivider,
    outlineVariant = Revora2026LightDivider
)

data class AppSemanticColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val divider: Color = border,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val placeholder: Color = Revora2026DarkTextTertiary,
    val primaryAction: Color,
    val buttonText: Color = Color.White,
    val secondaryAccent: Color = RevoraAccentCyan,
    val isDark: Boolean
) {
    val surfacePrimary: Color get() = surface
    val surfaceElevated: Color get() = cardElevated
    val backgroundPrimary: Color get() = background
    val borderSubtle: Color get() = border
    val cardSurface: Color get() = card
    val textOnAccent: Color get() = buttonText
    val error: Color get() = StatusError
    val warning: Color get() = StatusWarning
    val success: Color get() = StatusSuccess
}

val LocalAppColors = compositionLocalOf {
    AppSemanticColors(
        background = Revora2026DarkBackground,
        surface = Revora2026DarkSurface,
        card = Revora2026DarkSurface,
        cardElevated = Revora2026DarkSurfaceElevated,
        border = Revora2026DarkDivider,
        divider = Revora2026DarkDivider,
        textPrimary = Revora2026DarkTextPrimary,
        textSecondary = Revora2026DarkTextSecondary,
        textTertiary = Revora2026DarkTextTertiary,
        placeholder = Revora2026DarkTextTertiary,
        primaryAction = RevoraBrandBlue,
        buttonText = Color.White,
        secondaryAccent = RevoraAccentCyan,
        isDark = true
    )
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    val themeMode by ThemeManager.themeMode.collectAsState()
    val systemInDark = isSystemInDarkTheme()

    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemInDark
    }

    val colorScheme = if (isDark) RevoraDarkColorScheme else RevoraLightColorScheme

    val semanticColors = if (isDark) {
        AppSemanticColors(
            background = Revora2026DarkBackground,
            surface = Revora2026DarkSurface,
            card = Revora2026DarkSurface,
            cardElevated = Revora2026DarkSurfaceElevated,
            border = Revora2026DarkDivider,
            divider = Revora2026DarkDivider,
            textPrimary = Revora2026DarkTextPrimary,
            textSecondary = Revora2026DarkTextSecondary,
            textTertiary = Revora2026DarkTextTertiary,
            placeholder = Revora2026DarkTextTertiary,
            primaryAction = RevoraBrandBlue,
            buttonText = Color.White,
            secondaryAccent = RevoraAccentCyan,
            isDark = true
        )
    } else {
        AppSemanticColors(
            background = Revora2026LightBackground,
            surface = Revora2026LightSurface,
            card = Revora2026LightSurface,
            cardElevated = Revora2026LightSurfaceElevated,
            border = Revora2026LightDivider,
            divider = Revora2026LightDivider,
            textPrimary = Revora2026LightTextPrimary,
            textSecondary = Revora2026LightTextSecondary,
            textTertiary = Revora2026LightTextTertiary,
            placeholder = Revora2026LightTextTertiary,
            primaryAction = RevoraBrandBlue,
            buttonText = Color.White,
            secondaryAccent = RevoraBrandBlue,
            isDark = false
        )
    }

    CompositionLocalProvider(
        LocalThemeMode provides themeMode,
        LocalIsDarkTheme provides isDark,
        LocalAppColors provides semanticColors
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
