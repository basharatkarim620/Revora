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
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = CardElevated,
    onPrimaryContainer = TextPrimary,
    secondary = ElectricCyan,
    onSecondary = VoidBlack,
    secondaryContainer = CardElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = ElectricCyan,
    onTertiary = VoidBlack,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = CardDark,
    onSurfaceVariant = TextSecondary,
    outline = OutlineBorder,
    outlineVariant = OutlineBorderLight
)

val RevoraLightColorScheme = lightColorScheme(
    primary = ElectricBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = LightTextPrimary,
    secondary = ElectricCyan,
    onSecondary = LightTextPrimary,
    secondaryContainer = LightSurface,
    onSecondaryContainer = LightTextPrimary,
    tertiary = ElectricCyan,
    onTertiary = LightTextPrimary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightCard,
    onSurfaceVariant = LightTextSecondary,
    outline = LightDivider,
    outlineVariant = LightDivider
)

data class AppSemanticColors(
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val primaryAction: Color,
    val secondaryAccent: Color = ElectricCyan,
    val isDark: Boolean
)

val LocalAppColors = compositionLocalOf {
    AppSemanticColors(
        background = VoidBlack,
        surface = SurfaceDark,
        card = CardDark,
        cardElevated = CardElevated,
        border = OutlineBorder,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        textTertiary = TextTertiary,
        primaryAction = ElectricBlue,
        secondaryAccent = ElectricCyan,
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
            background = VoidBlack,
            surface = SurfaceDark,
            card = CardDark,
            cardElevated = CardElevated,
            border = OutlineBorder,
            textPrimary = TextPrimary,
            textSecondary = TextSecondary,
            textTertiary = TextTertiary,
            primaryAction = ElectricBlue,
            secondaryAccent = ElectricCyan,
            isDark = true
        )
    } else {
        AppSemanticColors(
            background = LightBackground,
            surface = LightSurface,
            card = LightCard,
            cardElevated = LightCardElevated,
            border = LightDivider,
            textPrimary = LightTextPrimary,
            textSecondary = LightTextSecondary,
            textTertiary = LightTextTertiary,
            primaryAction = ElectricBlue,
            secondaryAccent = ElectricCyan,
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
