package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

enum class AppThemeMode {
    DARK,
    LIGHT,
    HIGH_CONTRAST
}

data class LogisticsPalette(
    val isDark: Boolean,
    val isHighContrast: Boolean,
    val glassSurface: Color,
    val glassBorder: Color,
    val amberAccent: Color,
    val onAmberAccent: Color,
    val doneTint: Color,
    val doneSurface: Color,
    val alertTint: Color,
    val alertSurface: Color,
    val cashTint: Color,
    val cashSurface: Color,
    val pfandTint: Color
)

val LocalLogisticsPalette = staticCompositionLocalOf {
    LogisticsPalette(
        isDark = true,
        isHighContrast = false,
        glassSurface = Color(0xCC231A15),
        glassBorder = Color(0x28FFFFFF),
        amberAccent = AmberGold,
        onAmberAccent = AmberDarkInk,
        doneTint = Color(0xFF4ADE80),
        doneSurface = Color(0xFF132A1C),
        alertTint = Color(0xFFF87171),
        alertSurface = Color(0xFF331517),
        cashTint = AmberGoldBright,
        cashSurface = Color(0xFF2D2111),
        pfandTint = Color(0xFF2DD4BF)
    )
}

private val SiphonDarkScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = AmberDarkInk,
    primaryContainer = Color(0xFF3A280A),
    onPrimaryContainer = AmberGoldBright,
    secondary = Color(0xFF60A5FA),
    onSecondary = Color(0xFF0A1F44),
    secondaryContainer = Color(0xFF172B4D),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = Color(0xFF2DD4BF),
    onTertiary = Color(0xFF042F2E),
    background = ObsidianBg,
    onBackground = Color(0xFFF8F5F0),
    surface = ObsidianSurface,
    onSurface = Color(0xFFF8F5F0),
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = Color(0xFFC8BFB4),
    outline = Color(0xFF4A414E),
    error = Color(0xFFF87171),
    onError = Color(0xFF3B0808)
)

private val SiphonLightScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = CobaltContainer,
    onPrimaryContainer = Color(0xFF0A2463),
    secondary = AmberGoldDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFECCE),
    onSecondaryContainer = AmberDarkInk,
    tertiary = TealPfand,
    onTertiary = Color.White,
    background = WarmIvoryBg,
    onBackground = WarmInk,
    surface = WarmIvorySurface,
    onSurface = WarmInk,
    surfaceVariant = WarmIvorySurfaceVariant,
    onSurfaceVariant = WarmInkMuted,
    outline = Color(0xFFCFC6B8),
    error = CrimsonAlert,
    onError = Color.White
)

private val HighContrastScheme = lightColorScheme(
    primary = Color(0xFF0036B1),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE7FF),
    onPrimaryContainer = Color.Black,
    secondary = Color(0xFFB45309),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFF3C4),
    onSecondaryContainer = Color.Black,
    tertiary = Color(0xFF005F5E),
    onTertiary = Color.White,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF1E293B),
    outline = Color.Black,
    error = Color(0xFFB91C1C),
    onError = Color.White
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun GetraenkeTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.DARK -> SiphonDarkScheme
        AppThemeMode.LIGHT -> SiphonLightScheme
        AppThemeMode.HIGH_CONTRAST -> HighContrastScheme
    }

    val palette = when (themeMode) {
        AppThemeMode.DARK -> LogisticsPalette(
            isDark = true,
            isHighContrast = false,
            glassSurface = Color(0xDC231A15),
            glassBorder = Color(0x2EFFFFFF),
            amberAccent = AmberGold,
            onAmberAccent = AmberDarkInk,
            doneTint = Color(0xFF4ADE80),
            doneSurface = Color(0xFF132A1C),
            alertTint = Color(0xFFF87171),
            alertSurface = Color(0xFF331517),
            cashTint = AmberGoldBright,
            cashSurface = Color(0xFF2D2111),
            pfandTint = Color(0xFF2DD4BF)
        )
        AppThemeMode.LIGHT -> LogisticsPalette(
            isDark = false,
            isHighContrast = false,
            glassSurface = Color(0xE8FFFFFF),
            glassBorder = Color(0x1F1C1610),
            amberAccent = AmberGold,
            onAmberAccent = AmberDarkInk,
            doneTint = EmeraldDone,
            doneSurface = Color(0xFFECFDF5),
            alertTint = CrimsonAlert,
            alertSurface = Color(0xFFFEF2F2),
            cashTint = OrangeCash,
            cashSurface = Color(0xFFFFF7ED),
            pfandTint = TealPfand
        )
        AppThemeMode.HIGH_CONTRAST -> LogisticsPalette(
            isDark = false,
            isHighContrast = true,
            glassSurface = Color.White,
            glassBorder = Color.Black,
            amberAccent = AmberGold,
            onAmberAccent = Color.Black,
            doneTint = Color(0xFF0F5132),
            doneSurface = Color(0xFFE6F7EC),
            alertTint = Color(0xFFB91C1C),
            alertSurface = Color(0xFFFEE2E2),
            cashTint = Color(0xFF9A3412),
            cashSurface = Color(0xFFFFEDD5),
            pfandTint = Color(0xFF0F766E)
        )
    }

    CompositionLocalProvider(LocalLogisticsPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
