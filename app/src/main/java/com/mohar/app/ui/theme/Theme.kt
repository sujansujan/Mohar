package com.mohar.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

@Immutable
data class MoharSemanticColors(
    val expense: Color,
    val expenseContainer: Color,
    val income: Color,
    val incomeContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val brass: Color,
    val dhakaIndigo: Color,
    val divider: Color,
    val textSecondary: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroBorder: Color,
    val heroText: Color,
    val heroTextMuted: Color,
    val chartPalette: List<Color>
)

private val LightSemanticColors = MoharSemanticColors(
    expense = MoharColors.SimrikCrimsonLight,
    expenseContainer = MoharColors.SimrikCrimsonContainerLight,
    income = MoharColors.PineMossLight,
    incomeContainer = MoharColors.PineMossContainerLight,
    transfer = MoharColors.PatanBrassLight,
    transferContainer = MoharColors.PatanBrassContainerLight,
    brass = MoharColors.PatanBrassLight,
    dhakaIndigo = MoharColors.DhakaIndigoLight,
    divider = MoharColors.LightDivider,
    textSecondary = MoharColors.LightTextSecondary,
    cardSurface = MoharColors.LightSurface,
    elevatedSurface = MoharColors.LightSurfaceElevated,
    heroStart = MoharColors.LightHeroStart,
    heroEnd = MoharColors.LightHeroEnd,
    heroBorder = MoharColors.LightHeroBorder,
    heroText = MoharColors.LightHeroText,
    heroTextMuted = MoharColors.LightHeroTextMuted,
    chartPalette = MoharColors.ChartPaletteLight
)

private val DarkSemanticColors = MoharSemanticColors(
    expense = MoharColors.SimrikCrimsonDark,
    expenseContainer = MoharColors.SimrikCrimsonContainerDark,
    income = MoharColors.PineMossDark,
    incomeContainer = MoharColors.PineMossContainerDark,
    transfer = MoharColors.PatanBrassDark,
    transferContainer = MoharColors.PatanBrassContainerDark,
    brass = MoharColors.PatanBrassDark,
    dhakaIndigo = MoharColors.DhakaIndigoDark,
    divider = MoharColors.DarkDivider,
    textSecondary = MoharColors.DarkTextSecondary,
    cardSurface = MoharColors.DarkSurface,
    elevatedSurface = MoharColors.DarkSurfaceElevated,
    heroStart = MoharColors.DarkHeroStart,
    heroEnd = MoharColors.DarkHeroEnd,
    heroBorder = MoharColors.DarkHeroBorder,
    heroText = MoharColors.DarkHeroText,
    heroTextMuted = MoharColors.DarkHeroTextMuted,
    chartPalette = MoharColors.ChartPaletteDark
)

val LocalMoharColors = staticCompositionLocalOf { LightSemanticColors }

private val LoktaLightColorScheme = lightColorScheme(
    primary = MoharColors.SimrikCrimsonLight,
    onPrimary = Color(0xFFFAF5EB),
    primaryContainer = MoharColors.SimrikCrimsonContainerLight,
    onPrimaryContainer = MoharColors.SimrikCrimsonLight,
    secondary = MoharColors.PatanBrassLight,
    onSecondary = Color(0xFFFAF5EB),
    secondaryContainer = MoharColors.PatanBrassContainerLight,
    onSecondaryContainer = Color(0xFF6B410B),
    tertiary = MoharColors.PineMossLight,
    onTertiary = Color(0xFFFAF5EB),
    tertiaryContainer = MoharColors.PineMossContainerLight,
    onTertiaryContainer = MoharColors.PineMossLight,
    background = MoharColors.LightBackground,
    onBackground = MoharColors.LightTextPrimary,
    surface = MoharColors.LightBackground,
    onSurface = MoharColors.LightTextPrimary,
    surfaceVariant = MoharColors.LightSurface,
    onSurfaceVariant = MoharColors.LightTextSecondary,
    surfaceContainerLowest = MoharColors.LightSurfaceElevated,
    surfaceContainerLow = MoharColors.LightBackground,
    surfaceContainer = MoharColors.LightSurface,
    surfaceContainerHigh = Color(0xFFE5D7BE),
    surfaceContainerHighest = MoharColors.LightDivider,
    outline = MoharColors.LightDivider,
    outlineVariant = MoharColors.LightDivider,
    error = MoharColors.SimrikCrimsonLight,
    onError = Color(0xFFFFFFFF)
)

private val PatanDarkColorScheme = darkColorScheme(
    primary = MoharColors.SimrikCrimsonDark,
    onPrimary = Color(0xFF1E0D0B),
    primaryContainer = MoharColors.SimrikCrimsonContainerDark,
    onPrimaryContainer = MoharColors.SimrikCrimsonDark,
    secondary = MoharColors.PatanBrassDark,
    onSecondary = Color(0xFF241706),
    secondaryContainer = MoharColors.PatanBrassContainerDark,
    onSecondaryContainer = MoharColors.PatanBrassDark,
    tertiary = MoharColors.PineMossDark,
    onTertiary = Color(0xFF0A2016),
    tertiaryContainer = MoharColors.PineMossContainerDark,
    onTertiaryContainer = MoharColors.PineMossDark,
    background = MoharColors.DarkBackground,
    onBackground = MoharColors.DarkTextPrimary,
    surface = MoharColors.DarkBackground,
    onSurface = MoharColors.DarkTextPrimary,
    surfaceVariant = MoharColors.DarkSurface,
    onSurfaceVariant = MoharColors.DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF0F0D0B),
    surfaceContainerLow = MoharColors.DarkBackground,
    surfaceContainer = MoharColors.DarkSurface,
    surfaceContainerHigh = MoharColors.DarkSurfaceElevated,
    surfaceContainerHighest = MoharColors.DarkDivider,
    outline = MoharColors.DarkDivider,
    outlineVariant = MoharColors.DarkDivider,
    error = MoharColors.SimrikCrimsonDark,
    onError = Color(0xFF1E0D0B)
)

enum class ThemePreference { SYSTEM, LIGHT, DARK }

object MoharTheme {
    val colors: MoharSemanticColors
        @Composable get() = LocalMoharColors.current
}

@Composable
fun MoharTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val colorScheme = if (darkTheme) PatanDarkColorScheme else LoktaLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    CompositionLocalProvider(LocalMoharColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MoharTypography,
            content = content
        )
    }
}
