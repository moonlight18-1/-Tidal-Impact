package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NauticalDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = AbyssMidnight,
    secondary = SolarAmber,
    onSecondary = AbyssMidnight,
    tertiary = AquaGlow,
    background = AbyssDeep,
    onBackground = MistWhite,
    surface = HudGlassSurface,
    onSurface = MistWhite,
    surfaceVariant = HudGlassSurfaceElevated,
    onSurfaceVariant = MistMuted,
    outline = HudGlassBorder,
)

@Composable
fun TidalImpactTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NauticalDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
