package com.example.physics

import androidx.annotation.StringRes
import com.example.R

enum class WeaponType(
    @StringRes val labelRes: Int,
    val craterRadius: Float,
    val craterDepth: Float,
    val shockwavePower: Float,
    val blastRadius: Float,
    val cameraShake: Float,
    val baseSpeed: Float,
    val gravityScale: Float,
    val projectileRadius: Float,
) {
    METEOR(
        labelRes = R.string.weapon_meteor,
        craterRadius = 115f,
        craterDepth = 175f,
        shockwavePower = 1.0f,
        blastRadius = 460f,
        cameraShake = 26f,
        baseSpeed = 980f,
        gravityScale = 0.55f,
        projectileRadius = 26f,
    ),
    METEOR_SHOWER(
        labelRes = R.string.weapon_shower,
        craterRadius = 56f,
        craterDepth = 85f,
        shockwavePower = 0.55f,
        blastRadius = 230f,
        cameraShake = 11f,
        baseSpeed = 900f,
        gravityScale = 0.5f,
        projectileRadius = 14f,
    ),
    NAVAL_SHELL(
        labelRes = R.string.weapon_shell,
        craterRadius = 62f,
        craterDepth = 105f,
        shockwavePower = 0.68f,
        blastRadius = 280f,
        cameraShake = 14f,
        baseSpeed = 1320f,
        gravityScale = 0.72f,
        projectileRadius = 11f,
    ),
    SIEGE_MORTAR(
        labelRes = R.string.weapon_mortar,
        craterRadius = 96f,
        craterDepth = 135f,
        shockwavePower = 0.92f,
        blastRadius = 390f,
        cameraShake = 22f,
        baseSpeed = 680f,
        gravityScale = 1.0f,
        projectileRadius = 16f,
    ),
    ORBITAL_ROD(
        labelRes = R.string.weapon_orbital,
        craterRadius = 74f,
        craterDepth = 220f,
        shockwavePower = 1.15f,
        blastRadius = 510f,
        cameraShake = 24f,
        baseSpeed = 2050f,
        gravityScale = 0.25f,
        projectileRadius = 10f,
    ),
}

enum class WeatherMode(
    @StringRes val labelRes: Int,
    val swellMultiplier: Float,
    val rainRate: Float,
    val windBias: Float,
) {
    SUNNY(
        labelRes = R.string.weather_sunny,
        swellMultiplier = 1.0f,
        rainRate = 0f,
        windBias = 14f,
    ),
    SUNSET(
        labelRes = R.string.weather_sunset,
        swellMultiplier = 0.85f,
        rainRate = 0f,
        windBias = 8f,
    ),
    STORM(
        labelRes = R.string.weather_storm,
        swellMultiplier = 2.15f,
        rainRate = 240f,
        windBias = -65f,
    ),
}

enum class InteractionMode {
    FIRE,
    PAN,
}

data class SandboxUiState(
    val selectedWeapon: WeaponType = WeaponType.METEOR,
    val weatherMode: WeatherMode = WeatherMode.SUNNY,
    val interactionMode: InteractionMode = InteractionMode.FIRE,
    val isSlowMotion: Boolean = false,
    val isHudVisible: Boolean = true,
    val showHint: Boolean = true,
    val cameraDistanceMeters: Int = 0,
    val peakWaveMeters: Float = 0f,
)
