package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.example.physics.WeatherMode

// Tactical Nautical HUD Tokens
val AbyssDeep = Color(0xFF041E3A)
val AbyssMidnight = Color(0xFF020B18)
val HudGlassSurface = Color(0xCC091522)
val HudGlassSurfaceElevated = Color(0xE60D1E31)
val HudGlassBorder = Color(0x407DD3FC)
val ElectricCyan = Color(0xFF38BDF8)
val AquaGlow = Color(0xFF22D3EE)
val SolarAmber = Color(0xFFFB923C)
val PlasmaGold = Color(0xFFFBBF24)
val CrimsonShell = Color(0xFFF87171)
val MistWhite = Color(0xFFF0F9FF)
val MistMuted = Color(0xFF94A3B8)

data class WeatherPalette(
    val skyTop: Color,
    val skyMid: Color,
    val skyHorizon: Color,
    val celestialCore: Color,
    val celestialGlow: Color,
    val cloudTint: Color,
    val distantSeaTop: Color,
    val distantSeaBottom: Color,
    val waterSurface: Color,
    val waterMid: Color,
    val waterDeep: Color,
    val waterAbyss: Color,
    val foamColor: Color,
    val specularCrest: Color,
    val sunRayColor: Color,
    val horizonMist: Color,
)

val SunnyPalette = WeatherPalette(
    skyTop = Color(0xFF0E6BA8),
    skyMid = Color(0xFF38BDF8),
    skyHorizon = Color(0xFFBAE6FD),
    celestialCore = Color(0xFFFFFBEB),
    celestialGlow = Color(0xFFFDE047),
    cloudTint = Color(0xE6FFFFFF),
    distantSeaTop = Color(0xFF0284C7),
    distantSeaBottom = Color(0xFF0369A1),
    waterSurface = Color(0xD922D3EE),
    waterMid = Color(0xE60284C7),
    waterDeep = Color(0xF5073B68),
    waterAbyss = Color(0xFF03172E),
    foamColor = Color(0xF2F8FAFC),
    specularCrest = Color(0xCCFFFFFF),
    sunRayColor = Color(0x38FEF08A),
    horizonMist = Color(0x4DE0F2FE),
)

val SunsetPalette = WeatherPalette(
    skyTop = Color(0xFF1E1035),
    skyMid = Color(0xFFBE3455),
    skyHorizon = Color(0xFFFDBA74),
    celestialCore = Color(0xFFFFEDD5),
    celestialGlow = Color(0xFFFB923C),
    cloudTint = Color(0xCCFDBA74),
    distantSeaTop = Color(0xFF4338CA),
    distantSeaBottom = Color(0xFF1E1B4B),
    waterSurface = Color(0xD90E7490),
    waterMid = Color(0xE61E3A5F),
    waterDeep = Color(0xF51E1B4B),
    waterAbyss = Color(0xFF070A19),
    foamColor = Color(0xEBFFEDD5),
    specularCrest = Color(0xD9FB923C),
    sunRayColor = Color(0x38FB923C),
    horizonMist = Color(0x4DFED7AA),
)

val StormPalette = WeatherPalette(
    skyTop = Color(0xFF020617),
    skyMid = Color(0xFF0F172A),
    skyHorizon = Color(0xFF334155),
    celestialCore = Color(0xFFCBD5E1),
    celestialGlow = Color(0xFF64748B),
    cloudTint = Color(0xD91E293B),
    distantSeaTop = Color(0xFF0F354C),
    distantSeaBottom = Color(0xFF082F49),
    waterSurface = Color(0xDE14B8A6),
    waterMid = Color(0xEA0C4A6E),
    waterDeep = Color(0xF706233B),
    waterAbyss = Color(0xFF020917),
    foamColor = Color(0xE6E2E8F0),
    specularCrest = Color(0x9994A3B8),
    sunRayColor = Color(0x1E7DD3FC),
    horizonMist = Color(0x40475569),
)

fun paletteForWeather(mode: WeatherMode): WeatherPalette = when (mode) {
    WeatherMode.SUNNY -> SunnyPalette
    WeatherMode.SUNSET -> SunsetPalette
    WeatherMode.STORM -> StormPalette
}

fun lerpWeatherPalette(a: WeatherPalette, b: WeatherPalette, t: Float): WeatherPalette {
    val clamped = t.coerceIn(0f, 1f)
    return WeatherPalette(
        skyTop = lerp(a.skyTop, b.skyTop, clamped),
        skyMid = lerp(a.skyMid, b.skyMid, clamped),
        skyHorizon = lerp(a.skyHorizon, b.skyHorizon, clamped),
        celestialCore = lerp(a.celestialCore, b.celestialCore, clamped),
        celestialGlow = lerp(a.celestialGlow, b.celestialGlow, clamped),
        cloudTint = lerp(a.cloudTint, b.cloudTint, clamped),
        distantSeaTop = lerp(a.distantSeaTop, b.distantSeaTop, clamped),
        distantSeaBottom = lerp(a.distantSeaBottom, b.distantSeaBottom, clamped),
        waterSurface = lerp(a.waterSurface, b.waterSurface, clamped),
        waterMid = lerp(a.waterMid, b.waterMid, clamped),
        waterDeep = lerp(a.waterDeep, b.waterDeep, clamped),
        waterAbyss = lerp(a.waterAbyss, b.waterAbyss, clamped),
        foamColor = lerp(a.foamColor, b.foamColor, clamped),
        specularCrest = lerp(a.specularCrest, b.specularCrest, clamped),
        sunRayColor = lerp(a.sunRayColor, b.sunRayColor, clamped),
        horizonMist = lerp(a.horizonMist, b.horizonMist, clamped),
    )
}
