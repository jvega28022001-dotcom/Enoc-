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
    primary = GrayPrimary,
    onPrimary = CharcoalBg,
    primaryContainer = GrayContainer,
    onPrimaryContainer = SoftWhite,
    secondary = GraySecondary,
    onSecondary = CharcoalBg,
    secondaryContainer = CharcoalHighest,
    onSecondaryContainer = GrayPrimary,
    tertiary = EmeraldVerified,
    onTertiary = CharcoalBg,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = Color(0xFFB5E0CE),
    background = CharcoalBg,
    onBackground = SoftWhite,
    surface = CharcoalSurface,
    onSurface = SoftWhite,
    surfaceVariant = CharcoalContainer,
    onSurfaceVariant = GraySecondary,
    surfaceContainerLowest = CharcoalBg,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalContainer,
    surfaceContainerHigh = CharcoalHigh,
    surfaceContainerHighest = CharcoalHighest,
    outline = SlateBorder,
    outlineVariant = SlateBorderVariant,
    error = CrimsonError,
    onError = CharcoalBg,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFF2C2C2),
)

private val EnocLightColorScheme = lightColorScheme(
    primary = Color(0xFF3B3E47),
    onPrimary = Color(0xFFF5F6F8),
    primaryContainer = Color(0xFFDDE0E6),
    onPrimaryContainer = InkDark,
    secondary = InkMuted,
    onSecondary = Color(0xFFF5F6F8),
    secondaryContainer = MistHigh,
    onSecondaryContainer = InkDark,
    tertiary = Color(0xFF2D7A5E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD5EFE4),
    onTertiaryContainer = Color(0xFF0E3828),
    background = MistBg,
    onBackground = InkDark,
    surface = MistSurface,
    onSurface = InkDark,
    surfaceVariant = MistContainer,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = MistSurface,
    surfaceContainer = MistContainer,
    surfaceContainerHigh = MistHigh,
    surfaceContainerHighest = MistHighest,
    outline = MistOutline,
    outlineVariant = MistOutlineVariant,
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
