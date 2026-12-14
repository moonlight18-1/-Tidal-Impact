package com.example.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.example.physics.ActiveProjectile
import com.example.physics.OceanPhysicsEngine
import com.example.physics.ParticleKind
import com.example.physics.ShockwaveKind
import com.example.physics.WeaponType
import com.example.physics.WeatherMode
import com.example.ui.theme.AquaGlow
import com.example.ui.theme.CrimsonShell
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MistWhite
import com.example.ui.theme.PlasmaGold
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.WeatherPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

class OceanScenePainter {
    private val waterBodyPath = Path()
    private val waterSurfacePath = Path()
    private val foamRibbonPath = Path()
    private val distantSeaPath = Path()
    private val trajectoryPath = Path()
    private val lightningPath = Path()

    private val dashEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)

    fun drawScene(
        scope: DrawScope,
        engine: OceanPhysicsEngine,
        palette: WeatherPalette,
        weatherMode: WeatherMode,
        aimState: AimDragState?,
    ) = with(scope) {
        val scale = size.height / OceanPhysicsEngine.WORLD_HEIGHT
        if (scale <= 0f) return@with
        val worldViewportWidth = size.width / scale
        val camX = engine.cameraX + engine.cameraShakeX
        val camY = engine.cameraShakeY
        val time = engine.simulationTime

        // 1. Sky Dome & Celestial Atmosphere
        drawSkyAndAtmosphere(
            palette = palette,
            weatherMode = weatherMode,
            camX = camX,
            time = time,
            worldViewportWidth = worldViewportWidth,
            scale = scale,
            lightningFlash = engine.lightningFlash,
            lightningOriginX = engine.lightningOriginX,
        )

        // 2. Distant Parallax Horizon Sea
        drawDistantHorizonSea(
            palette = palette,
            camX = camX,
            time = time,
            worldViewportWidth = worldViewportWidth,
            scale = scale,
            camY = camY,
        )

        // 3. Underwater Pressure Shockwaves & Bubbles (behind foreground surface crest)
        drawUnderwaterEffects(
            engine = engine,
            camX = camX,
            camY = camY,
            scale = scale,
        )

        // 4. Main Foreground Translucent Ocean Cross-Section + Caustics + Specular Foam
        drawMainOceanBody(
            engine = engine,
            palette = palette,
            camX = camX,
            camY = camY,
            worldViewportWidth = worldViewportWidth,
            scale = scale,
            time = time,
        )

        // 5. Submerged Projectiles (tinted beneath surface) & Surface/Air Projectiles
        drawProjectiles(
            engine = engine,
            camX = camX,
            camY = camY,
            scale = scale,
            time = time,
        )

        // 6. Air Shockwaves, Impact Flashes, Splash Particles & Storm Rain
        drawAirShockwavesAndParticles(
            engine = engine,
            palette = palette,
            camX = camX,
            camY = camY,
            scale = scale,
        )

        // 7. Ballistic Trajectory Preview & Target Reticle
        if (aimState != null && aimState.previewPoints.size >= 2) {
            drawTrajectoryPreview(
                aimState = aimState,
                engine = engine,
                camX = camX,
                camY = camY,
                scale = scale,
            )
        }
    }

    private fun DrawScope.drawSkyAndAtmosphere(
        palette: WeatherPalette,
        weatherMode: WeatherMode,
        camX: Float,
        time: Float,
        worldViewportWidth: Float,
        scale: Float,
        lightningFlash: Float,
        lightningOriginX: Float,
    ) {
        val seaY = OceanPhysicsEngine.SEA_LEVEL_Y * scale
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(palette.skyTop, palette.skyMid, palette.skyHorizon),
                startY = 0f,
                endY = seaY * 1.05f,
            ),
            size = Size(size.width, seaY * 1.15f),
        )

        // Subtle twinkling stars during Storm or Sunset
        if (weatherMode != WeatherMode.SUNNY) {
            val starAlphaBase = if (weatherMode == WeatherMode.STORM) 0.52f else 0.24f
            for (i in 0 until 28) {
                val worldStarX = i * 197f
                val screenX = ((worldStarX - camX * 0.04f) % size.width + size.width) % size.width
                val screenY = ((i * 83f) % (seaY * 0.55f)) + 16f
                val twinkle = 0.45f + 0.55f * sin(time * 2.2f + i * 1.7f)
                drawCircle(
                    color = MistWhite.copy(alpha = starAlphaBase * twinkle),
                    radius = (1.2f + (i % 3) * 0.7f),
                    center = Offset(screenX, screenY),
                )
            }
        }

        // Sun / Sunset / Storm Moon disc
        val celestialX = size.width * 0.74f - ((camX * 0.015f) % 160f)
        val celestialY = when (weatherMode) {
            WeatherMode.SUNNY -> seaY * 0.26f
            WeatherMode.SUNSET -> seaY * 0.72f
            WeatherMode.STORM -> seaY * 0.24f
        }
        val glowRadius = when (weatherMode) {
            WeatherMode.SUNNY -> 165f * scale
            WeatherMode.SUNSET -> 220f * scale
            WeatherMode.STORM -> 110f * scale
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.celestialGlow.copy(alpha = if (weatherMode == WeatherMode.STORM) 0.22f else 0.48f),
                    Color.Transparent,
                ),
                center = Offset(celestialX, celestialY),
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = Offset(celestialX, celestialY),
        )
        drawCircle(
            color = palette.celestialCore.copy(alpha = if (weatherMode == WeatherMode.STORM) 0.55f else 0.95f),
            radius = (if (weatherMode == WeatherMode.SUNSET) 44f else 32f) * scale,
            center = Offset(celestialX, celestialY),
        )

        // Endless Parallax Clouds
        val cloudSpan = 420f
        val parallaxCam = camX * 0.14f + time * 14f
        val startCloudIdx = floor(parallaxCam / cloudSpan).toInt() - 1
        val endCloudIdx = floor((parallaxCam + worldViewportWidth) / cloudSpan).toInt() + 2
        for (ci in startCloudIdx..endCloudIdx) {
            val seed = abs(ci * 733 + 19)
            val worldCloudX = ci * cloudSpan + (seed % 140)
            val cx = (worldCloudX - parallaxCam) * scale
            val cy = (75f + (seed % 150)) * scale
            val cloudW = (130f + (seed % 90)) * scale
            val cloudH = (30f + (seed % 18)) * scale
            val alpha = if (weatherMode == WeatherMode.STORM) 0.58f else 0.36f
            drawCircle(
                color = palette.cloudTint.copy(alpha = alpha),
                radius = cloudH * 0.95f,
                center = Offset(cx, cy),
            )
            drawCircle(
                color = palette.cloudTint.copy(alpha = alpha * 0.9f),
                radius = cloudH * 0.72f,
                center = Offset(cx - cloudW * 0.28f, cy + cloudH * 0.14f),
            )
            drawCircle(
                color = palette.cloudTint.copy(alpha = alpha * 0.85f),
                radius = cloudH * 0.78f,
                center = Offset(cx + cloudW * 0.28f, cy + cloudH * 0.12f),
            )
        }

        // Storm Lightning Bolt & Sky Illumination
        if (lightningFlash > 0.02f) {
            drawRect(
                color = Color(0xFFE0F2FE).copy(alpha = lightningFlash * 0.32f),
                size = Size(size.width, seaY * 1.15f),
            )
            if (lightningFlash > 0.35f) {
                val bx = (lightningOriginX - camX) * scale
                lightningPath.reset()
                lightningPath.moveTo(bx, 0f)
                lightningPath.lineTo(bx - 18f * scale, seaY * 0.28f)
                lightningPath.lineTo(bx + 24f * scale, seaY * 0.48f)
                lightningPath.lineTo(bx - 12f * scale, seaY * 0.76f)
                lightningPath.lineTo(bx + 10f * scale, seaY * 0.96f)
                drawPath(
                    path = lightningPath,
                    color = MistWhite.copy(alpha = lightningFlash),
                    style = Stroke(width = 4.5f * scale, cap = StrokeCap.Round),
                )
            }
        }
    }

    private fun DrawScope.drawDistantHorizonSea(
        palette: WeatherPalette,
        camX: Float,
        time: Float,
        worldViewportWidth: Float,
        scale: Float,
        camY: Float,
    ) {
        val baseHorizonY = (OceanPhysicsEngine.SEA_LEVEL_Y - 14f - camY * 0.45f) * scale
        distantSeaPath.reset()
        val stepPx = 28f
        distantSeaPath.moveTo(-20f, size.height)
        var sx = -20f
        while (sx <= size.width + stepPx) {
            val worldX = camX * 0.38f + sx / scale
            val swell = sin(worldX * 0.012f - time * 0.9f) * 5.5f +
                cos(worldX * 0.027f + time * 1.4f) * 2.5f
            val y = baseHorizonY + swell * scale
            distantSeaPath.lineTo(sx, y)
            sx += stepPx
        }
        distantSeaPath.lineTo(size.width + 20f, size.height)
        distantSeaPath.close()

        drawPath(
            path = distantSeaPath,
            brush = Brush.verticalGradient(
                colors = listOf(palette.distantSeaTop, palette.distantSeaBottom),
                startY = baseHorizonY - 10f,
                endY = size.height,
            ),
        )

        // Subtle atmospheric horizon mist band
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, palette.horizonMist, Color.Transparent),
                startY = baseHorizonY - 28f * scale,
                endY = baseHorizonY + 28f * scale,
            ),
            topLeft = Offset(0f, baseHorizonY - 28f * scale),
            size = Size(size.width, 56f * scale),
        )
    }

    private fun DrawScope.drawUnderwaterEffects(
        engine: OceanPhysicsEngine,
        camX: Float,
        camY: Float,
        scale: Float,
    ) {
        // Draw underwater shockwaves behind foreground translucent water surface overlay
        for (s in engine.shockwaves) {
            if (s.kind == ShockwaveKind.UNDERWATER_PULSE) {
                val sx = (s.x - camX) * scale
                val sy = (s.y - camY) * scale
                val r = s.radius * scale
                drawCircle(
                    color = AquaGlow.copy(alpha = s.alpha * 0.48f),
                    radius = r,
                    center = Offset(sx, sy),
                    style = Stroke(width = (10f * s.power * (1f - s.radius / s.maxRadius) + 2f) * scale),
                )
                drawCircle(
                    color = MistWhite.copy(alpha = s.alpha * 0.32f),
                    radius = r * 0.88f,
                    center = Offset(sx, sy),
                    style = Stroke(width = 2.5f * scale),
                )
            }
        }
    }

    private fun DrawScope.drawMainOceanBody(
        engine: OceanPhysicsEngine,
        palette: WeatherPalette,
        camX: Float,
        camY: Float,
        worldViewportWidth: Float,
        scale: Float,
        time: Float,
    ) {
        val spacing = OceanPhysicsEngine.COLUMN_SPACING
        val startWorldX = camX - spacing * 2f
        val endWorldX = camX + worldViewportWidth + spacing * 3f
        val firstCol = floor((startWorldX / spacing) - engine.baseWorldIndex).toInt().coerceIn(0, OceanPhysicsEngine.NUM_COLUMNS - 2)
        val lastCol = floor((endWorldX / spacing) - engine.baseWorldIndex).toInt().coerceIn(firstCol + 1, OceanPhysicsEngine.NUM_COLUMNS - 1)

        waterBodyPath.reset()
        waterSurfacePath.reset()
        foamRibbonPath.reset()

        val firstX = (engine.columnWorldX(firstCol) - camX) * scale
        val firstY = (engine.surfaceYAtWorldX(engine.columnWorldX(firstCol)) - camY) * scale
        waterBodyPath.moveTo(firstX, size.height + 40f)
        waterBodyPath.lineTo(firstX, firstY)
        waterSurfacePath.moveTo(firstX, firstY)

        var prevX = firstX
        var prevY = firstY
        var minWaterY = firstY

        for (i in (firstCol + 1)..lastCol) {
            val wx = engine.columnWorldX(i)
            val sx = (wx - camX) * scale
            val sy = (engine.surfaceYAtWorldX(wx) - camY) * scale
            val midX = (prevX + sx) * 0.5f
            val midY = (prevY + sy) * 0.5f
            waterBodyPath.quadraticTo(prevX, prevY, midX, midY)
            waterSurfacePath.quadraticTo(prevX, prevY, midX, midY)
            if (sy < minWaterY) minWaterY = sy
            prevX = sx
            prevY = sy
        }
        waterBodyPath.lineTo(prevX, prevY)
        waterSurfacePath.lineTo(prevX, prevY)
        waterBodyPath.lineTo(prevX, size.height + 40f)
        waterBodyPath.close()

        // Rich multi-stop translucent ocean depth gradient
        drawPath(
            path = waterBodyPath,
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to palette.waterSurface,
                    0.22f to palette.waterMid,
                    0.62f to palette.waterDeep,
                    1.0f to palette.waterAbyss,
                ),
                startY = minWaterY,
                endY = size.height,
            ),
        )

        // Subsurface God Rays (volumetric sun/moon shafts underwater)
        val raySpacing = 290f
        val startRay = floor((camX - 200f) / raySpacing).toInt()
        val endRay = floor((camX + worldViewportWidth + 200f) / raySpacing).toInt()
        for (ri in startRay..endRay) {
            val worldRayX = ri * raySpacing + sin(time * 0.45f + ri) * 35f
            val topX = (worldRayX - camX) * scale
            val topY = (engine.surfaceYAtWorldX(worldRayX) - camY) * scale
            val rayWidth = (58f + (abs(ri * 37) % 45)) * scale
            val lean = (75f + sin(time * 0.6f + ri) * 24f) * scale
            val rayPath = Path().apply {
                moveTo(topX - rayWidth * 0.4f, topY + 2f)
                lineTo(topX + rayWidth * 0.4f, topY + 2f)
                lineTo(topX + rayWidth * 1.1f + lean, size.height)
                lineTo(topX - rayWidth * 0.9f + lean, size.height)
                close()
            }
            drawPath(
                path = rayPath,
                brush = Brush.verticalGradient(
                    colors = listOf(palette.sunRayColor, Color.Transparent),
                    startY = topY,
                    endY = topY + 340f * scale,
                ),
            )
        }

        // Underwater shimmering caustic ribbons
        for (band in 0..1) {
            val depthOffset = (52f + band * 58f) * scale
            val causticPath = Path()
            var firstCaustic = true
            var cx = 0f
            while (cx <= size.width + 36f) {
                val wx = camX + cx / scale
                val surfY = (engine.surfaceYAtWorldX(wx) - camY) * scale
                val shimmer = sin(wx * 0.025f + time * (2.6f + band) + band * 2f) * 9f * scale
                val cy = surfY + depthOffset + shimmer
                if (firstCaustic) {
                    causticPath.moveTo(cx, cy)
                    firstCaustic = false
                } else {
                    causticPath.lineTo(cx, cy)
                }
                cx += 26f
            }
            drawPath(
                path = causticPath,
                color = palette.specularCrest.copy(alpha = if (band == 0) 0.16f else 0.09f),
                style = Stroke(width = (2.4f - band * 0.8f) * scale),
            )
        }

        // Underwater bubbles (drawn inside water cross-section)
        for (p in engine.particles) {
            if (p.kind == ParticleKind.BUBBLE) {
                val px = (p.x - camX) * scale
                val py = (p.y - camY) * scale
                val pr = p.radius * scale
                val alpha = (p.life / p.maxLife).coerceIn(0f, 1f) * 0.72f
                drawCircle(
                    color = AquaGlow.copy(alpha = alpha * 0.25f),
                    radius = pr,
                    center = Offset(px, py),
                )
                drawCircle(
                    color = MistWhite.copy(alpha = alpha),
                    radius = pr,
                    center = Offset(px, py),
                    style = Stroke(width = 1.3f * scale),
                )
            }
        }

        // Dynamic whitecap & impact foam patches along wave surface
        for (i in firstCol until lastCol step 1) {
            val f = engine.foamAtIndex(i)
            if (f > 0.06f) {
                val wx0 = engine.columnWorldX(i)
                val wx1 = engine.columnWorldX(i + 1)
                val sx0 = (wx0 - camX) * scale
                val sy0 = (engine.surfaceYAtWorldX(wx0) - camY) * scale
                val sx1 = (wx1 - camX) * scale
                val sy1 = (engine.surfaceYAtWorldX(wx1) - camY) * scale
                drawLine(
                    color = palette.foamColor.copy(alpha = (f * 0.92f).coerceIn(0f, 0.95f)),
                    start = Offset(sx0, sy0 + 2f * scale),
                    end = Offset(sx1, sy1 + 2f * scale),
                    strokeWidth = (3.5f + f * 9.5f) * scale,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Crisp luminous specular wave crest highlight line
        drawPath(
            path = waterSurfacePath,
            color = palette.specularCrest,
            style = Stroke(width = 3.2f * scale, cap = StrokeCap.Round),
        )
    }

    private fun DrawScope.drawProjectiles(
        engine: OceanPhysicsEngine,
        camX: Float,
        camY: Float,
        scale: Float,
        time: Float,
    ) {
        for (p in engine.projectiles) {
            drawProjectileTrail(p, camX, camY, scale)

            val sx = (p.x - camX) * scale
            val sy = (p.y - camY) * scale
            val r = p.weapon.projectileRadius * scale

            when (p.weapon) {
                WeaponType.METEOR, WeaponType.METEOR_SHOWER -> {
                    // Fiery plasma outer aura
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                PlasmaGold.copy(alpha = 0.85f),
                                SolarAmber.copy(alpha = 0.45f),
                                Color.Transparent,
                            ),
                            center = Offset(sx, sy),
                            radius = r * 2.4f,
                        ),
                        radius = r * 2.4f,
                        center = Offset(sx, sy),
                    )
                    // Molten rock core
                    rotate(degrees = p.rotation * (180f / PI.toFloat()), pivot = Offset(sx, sy)) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFDE68A), Color(0xFFEA580C), Color(0xFF431407)),
                                center = Offset(sx + r * 0.25f, sy),
                                radius = r * 1.15f,
                            ),
                            radius = r,
                            center = Offset(sx, sy),
                        )
                    }
                }

                WeaponType.NAVAL_SHELL -> {
                    rotate(degrees = p.rotation * (180f / PI.toFloat()), pivot = Offset(sx, sy)) {
                        drawRoundRect(
                            color = Color(0xFFFDE047),
                            topLeft = Offset(sx - r * 1.4f, sy - r * 0.55f),
                            size = Size(r * 2.8f, r * 1.1f),
                        )
                        drawCircle(
                            color = CrimsonShell,
                            radius = r * 0.65f,
                            center = Offset(sx + r * 1.1f, sy),
                        )
                    }
                }

                WeaponType.SIEGE_MORTAR -> {
                    // Heavy iron bomb with pulsing armed fuse
                    drawCircle(
                        color = Color(0xFF1E293B),
                        radius = r,
                        center = Offset(sx, sy),
                    )
                    drawCircle(
                        color = Color(0xFF64748B),
                        radius = r * 0.85f,
                        center = Offset(sx, sy),
                        style = Stroke(width = 2f * scale),
                    )
                    val pulse = 0.4f + 0.6f * abs(sin(time * (if (p.submerged) 22f else 9f)))
                    drawCircle(
                        color = CrimsonShell.copy(alpha = pulse),
                        radius = r * 0.42f,
                        center = Offset(sx, sy),
                    )
                }

                WeaponType.ORBITAL_ROD -> {
                    rotate(degrees = p.rotation * (180f / PI.toFloat()), pivot = Offset(sx, sy)) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(MistWhite, ElectricCyan.copy(alpha = 0.4f), Color.Transparent),
                                center = Offset(sx, sy),
                                radius = r * 2.8f,
                            ),
                            radius = r * 2.8f,
                            center = Offset(sx, sy),
                        )
                        drawRoundRect(
                            color = MistWhite,
                            topLeft = Offset(sx - r * 2.6f, sy - r * 0.45f),
                            size = Size(r * 5.2f, r * 0.9f),
                        )
                    }
                }
            }
        }
    }

    private fun DrawScope.drawProjectileTrail(
        p: ActiveProjectile,
        camX: Float,
        camY: Float,
        scale: Float,
    ) {
        if (p.trail.size < 2) return
        val trailColor = when (p.weapon) {
            WeaponType.METEOR, WeaponType.METEOR_SHOWER -> SolarAmber
            WeaponType.NAVAL_SHELL -> PlasmaGold
            WeaponType.SIEGE_MORTAR -> Color(0xFF94A3B8)
            WeaponType.ORBITAL_ROD -> ElectricCyan
        }
        val count = p.trail.size
        var prev: Offset? = null
        var idx = 0
        for (pt in p.trail) {
            val curr = Offset((pt.x - camX) * scale, (pt.y - camY) * scale)
            if (prev != null) {
                val frac = idx.toFloat() / count.toFloat()
                drawLine(
                    color = trailColor.copy(alpha = frac * 0.72f),
                    start = prev,
                    end = curr,
                    strokeWidth = p.weapon.projectileRadius * (0.4f + frac * 1.15f) * scale,
                    cap = StrokeCap.Round,
                )
            }
            prev = curr
            idx++
        }
    }

    private fun DrawScope.drawAirShockwavesAndParticles(
        engine: OceanPhysicsEngine,
        palette: WeatherPalette,
        camX: Float,
        camY: Float,
        scale: Float,
    ) {
        // Impact Flashes
        for (f in engine.flashes) {
            val t = (f.age / f.duration).coerceIn(0f, 1f)
            val alpha = (1f - t) * (1f - t)
            val radius = f.maxRadius * (0.35f + t * 0.65f) * scale
            val fx = (f.x - camX) * scale
            val fy = (f.y - camY) * scale
            val core = if (f.isWarm) PlasmaGold else ElectricCyan
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MistWhite.copy(alpha = alpha * 0.95f),
                        core.copy(alpha = alpha * 0.55f),
                        Color.Transparent,
                    ),
                    center = Offset(fx, fy),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(fx, fy),
            )
        }

        // Air Blast & Sonic Cone Shockwave Rings
        for (s in engine.shockwaves) {
            if (s.kind == ShockwaveKind.UNDERWATER_PULSE) continue
            val sx = (s.x - camX) * scale
            val sy = (s.y - camY) * scale
            val r = s.radius * scale
            val progress = (s.radius / s.maxRadius).coerceIn(0f, 1f)
            val ringColor = if (s.kind == ShockwaveKind.SONIC_CONE) ElectricCyan else MistWhite
            val strokeW = ((16f * s.power * (1f - progress)) + 2f) * scale

            drawCircle(
                color = ringColor.copy(alpha = s.alpha * 0.52f),
                radius = r,
                center = Offset(sx, sy),
                style = Stroke(width = strokeW),
            )
            drawCircle(
                color = AquaGlow.copy(alpha = s.alpha * 0.35f),
                radius = r * 0.92f,
                center = Offset(sx, sy),
                style = Stroke(width = 3f * scale),
            )
        }

        // Splash Droplets, Mist, Fire Embers & Smoke
        for (p in engine.particles) {
            if (p.kind == ParticleKind.BUBBLE) continue
            val px = (p.x - camX) * scale
            val py = (p.y - camY) * scale
            val pr = p.radius * scale
            val lifeRatio = (p.life / p.maxLife).coerceIn(0f, 1f)

            when (p.kind) {
                ParticleKind.DROPLET -> {
                    drawCircle(
                        color = palette.waterSurface.copy(alpha = min(0.95f, lifeRatio * 1.15f)),
                        radius = pr,
                        center = Offset(px, py),
                    )
                    drawCircle(
                        color = palette.foamColor.copy(alpha = lifeRatio * 0.78f),
                        radius = pr * 0.55f,
                        center = Offset(px - pr * 0.2f, py - pr * 0.2f),
                    )
                }

                ParticleKind.MIST -> {
                    drawCircle(
                        color = palette.foamColor.copy(alpha = lifeRatio * 0.26f),
                        radius = pr,
                        center = Offset(px, py),
                    )
                }

                ParticleKind.FIRE_EMBER -> {
                    drawCircle(
                        color = SolarAmber.copy(alpha = lifeRatio * 0.95f),
                        radius = pr,
                        center = Offset(px, py),
                    )
                    drawCircle(
                        color = PlasmaGold.copy(alpha = lifeRatio * 0.85f),
                        radius = pr * 0.5f,
                        center = Offset(px, py),
                    )
                }

                ParticleKind.SMOKE -> {
                    drawCircle(
                        color = Color(0xFFCBD5E1).copy(alpha = lifeRatio * 0.32f),
                        radius = pr,
                        center = Offset(px, py),
                    )
                }

                ParticleKind.BUBBLE -> Unit
            }
        }

        // Storm Rain Streaks
        for (r in engine.rainDrops) {
            val rx = (r.x - camX) * scale
            val ry = (r.y - camY) * scale
            drawLine(
                color = MistWhite.copy(alpha = 0.24f),
                start = Offset(rx, ry),
                end = Offset(rx - 5.5f * scale, ry + r.length * scale),
                strokeWidth = 1.4f * scale,
                cap = StrokeCap.Round,
            )
        }
    }

    private fun DrawScope.drawTrajectoryPreview(
        aimState: AimDragState,
        engine: OceanPhysicsEngine,
        camX: Float,
        camY: Float,
        scale: Float,
    ) {
        trajectoryPath.reset()
        var first = true
        var impactPoint: Offset? = null
        for (pt in aimState.previewPoints) {
            val sx = (pt.x - camX) * scale
            val sy = (pt.y - camY) * scale
            if (first) {
                trajectoryPath.moveTo(sx, sy)
                first = false
            } else {
                trajectoryPath.lineTo(sx, sy)
            }
            if (pt.y >= engine.surfaceYAtWorldX(pt.x)) {
                impactPoint = Offset(sx, (engine.surfaceYAtWorldX(pt.x) - camY) * scale)
                break
            }
        }
        drawPath(
            path = trajectoryPath,
            color = ElectricCyan.copy(alpha = 0.88f),
            style = Stroke(width = 3f * scale, cap = StrokeCap.Round, pathEffect = dashEffect),
        )
        if (impactPoint != null) {
            drawCircle(
                color = SolarAmber.copy(alpha = 0.9f),
                radius = 18f * scale,
                center = impactPoint,
                style = Stroke(width = 2.5f * scale),
            )
            drawCircle(
                color = SolarAmber.copy(alpha = 0.28f),
                radius = 14f * scale,
                center = impactPoint,
            )
        }
    }
}
