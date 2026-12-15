package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

enum class ThemeMode {
    AUTO,
    DARK,
    LIGHT,
}

private val EnocDarkColorScheme = darkColorScheme(
    primary = AntiqueGold,
    onPrimary = ObsidianBg,
    primaryContainer = AntiqueGoldMuted,
    onPrimaryContainer = AntiqueGoldBright,
    secondary = AntiqueSilver,
    onSecondary = ObsidianBg,
    secondaryContainer = AntiqueSilverSurface,
    onSecondaryContainer = AntiqueSilverBright,
    tertiary = EmeraldVerified,
    onTertiary = ObsidianBg,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = Color(0xFFB5E8D3),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CrimsonError,
    onError = ObsidianBg,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFF6C4C4),
)

private val EnocLightColorScheme = lightColorScheme(
    primary = AntiqueGoldDeep,
    onPrimary = Color.White,
    primaryContainer = AntiqueGoldLight,
    onPrimaryContainer = Color(0xFF3E2D0F),
    secondary = AntiqueSilverDeep,
    onSecondary = Color.White,
    secondaryContainer = AntiqueSilverLight,
    onSecondaryContainer = Color(0xFF242934),
    tertiary = Color(0xFF2D7A5E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD5EFE4),
    onTertiaryContainer = Color(0xFF0E3828),
    background = ParchmentBg,
    onBackground = ParchmentOnSurface,
    surface = ParchmentSurface,
    onSurface = ParchmentOnSurface,
    surfaceVariant = ParchmentSurfaceContainer,
    onSurfaceVariant = ParchmentOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = ParchmentSurface,
    surfaceContainer = ParchmentSurfaceContainer,
    surfaceContainerHigh = ParchmentSurfaceHigh,
    surfaceContainerHighest = ParchmentSurfaceHighest,
    outline = ParchmentOutline,
    outlineVariant = ParchmentOutlineVariant,
    error = Color(0xFFB33A3A),
    onError = Color.White,
    errorContainer = Color(0xFFFADCDC),
    onErrorContainer = Color(0xFF471111),
)

val EnocShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun EnocTheme(
    themeMode: ThemeMode = ThemeMode.AUTO,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) EnocDarkColorScheme else EnocLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EnocTypography,
        shapes = EnocShapes,
        content = content,
    )
}
