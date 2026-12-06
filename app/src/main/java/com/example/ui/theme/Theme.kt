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

private val HorologyDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = Color(0xFF1A1403),
    primaryContainer = ChampagneGoldContainer,
    onPrimaryContainer = ChampagneGoldLight,
    secondary = SapphireBlue,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = SapphireContainer,
    onSecondaryContainer = Color(0xFFD6E4FF),
    tertiary = EmeraldOpportunity,
    onTertiary = Color(0xFF042411),
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFFA7F3D0),
    background = ObsidianBg,
    onBackground = IvoryText,
    surface = TitaniumSurface,
    onSurface = IvoryText,
    surfaceVariant = GunmetalContainer,
    onSurfaceVariant = SlateMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = TitaniumSurface,
    surfaceContainer = GunmetalContainer,
    surfaceContainerHigh = GunmetalHigh,
    surfaceContainerHighest = GunmetalHighest,
    outline = HairlineOutline,
    outlineVariant = Color(0xFF202937),
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val HorologyLightColorScheme = lightColorScheme(
    primary = AntiqueGold,
    onPrimary = Color.White,
    primaryContainer = AntiqueGoldContainer,
    onPrimaryContainer = Color(0xFF2B1F00),
    secondary = DeepHorologyNavy,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE4F5),
    onSecondaryContainer = DeepHorologyNavy,
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCFCE7),
    onTertiaryContainer = Color(0xFF052E16),
    background = AlabasterBg,
    onBackground = InkText,
    surface = IvorySurface,
    onSurface = InkText,
    surfaceVariant = WarmStoneContainer,
    onSurfaceVariant = GraphiteMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = AlabasterBg,
    surfaceContainer = WarmStoneContainer,
    surfaceContainerHigh = WarmStoneHigh,
    surfaceContainerHighest = Color(0xFFDAD2C2),
    outline = LightOutline,
    outlineVariant = Color(0xFFE7E1D3),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D)
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Composable
fun WatchDealScannerTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (useDark) HorologyDarkColorScheme else HorologyLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
