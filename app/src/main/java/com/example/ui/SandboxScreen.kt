package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Water
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.physics.InteractionMode
import com.example.physics.OceanPhysicsEngine
import com.example.physics.SandboxUiState
import com.example.physics.WeaponType
import com.example.physics.WeatherMode
import com.example.ui.theme.AquaGlow
import com.example.ui.theme.CrimsonShell
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HudGlassBorder
import com.example.ui.theme.HudGlassSurface
import com.example.ui.theme.HudGlassSurfaceElevated
import com.example.ui.theme.MistMuted
import com.example.ui.theme.MistWhite
import com.example.ui.theme.PlasmaGold
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SunnyPalette
import com.example.ui.theme.lerpWeatherPalette
import com.example.ui.theme.paletteForWeather
import kotlinx.coroutines.delay

@Composable
fun SandboxScreen(
    viewModel: OceanSandboxViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scenePainter = remember { OceanScenePainter() }
    var canvasSize by remember { mutableStateOf(IntSize(1600, 900)) }

    // Smooth weather palette cross-fade
    var fromPalette by remember { mutableStateOf(SunnyPalette) }
    var toPalette by remember { mutableStateOf(SunnyPalette) }
    val transitionProgress = remember { Animatable(1f) }
    LaunchedEffect(uiState.weatherMode) {
        val currentRendered = lerpWeatherPalette(fromPalette, toPalette, transitionProgress.value)
        fromPalette = currentRendered
        toPalette = paletteForWeather(uiState.weatherMode)
        transitionProgress.snapTo(0f)
        transitionProgress.animateTo(1f, animationSpec = tween(durationMillis = 700))
    }

    // Auto-dismiss onboarding hint after a brief delay
    LaunchedEffect(uiState.showHint) {
        if (uiState.showHint) {
            delay(4800L)
            viewModel.dismissHint()
        }
    }

    // 60fps simulation frame loop
    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val dt = (frameNanos - lastNanos) / 1_000_000_000f
                    viewModel.stepSimulation(dt)
                }
                lastNanos = frameNanos
            }
        }
    }

    val currentMode by rememberUpdatedState(uiState.interactionMode)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Full-bleed Ocean Canvas
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("ocean_canvas")
                .onSizeChanged { newSize ->
                    canvasSize = newSize
                    if (newSize.height > 0) {
                        val scale = newSize.height.toFloat() / OceanPhysicsEngine.WORLD_HEIGHT
                        viewModel.updateViewportWorldWidth(newSize.width.toFloat() / scale)
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val scale = heightPx / OceanPhysicsEngine.WORLD_HEIGHT

                        var wasMultiTouch = false
                        var aimingActive = false

                        if (currentMode == InteractionMode.FIRE) {
                            val wx = viewModel.engine.cameraX + firstDown.position.x / scale
                            val wy = firstDown.position.y / scale
                            viewModel.startAim(wx, wy)
                            aimingActive = true
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                if (aimingActive && !wasMultiTouch) {
                                    viewModel.releaseAim()
                                } else {
                                    viewModel.cancelAim()
                                }
                                break
                            }

                            if (pressed.size >= 2) {
                                if (!wasMultiTouch) {
                                    wasMultiTouch = true
                                    aimingActive = false
                                    viewModel.cancelAim()
                                }
                                var sumDx = 0f
                                for (c in pressed) {
                                    sumDx += c.positionChange().x
                                    c.consume()
                                }
                                val avgDx = sumDx / pressed.size
                                viewModel.panCamera(-avgDx / scale)
                            } else if (!wasMultiTouch) {
                                val single = pressed[0]
                                if (currentMode == InteractionMode.PAN) {
                                    val dx = single.positionChange().x
                                    single.consume()
                                    viewModel.panCamera(-dx / scale)
                                } else if (aimingActive) {
                                    val wx = viewModel.engine.cameraX + single.position.x / scale
                                    val wy = single.position.y / scale
                                    single.consume()
                                    viewModel.updateAim(wx, wy)
                                }
                            }
                        }
                    }
                },
        ) {
            // Read frameTick so Compose redraws on every simulation step
            val tick = viewModel.frameTick
            if (tick >= 0L) {
                val activePalette = lerpWeatherPalette(fromPalette, toPalette, transitionProgress.value)
                scenePainter.drawScene(
                    scope = this,
                    engine = viewModel.engine,
                    palette = activePalette,
                    weatherMode = uiState.weatherMode,
                    aimState = viewModel.aimState,
                )
            }
        }

        // Safe-area HUD container
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            // Top Tactical Telemetry & Weather Bar
            AnimatedVisibility(
                visible = uiState.isHudVisible,
                enter = fadeIn(tween(200)) + slideInVertically { -it / 2 },
                exit = fadeOut(tween(200)) + slideOutVertically { -it / 2 },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                TopHudBar(
                    uiState = uiState,
                    onToggleMode = viewModel::toggleInteractionMode,
                    onSelectWeather = viewModel::selectWeather,
                    onToggleSlowMo = viewModel::toggleSlowMotion,
                    onCalmSea = viewModel::calmSea,
                    onHideHud = viewModel::toggleHudVisibility,
                )
            }

            // Floating Restore HUD button when in Cinema View
            AnimatedVisibility(
                visible = !uiState.isHudVisible,
                enter = fadeIn(tween(220)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Surface(
                    shape = CircleShape,
                    color = HudGlassSurface,
                    border = BorderStroke(1.dp, HudGlassBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("show_hud_button")
                        .clip(CircleShape)
                        .clickable { viewModel.toggleHudVisibility() },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = stringResource(R.string.action_show_hud),
                            tint = ElectricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_show_hud),
                            style = MaterialTheme.typography.labelMedium,
                            color = MistWhite,
                        )
                    }
                }
            }

            // Bottom Weapon Dock + Hint
            AnimatedVisibility(
                visible = uiState.isHudVisible,
                enter = fadeIn(tween(200)) + slideInVertically { it / 2 },
                exit = fadeOut(tween(200)) + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AnimatedVisibility(
                        visible = uiState.showHint,
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = HudGlassSurface,
                            border = BorderStroke(1.dp, HudGlassBorder),
                            modifier = Modifier.padding(bottom = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.hint_controls),
                                style = MaterialTheme.typography.labelSmall,
                                color = MistWhite,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }

                    WeaponDock(
                        selectedWeapon = uiState.selectedWeapon,
                        interactionMode = uiState.interactionMode,
                        onSelectWeapon = viewModel::selectWeapon,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopHudBar(
    uiState: SandboxUiState,
    onToggleMode: () -> Unit,
    onSelectWeather: (WeatherMode) -> Unit,
    onToggleSlowMo: () -> Unit,
    onCalmSea: () -> Unit,
    onHideHud: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Mode Toggle + Live Ocean Telemetry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = HudGlassSurface,
            border = BorderStroke(1.dp, HudGlassBorder),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                val isPan = uiState.interactionMode == InteractionMode.PAN
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isPan) ElectricCyan.copy(alpha = 0.22f) else SolarAmber.copy(alpha = 0.20f),
                    border = BorderStroke(
                        1.dp,
                        if (isPan) ElectricCyan else SolarAmber.copy(alpha = 0.8f),
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("mode_toggle_button")
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onToggleMode() },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = if (isPan) Icons.Rounded.OpenWith else Icons.Rounded.CenterFocusStrong,
                            contentDescription = stringResource(if (isPan) R.string.mode_pan else R.string.mode_fire),
                            tint = if (isPan) ElectricCyan else SolarAmber,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(if (isPan) R.string.mode_pan else R.string.mode_fire),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MistWhite,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = stringResource(R.string.telemetry_distance, uiState.cameraDistanceMeters),
                    style = MaterialTheme.typography.labelMedium,
                    color = MistMuted,
                )
                Text(
                    text = "  •  ",
                    style = MaterialTheme.typography.labelMedium,
                    color = HudGlassBorder,
                )
                Text(
                    text = stringResource(R.string.telemetry_wave_peak, uiState.peakWaveMeters),
                    style = MaterialTheme.typography.labelMedium,
                    color = AquaGlow,
                    modifier = Modifier.padding(end = 10.dp),
                )
            }
        }

        // Right: Weather Switcher + SlowMo + Calm Sea + Hide HUD
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = HudGlassSurface,
                border = BorderStroke(1.dp, HudGlassBorder),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(4.dp),
                ) {
                    WeatherMode.entries.forEach { mode ->
                        val selected = uiState.weatherMode == mode
                        val icon = when (mode) {
                            WeatherMode.SUNNY -> Icons.Rounded.WbSunny
                            WeatherMode.SUNSET -> Icons.Rounded.WbTwilight
                            WeatherMode.STORM -> Icons.Rounded.Thunderstorm
                        }
                        val tint = when (mode) {
                            WeatherMode.SUNNY -> PlasmaGold
                            WeatherMode.SUNSET -> SolarAmber
                            WeatherMode.STORM -> ElectricCyan
                        }
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) tint.copy(alpha = 0.22f) else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, tint.copy(alpha = 0.85f)) else null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("weather_${mode.name.lowercase()}")
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelectWeather(mode) },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = stringResource(mode.labelRes),
                                    tint = if (selected) tint else MistMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = stringResource(mode.labelRes),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MistWhite else MistMuted,
                                )
                            }
                        }
                    }
                }
            }

            // Slow-Motion Button
            HudActionPill(
                label = stringResource(R.string.action_slow_mo),
                icon = Icons.Rounded.SlowMotionVideo,
                active = uiState.isSlowMotion,
                accentColor = ElectricCyan,
                testTag = "slow_mo_button",
                onClick = onToggleSlowMo,
            )

            // Calm Sea Reset Button
            HudActionPill(
                label = stringResource(R.string.action_calm_sea),
                icon = Icons.Rounded.Water,
                active = false,
                accentColor = AquaGlow,
                testTag = "calm_sea_button",
                onClick = onCalmSea,
            )

            // Hide HUD Cinema Button
            Surface(
                shape = CircleShape,
                color = HudGlassSurface,
                border = BorderStroke(1.dp, HudGlassBorder),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("hide_hud_button")
                    .clip(CircleShape)
                    .clickable { onHideHud() },
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = stringResource(R.string.action_hide_hud),
                        tint = MistMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HudActionPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = if (active) accentColor.copy(alpha = 0.24f) else HudGlassSurface,
        border = BorderStroke(1.dp, if (active) accentColor else HudGlassBorder),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clip(RoundedCornerShape(22.dp))
            .clickable { onClick() },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accentColor else MistMuted,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (active) MistWhite else MistMuted,
            )
        }
    }
}

@Composable
private fun WeaponDock(
    selectedWeapon: WeaponType,
    interactionMode: InteractionMode,
    onSelectWeapon: (WeaponType) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = HudGlassSurfaceElevated,
        border = BorderStroke(1.dp, HudGlassBorder),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            WeaponType.entries.forEach { weapon ->
                val isSelected = selectedWeapon == weapon && interactionMode == InteractionMode.FIRE
                val (icon, accent) = weaponVisuals(weapon)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isSelected) accent.copy(alpha = 0.22f) else Color.Transparent,
                    border = if (isSelected) BorderStroke(1.5.dp, accent) else null,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("weapon_${weapon.name.lowercase()}")
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onSelectWeapon(weapon) },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(accent.copy(alpha = if (isSelected) 0.28f else 0.14f)),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = stringResource(weapon.labelRes),
                                tint = accent,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(weapon.labelRes),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isSelected) MistWhite else MistMuted,
                        )
                    }
                }
            }
        }
    }
}

private fun weaponVisuals(weapon: WeaponType): Pair<ImageVector, Color> = when (weapon) {
    WeaponType.METEOR -> Icons.Rounded.Whatshot to SolarAmber
    WeaponType.METEOR_SHOWER -> Icons.Rounded.AutoAwesome to PlasmaGold
    WeaponType.NAVAL_SHELL -> Icons.Rounded.RocketLaunch to CrimsonShell
    WeaponType.SIEGE_MORTAR -> Icons.Rounded.Grain to Color(0xFFA78BFA)
    WeaponType.ORBITAL_ROD -> Icons.Rounded.Bolt to ElectricCyan
}
