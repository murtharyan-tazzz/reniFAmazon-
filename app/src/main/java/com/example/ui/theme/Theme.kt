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

private val MuseCartLightColors = lightColorScheme(
    primary = ObsidianInk,
    onPrimary = PureWhite,
    primaryContainer = MuseIndigoSoft,
    onPrimaryContainer = MuseIndigoDeep,
    secondary = MuseIndigo,
    onSecondary = PureWhite,
    secondaryContainer = MuseIndigoSoft,
    onSecondaryContainer = MuseIndigoDeep,
    tertiary = CommerceAmber,
    onTertiary = PureWhite,
    tertiaryContainer = CommerceAmberSoft,
    onTertiaryContainer = CommerceAmberDeep,
    background = PorcelainBg,
    onBackground = ObsidianInk,
    surface = PureWhite,
    onSurface = ObsidianInk,
    surfaceVariant = StoneSurface,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFFAF9F6),
    surfaceContainer = StoneSurface,
    surfaceContainerHigh = StoneSurfaceHigh,
    surfaceContainerHighest = Color(0xFFDDD8CE),
    outline = StoneOutline,
    outlineVariant = StoneOutlineSubtle,
    error = SignalRose,
    onError = PureWhite,
    errorContainer = SignalRoseSoft,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val MuseCartDarkColors = darkColorScheme(
    primary = NightTextPrimary,
    onPrimary = NightInkBg,
    primaryContainer = MuseIrisContainer,
    onPrimaryContainer = MuseIrisLight,
    secondary = MuseIrisLight,
    onSecondary = Color(0xFF1E1B4B),
    secondaryContainer = MuseIrisContainer,
    onSecondaryContainer = Color(0xFFC7D2FE),
    tertiary = AmberGoldLight,
    onTertiary = Color(0xFF451A03),
    tertiaryContainer = AmberGoldContainer,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = NightInkBg,
    onBackground = NightTextPrimary,
    surface = NightSurface,
    onSurface = NightTextPrimary,
    surfaceVariant = NightSurfaceVariant,
    onSurfaceVariant = NightTextMuted,
    surfaceContainerLowest = Color(0xFF070A10),
    surfaceContainerLow = Color(0xFF101520),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceVariant,
    surfaceContainerHighest = NightSurfaceHigh,
    outline = NightOutline,
    outlineVariant = Color(0xFF232D3F),
    error = RoseDark,
    onError = Color(0xFF450A0A),
    errorContainer = RoseDarkContainer,
    onErrorContainer = Color(0xFFFECACA)
)

val MuseCartShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MuseCartTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MuseCartDarkColors else MuseCartLightColors

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MuseCartShapes,
        content = content
    )
}
