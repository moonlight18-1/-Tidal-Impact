package com.example.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.example.physics.InteractionMode
import com.example.physics.OceanPhysicsEngine
import com.example.physics.SandboxUiState
import com.example.physics.TrailPoint
import com.example.physics.WeaponType
import com.example.physics.WeatherMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.hypot
import kotlin.math.roundToInt

data class AimDragState(
    val startWorldX: Float,
    val startWorldY: Float,
    val currentWorldX: Float,
    val currentWorldY: Float,
    val previewPoints: List<TrailPoint>,
)

class OceanSandboxViewModel : ViewModel() {

    val engine = OceanPhysicsEngine()

    private val _uiState = MutableStateFlow(SandboxUiState())
    val uiState: StateFlow<SandboxUiState> = _uiState.asStateFlow()

    var frameTick by mutableLongStateOf(0L)
        private set

    var aimState by mutableStateOf<AimDragState?>(null)
        private set

    private var hintDismissed = false

    fun selectWeapon(weapon: WeaponType) {
        _uiState.update {
            it.copy(
                selectedWeapon = weapon,
                interactionMode = InteractionMode.FIRE,
            )
        }
    }

    fun selectWeather(weather: WeatherMode) {
        engine.weatherMode = weather
        _uiState.update { it.copy(weatherMode = weather) }
    }

    fun toggleInteractionMode() {
        _uiState.update {
            val next = if (it.interactionMode == InteractionMode.FIRE) {
                InteractionMode.PAN
            } else {
                InteractionMode.FIRE
            }
            it.copy(interactionMode = next)
        }
    }

    fun toggleSlowMotion() {
        _uiState.update { it.copy(isSlowMotion = !it.isSlowMotion) }
    }

    fun toggleHudVisibility() {
        _uiState.update { it.copy(isHudVisible = !it.isHudVisible) }
    }

    fun calmSea() {
        engine.calmSea()
        _uiState.update { it.copy(peakWaveMeters = 0f) }
    }

    fun dismissHint() {
        if (!hintDismissed) {
            hintDismissed = true
            _uiState.update { it.copy(showHint = false) }
        }
    }

    fun updateViewportWorldWidth(worldWidth: Float) {
        engine.setViewportWidth(worldWidth)
    }

    fun stepSimulation(dtSeconds: Float) {
        engine.update(dtSeconds, _uiState.value.isSlowMotion)
        frameTick++

        val distanceMeters = (engine.cameraX / OceanPhysicsEngine.PIXELS_PER_METER).roundToInt()
        val peak = engine.peakWaveMeters
        val current = _uiState.value
        if (current.cameraDistanceMeters != distanceMeters ||
            kotlin.math.abs(current.peakWaveMeters - peak) >= 0.1f
        ) {
            _uiState.update {
                it.copy(
                    cameraDistanceMeters = distanceMeters,
                    peakWaveMeters = peak,
                )
            }
        }
    }

    fun panCamera(deltaWorldX: Float) {
        engine.panBy(deltaWorldX)
        dismissHint()
    }

    fun onTapCanvas(worldX: Float, worldY: Float) {
        if (_uiState.value.interactionMode == InteractionMode.PAN) return
        dismissHint()
        engine.triggerDropAt(worldX, worldY, _uiState.value.selectedWeapon)
    }

    fun startAim(worldX: Float, worldY: Float) {
        if (_uiState.value.interactionMode == InteractionMode.PAN) return
        dismissHint()
        aimState = AimDragState(
            startWorldX = worldX,
            startWorldY = worldY,
            currentWorldX = worldX,
            currentWorldY = worldY,
            previewPoints = emptyList(),
        )
    }

    fun updateAim(worldX: Float, worldY: Float) {
        val current = aimState ?: return
        val weapon = _uiState.value.selectedWeapon
        val (vx, vy) = computeLaunchVelocity(current.startWorldX, current.startWorldY, worldX, worldY, weapon)
        val preview = if (hypot(worldX - current.startWorldX, worldY - current.startWorldY) > 18f) {
            engine.predictTrajectory(current.startWorldX, current.startWorldY, vx, vy, weapon)
        } else {
            emptyList()
        }
        aimState = current.copy(
            currentWorldX = worldX,
            currentWorldY = worldY,
            previewPoints = preview,
        )
    }

    fun releaseAim() {
        val current = aimState ?: return
        aimState = null
        val weapon = _uiState.value.selectedWeapon
        val dragDist = hypot(current.currentWorldX - current.startWorldX, current.currentWorldY - current.startWorldY)
        if (dragDist <= 22f) {
            engine.triggerDropAt(current.startWorldX, current.startWorldY, weapon)
        } else {
            val (vx, vy) = computeLaunchVelocity(
                current.startWorldX,
                current.startWorldY,
                current.currentWorldX,
                current.currentWorldY,
                weapon,
            )
            engine.launchBallistic(current.startWorldX, current.startWorldY, vx, vy, weapon)
        }
    }

    fun cancelAim() {
        aimState = null
    }

    private fun computeLaunchVelocity(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        weapon: WeaponType,
    ): Pair<Float, Float> {
        val dx = endX - startX
        val dy = endY - startY
        // Slingshot / forward-throw feel: drag forward in launch direction
        val scale = (weapon.baseSpeed / 240f).coerceIn(2.6f, 7.2f)
        val maxSpeed = weapon.baseSpeed * 1.45f
        var vx = dx * scale
        var vy = dy * scale
        val mag = hypot(vx, vy)
        if (mag > maxSpeed && mag > 0.001f) {
            vx = (vx / mag) * maxSpeed
            vy = (vy / mag) * maxSpeed
        }
        return vx to vy
    }
}
