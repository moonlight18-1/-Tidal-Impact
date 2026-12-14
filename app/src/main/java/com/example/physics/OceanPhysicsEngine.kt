package com.example.physics

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class ShockwaveKind {
    AIR_BLAST,
    UNDERWATER_PULSE,
    SONIC_CONE,
}

enum class ParticleKind {
    DROPLET,
    MIST,
    FIRE_EMBER,
    BUBBLE,
    SMOKE,
}

data class TrailPoint(
    val x: Float,
    val y: Float,
)

class ActiveProjectile(
    val weapon: WeaponType,
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var rotation: Float = 0f,
    var submerged: Boolean = false,
    var fuseTimer: Float = 0f,
    var alive: Boolean = true,
    val trail: ArrayDeque<TrailPoint> = ArrayDeque(18),
)

class ShockwaveEffect(
    val x: Float,
    val y: Float,
    var radius: Float,
    val maxRadius: Float,
    val speed: Float,
    val power: Float,
    val kind: ShockwaveKind,
    var alpha: Float = 1f,
)

class ImpactFlash(
    val x: Float,
    val y: Float,
    val maxRadius: Float,
    var age: Float = 0f,
    val duration: Float = 0.24f,
    val isWarm: Boolean = true,
)

class WaterParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var radius: Float,
    var life: Float,
    val maxLife: Float,
    val kind: ParticleKind,
    var bounceRippleDone: Boolean = false,
)

class RainDrop(
    var x: Float,
    var y: Float,
    var length: Float,
    var speed: Float,
)

class OceanPhysicsEngine(
    private val random: Random = Random(42),
) {
    companion object {
        const val WORLD_HEIGHT = 900f
        const val SEA_LEVEL_Y = 475f
        const val PIXELS_PER_METER = 18f
        const val COLUMN_SPACING = 11f
        const val NUM_COLUMNS = 320
        const val LEFT_MARGIN_WORLD = 900f
        const val GRAVITY = 1080f
        private const val SPRING_TENSION = 0.032f
        private const val DAMPING = 0.0115f
        private const val SPREAD = 0.245f
        private const val MAX_DISPLACEMENT = 310f
    }

    var cameraX: Float = 0f
        private set
    var viewportWorldWidth: Float = 1600f
        private set

    var simulationTime: Float = 0f
        private set
    var weatherMode: WeatherMode = WeatherMode.SUNNY
    var currentSwellScale: Float = WeatherMode.SUNNY.swellMultiplier
        private set

    // Sliding world-anchored wave columns
    var baseWorldIndex: Int = floor((cameraX - LEFT_MARGIN_WORLD) / COLUMN_SPACING).toInt()
        private set

    val heights = FloatArray(NUM_COLUMNS)
    val velocities = FloatArray(NUM_COLUMNS)
    val foam = FloatArray(NUM_COLUMNS)
    private val leftDeltas = FloatArray(NUM_COLUMNS)
    private val rightDeltas = FloatArray(NUM_COLUMNS)

    val projectiles = mutableListOf<ActiveProjectile>()
    val shockwaves = mutableListOf<ShockwaveEffect>()
    val flashes = mutableListOf<ImpactFlash>()
    val particles = mutableListOf<WaterParticle>()
    val rainDrops = mutableListOf<RainDrop>()

    // Visual atmosphere FX
    var cameraShakeX: Float = 0f
        private set
    var cameraShakeY: Float = 0f
        private set
    private var shakeTrauma: Float = 0f

    var lightningFlash: Float = 0f
        private set
    var lightningOriginX: Float = 0f
        private set
    private var lightningTimer: Float = 3.2f

    var peakWaveMeters: Float = 0f
        private set

    private var physicsAccumulator: Float = 0f

    fun setViewportWidth(worldWidth: Float) {
        if (worldWidth > 100f) {
            viewportWorldWidth = worldWidth
        }
    }

    fun panBy(deltaWorldX: Float) {
        cameraX += deltaWorldX
        shiftWaveWindowIfNeeded()
    }

    fun calmSea() {
        for (i in 0 until NUM_COLUMNS) {
            velocities[i] *= 0.15f
            heights[i] *= 0.2f
            foam[i] *= 0.35f
        }
        projectiles.clear()
        shockwaves.clear()
        flashes.clear()
        particles.clear()
        shakeTrauma = 0f
        cameraShakeX = 0f
        cameraShakeY = 0f
    }

    fun triggerDropAt(worldX: Float, tapWorldY: Float, weapon: WeaponType) {
        when (weapon) {
            WeaponType.METEOR -> {
                val startY = -50f
                val dx = -240f + random.nextFloat() * 140f
                val targetY = max(SEA_LEVEL_Y, tapWorldY)
                val dist = hypot(dx, targetY - startY)
                val speed = weapon.baseSpeed
                val vx = (-dx / dist) * speed
                val vy = ((targetY - startY) / dist) * speed
                spawnProjectile(weapon, worldX + dx, startY, vx, vy)
            }

            WeaponType.METEOR_SHOWER -> {
                val count = 6
                for (i in 0 until count) {
                    val spreadOffset = (i - count / 2f) * 78f + (random.nextFloat() - 0.5f) * 32f
                    val startY = -40f - i * 115f
                    val angleOffset = -180f - i * 25f
                    val targetX = worldX + spreadOffset
                    val dist = hypot(angleOffset, SEA_LEVEL_Y - startY)
                    val speed = weapon.baseSpeed * (0.92f + random.nextFloat() * 0.18f)
                    val vx = (-angleOffset / dist) * speed
                    val vy = ((SEA_LEVEL_Y - startY) / dist) * speed
                    spawnProjectile(weapon, targetX + angleOffset, startY, vx, vy)
                }
            }

            WeaponType.NAVAL_SHELL -> {
                val startY = -30f
                val startX = worldX - 380f
                val dist = hypot(380f, SEA_LEVEL_Y - startY)
                val speed = weapon.baseSpeed
                spawnProjectile(
                    weapon = weapon,
                    x = startX,
                    y = startY,
                    vx = (380f / dist) * speed,
                    vy = ((SEA_LEVEL_Y - startY) / dist) * speed,
                )
            }

            WeaponType.SIEGE_MORTAR -> {
                val spawnY = min(tapWorldY, SEA_LEVEL_Y - 120f).coerceAtLeast(30f)
                spawnProjectile(
                    weapon = weapon,
                    x = worldX,
                    y = spawnY,
                    vx = (random.nextFloat() - 0.5f) * 24f,
                    vy = 140f,
                )
            }

            WeaponType.ORBITAL_ROD -> {
                val startY = -90f
                val startX = worldX - 45f
                val dist = hypot(45f, SEA_LEVEL_Y - startY)
                val speed = weapon.baseSpeed
                spawnProjectile(
                    weapon = weapon,
                    x = startX,
                    y = startY,
                    vx = (45f / dist) * speed,
                    vy = ((SEA_LEVEL_Y - startY) / dist) * speed,
                )
            }
        }
    }

    fun launchBallistic(startX: Float, startY: Float, vx: Float, vy: Float, weapon: WeaponType) {
        if (weapon == WeaponType.METEOR_SHOWER) {
            for (i in 0 until 5) {
                val jitterX = (random.nextFloat() - 0.5f) * 70f
                val jitterY = -i * 45f
                val speedJitter = 0.9f + random.nextFloat() * 0.22f
                spawnProjectile(
                    weapon = weapon,
                    x = startX + jitterX,
                    y = startY + jitterY,
                    vx = vx * speedJitter + (random.nextFloat() - 0.5f) * 60f,
                    vy = vy * speedJitter,
                )
            }
        } else {
            spawnProjectile(weapon, startX, startY, vx, vy)
        }
    }

    private fun spawnProjectile(
        weapon: WeaponType,
        x: Float,
        y: Float,
        vx: Float,
        vy: Float,
    ) {
        projectiles.add(
            ActiveProjectile(
                weapon = weapon,
                x = x,
                y = y,
                vx = vx,
                vy = vy,
                rotation = atan2(vy, vx),
            ),
        )
    }

    fun predictTrajectory(
        startX: Float,
        startY: Float,
        vx: Float,
        vy: Float,
        weapon: WeaponType,
        steps: Int = 26,
    ): List<TrailPoint> {
        val points = ArrayList<TrailPoint>(steps)
        var px = startX
        var py = startY
        var pvx = vx
        var pvy = vy
        val dt = 0.042f
        val g = GRAVITY * weapon.gravityScale
        for (i in 0 until steps) {
            points.add(TrailPoint(px, py))
            pvy += g * dt
            px += pvx * dt
            py += pvy * dt
            if (py > SEA_LEVEL_Y + 25f) {
                points.add(TrailPoint(px, py))
                break
            }
        }
        return points
    }

    fun columnWorldX(index: Int): Float = (baseWorldIndex + index) * COLUMN_SPACING

    fun ambientWaveOffset(worldX: Float, time: Float): Float {
        val s = currentSwellScale
        val w1 = sin(worldX * 0.0085f - time * 1.45f) * 11.5f
        val w2 = sin(worldX * 0.019f + time * 2.15f + 1.3f) * 5.2f
        val w3 = cos(worldX * 0.041f - time * 3.4f) * 2.4f
        val stormChop = if (s > 1.3f) {
            sin(worldX * 0.072f - time * 5.2f) * 3.6f * (s - 1.0f)
        } else {
            0f
        }
        return (w1 + w2 + w3 + stormChop) * s
    }

    fun surfaceYAtWorldX(worldX: Float): Float {
        val floatIdx = (worldX / COLUMN_SPACING) - baseWorldIndex
        val idx = floor(floatIdx).toInt()
        val dynamic = when {
            idx < 0 -> 0f
            idx >= NUM_COLUMNS - 1 -> 0f
            else -> {
                val frac = floatIdx - idx
                heights[idx] * (1f - frac) + heights[idx + 1] * frac
            }
        }
        return SEA_LEVEL_Y + ambientWaveOffset(worldX, simulationTime) + dynamic
    }

    fun foamAtIndex(index: Int): Float = foam[index.coerceIn(0, NUM_COLUMNS - 1)]

    fun update(rawDt: Float, slowMotion: Boolean) {
        val clampedDt = rawDt.coerceIn(0.001f, 0.05f)
        val dt = if (slowMotion) clampedDt * 0.42f else clampedDt
        simulationTime += dt

        // Smooth swell transition on weather changes
        currentSwellScale += (weatherMode.swellMultiplier - currentSwellScale) * min(1f, clampedDt * 2.5f)

        shiftWaveWindowIfNeeded()
        stepWaveField(dt)
        stepProjectiles(dt)
        stepShockwaves(dt)
        stepFlashes(dt)
        stepParticles(dt)
        stepAtmosphere(clampedDt, dt)
        updatePeakTelemetry()
    }

    private fun shiftWaveWindowIfNeeded() {
        val desiredBase = floor((cameraX - LEFT_MARGIN_WORLD) / COLUMN_SPACING).toInt()
        val delta = desiredBase - baseWorldIndex
        if (delta == 0) return

        if (abs(delta) >= NUM_COLUMNS) {
            heights.fill(0f)
            velocities.fill(0f)
            foam.fill(0f)
        } else if (delta > 0) {
            val keep = NUM_COLUMNS - delta
            System.arraycopy(heights, delta, heights, 0, keep)
            System.arraycopy(velocities, delta, velocities, 0, keep)
            System.arraycopy(foam, delta, foam, 0, keep)
            heights.fill(0f, keep, NUM_COLUMNS)
            velocities.fill(0f, keep, NUM_COLUMNS)
            foam.fill(0f, keep, NUM_COLUMNS)
        } else {
            val shift = -delta
            val keep = NUM_COLUMNS - shift
            System.arraycopy(heights, 0, heights, shift, keep)
            System.arraycopy(velocities, 0, velocities, shift, keep)
            System.arraycopy(foam, 0, foam, shift, keep)
            heights.fill(0f, 0, shift)
            velocities.fill(0f, 0, shift)
            foam.fill(0f, 0, shift)
        }
        baseWorldIndex = desiredBase
    }

    private fun stepWaveField(dt: Float) {
        val fixedStep = 1f / 120f
        physicsAccumulator += dt
        var subSteps = 0
        while (physicsAccumulator >= fixedStep && subSteps < 6) {
            physicsAccumulator -= fixedStep
            subSteps++

            // Spring restoring & damping
            for (i in 0 until NUM_COLUMNS) {
                val force = -SPRING_TENSION * heights[i] - velocities[i] * DAMPING
                velocities[i] += force
                heights[i] = (heights[i] + velocities[i]).coerceIn(-MAX_DISPLACEMENT, MAX_DISPLACEMENT)
            }

            // Neighbor wave propagation passes for crisp fast-moving swells
            repeat(2) {
                for (i in 0 until NUM_COLUMNS) {
                    if (i > 0) {
                        leftDeltas[i] = SPREAD * (heights[i] - heights[i - 1])
                        velocities[i - 1] += leftDeltas[i]
                    }
                    if (i < NUM_COLUMNS - 1) {
                        rightDeltas[i] = SPREAD * (heights[i] - heights[i + 1])
                        velocities[i + 1] += rightDeltas[i]
                    }
                }
                for (i in 0 until NUM_COLUMNS) {
                    if (i > 0) heights[i - 1] = (heights[i - 1] + leftDeltas[i]).coerceIn(-MAX_DISPLACEMENT, MAX_DISPLACEMENT)
                    if (i < NUM_COLUMNS - 1) heights[i + 1] = (heights[i + 1] + rightDeltas[i]).coerceIn(-MAX_DISPLACEMENT, MAX_DISPLACEMENT)
                }
            }

            // Soft open-ocean boundary absorption at simulation window edges
            val edgeBand = 16
            for (i in 0 until edgeBand) {
                val factor = 0.86f + 0.14f * (i / edgeBand.toFloat())
                heights[i] *= factor
                velocities[i] *= factor
                val rightIdx = NUM_COLUMNS - 1 - i
                heights[rightIdx] *= factor
                velocities[rightIdx] *= factor
            }
        }

        // Dynamic whitecap & impact foam decay + slope agitation
        for (i in 1 until NUM_COLUMNS - 1) {
            val slope = abs(heights[i + 1] - heights[i - 1]) * 0.5f
            val speed = abs(velocities[i])
            if (slope > 9f || speed > 5.5f) {
                foam[i] = min(1f, foam[i] + dt * 2.2f)
            } else {
                foam[i] = max(0f, foam[i] - dt * 0.24f)
            }
        }
    }

    private fun stepProjectiles(dt: Float) {
        val iterator = projectiles.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            if (!p.alive) {
                iterator.remove()
                continue
            }

            if (p.trail.size >= 16) {
                p.trail.removeFirst()
            }
            p.trail.addLast(TrailPoint(p.x, p.y))

            val surfaceY = surfaceYAtWorldX(p.x)
            if (!p.submerged) {
                p.vy += GRAVITY * p.weapon.gravityScale * dt
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.rotation = atan2(p.vy, p.vx)

                // Emit atmospheric trail particles
                if (p.weapon == WeaponType.METEOR || p.weapon == WeaponType.METEOR_SHOWER) {
                    emitMeteorTrail(p)
                } else if (p.weapon == WeaponType.ORBITAL_ROD) {
                    emitOrbitalTrail(p)
                } else if (random.nextFloat() < 0.65f) {
                    particles.add(
                        WaterParticle(
                            x = p.x,
                            y = p.y,
                            vx = -p.vx * 0.08f + (random.nextFloat() - 0.5f) * 35f,
                            vy = -p.vy * 0.08f + (random.nextFloat() - 0.5f) * 35f,
                            radius = 5f + random.nextFloat() * 5f,
                            life = 0.35f,
                            maxLife = 0.35f,
                            kind = ParticleKind.SMOKE,
                        ),
                    )
                }

                if (p.y >= surfaceY) {
                    if (p.weapon == WeaponType.SIEGE_MORTAR) {
                        p.submerged = true
                        p.fuseTimer = 0.42f
                        p.vx *= 0.28f
                        p.vy = max(180f, p.vy * 0.34f)
                        applyWaterEntrySplash(p.x, surfaceY, p.weapon.craterRadius * 0.55f, 38f)
                    } else {
                        detonateSurfaceImpact(p, surfaceY)
                        p.alive = false
                    }
                }
            } else {
                // Underwater sinking phase for Siege Mortar
                p.vx *= (1f - 3.2f * dt).coerceAtLeast(0f)
                p.vy = (p.vy + 140f * dt) * (1f - 2.4f * dt).coerceAtLeast(0f)
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.fuseTimer -= dt

                // Bubble wake underwater
                repeat(2) {
                    particles.add(
                        WaterParticle(
                            x = p.x + (random.nextFloat() - 0.5f) * 14f,
                            y = p.y,
                            vx = (random.nextFloat() - 0.5f) * 40f,
                            vy = -90f - random.nextFloat() * 80f,
                            radius = 3f + random.nextFloat() * 4.5f,
                            life = 0.9f,
                            maxLife = 0.9f,
                            kind = ParticleKind.BUBBLE,
                        ),
                    )
                }

                if (p.fuseTimer <= 0f || p.y >= WORLD_HEIGHT - 80f) {
                    detonateUnderwaterGeyser(p)
                    p.alive = false
                }
            }

            if (p.y > WORLD_HEIGHT + 200f) {
                p.alive = false
            }
        }
    }

    private fun emitMeteorTrail(p: ActiveProjectile) {
        val count = if (p.weapon == WeaponType.METEOR) 3 else 1
        repeat(count) {
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * p.weapon.projectileRadius,
                    y = p.y + (random.nextFloat() - 0.5f) * p.weapon.projectileRadius,
                    vx = -p.vx * 0.14f + (random.nextFloat() - 0.5f) * 90f,
                    vy = -p.vy * 0.14f + (random.nextFloat() - 0.5f) * 90f,
                    radius = (if (p.weapon == WeaponType.METEOR) 6f else 3.5f) + random.nextFloat() * 5f,
                    life = 0.38f + random.nextFloat() * 0.25f,
                    maxLife = 0.63f,
                    kind = ParticleKind.FIRE_EMBER,
                ),
            )
        }
    }

    private fun emitOrbitalTrail(p: ActiveProjectile) {
        repeat(2) {
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * 10f,
                    y = p.y,
                    vx = (random.nextFloat() - 0.5f) * 65f,
                    vy = -p.vy * 0.1f,
                    radius = 3f + random.nextFloat() * 3.5f,
                    life = 0.26f,
                    maxLife = 0.26f,
                    kind = ParticleKind.MIST,
                ),
            )
        }
    }

    private fun applyWaterEntrySplash(x: Float, surfaceY: Float, radius: Float, strength: Float) {
        val centerIdx = ((x / COLUMN_SPACING) - baseWorldIndex).toInt()
        val span = (radius / COLUMN_SPACING).toInt() + 2
        for (i in (centerIdx - span)..(centerIdx + span)) {
            if (i in 0 until NUM_COLUMNS) {
                val dx = columnWorldX(i) - x
                val w = exp(-(dx * dx) / (2f * radius * radius * 0.35f))
                velocities[i] += strength * 0.38f * w
                foam[i] = min(1f, foam[i] + 0.7f * w)
            }
        }
        repeat(26) {
            val angle = -PI.toFloat() * (0.2f + random.nextFloat() * 0.6f)
            val spd = 180f + random.nextFloat() * 280f
            particles.add(
                WaterParticle(
                    x = x + (random.nextFloat() - 0.5f) * 20f,
                    y = surfaceY - 4f,
                    vx = cos(angle) * spd,
                    vy = sin(angle) * spd,
                    radius = 3.5f + random.nextFloat() * 4.5f,
                    life = 1.2f,
                    maxLife = 1.2f,
                    kind = ParticleKind.DROPLET,
                ),
            )
        }
    }

    private fun detonateSurfaceImpact(p: ActiveProjectile, surfaceY: Float) {
        val weapon = p.weapon
        val centerIdx = ((p.x / COLUMN_SPACING) - baseWorldIndex).toInt()
        val radius = weapon.craterRadius
        val span = (radius * 2.2f / COLUMN_SPACING).toInt() + 4

        for (i in (centerIdx - span)..(centerIdx + span)) {
            if (i in 0 until NUM_COLUMNS) {
                val dx = columnWorldX(i) - p.x
                val norm = abs(dx) / radius
                if (norm < 2.2f) {
                    // Parabolic crater depression + uplifted splash rim
                    val core = exp(-norm * norm * 1.65f)
                    val rim = exp(-((norm - 1.12f) * (norm - 1.12f)) * 4.5f)
                    val depthDelta = (weapon.craterDepth * core) - (weapon.craterDepth * 0.32f * rim)
                    heights[i] = (heights[i] + depthDelta).coerceIn(-MAX_DISPLACEMENT, MAX_DISPLACEMENT)

                    val impulse = (weapon.shockwavePower * 58f * core) - (weapon.shockwavePower * 34f * rim)
                    velocities[i] += impulse
                    foam[i] = min(1f, foam[i] + (core + rim) * 0.95f)
                }
            }
        }

        // Expanding multi-layered shockwave rings
        shockwaves.add(
            ShockwaveEffect(
                x = p.x,
                y = surfaceY,
                radius = 18f,
                maxRadius = weapon.blastRadius,
                speed = 760f + weapon.shockwavePower * 360f,
                power = weapon.shockwavePower,
                kind = ShockwaveKind.AIR_BLAST,
            ),
        )
        shockwaves.add(
            ShockwaveEffect(
                x = p.x,
                y = surfaceY + 18f,
                radius = 14f,
                maxRadius = weapon.blastRadius * 0.72f,
                speed = 540f + weapon.shockwavePower * 240f,
                power = weapon.shockwavePower * 0.9f,
                kind = ShockwaveKind.UNDERWATER_PULSE,
            ),
        )
        if (weapon == WeaponType.ORBITAL_ROD || weapon == WeaponType.METEOR) {
            shockwaves.add(
                ShockwaveEffect(
                    x = p.x,
                    y = surfaceY - 12f,
                    radius = 10f,
                    maxRadius = weapon.blastRadius * 1.22f,
                    speed = 1120f,
                    power = weapon.shockwavePower * 0.65f,
                    kind = ShockwaveKind.SONIC_CONE,
                ),
            )
        }

        flashes.add(
            ImpactFlash(
                x = p.x,
                y = surfaceY,
                maxRadius = weapon.blastRadius * 0.42f,
                duration = if (weapon == WeaponType.METEOR) 0.28f else 0.18f,
                isWarm = weapon != WeaponType.ORBITAL_ROD,
            ),
        )

        // Crown spray droplets
        val dropletCount = (45 + weapon.shockwavePower * 55).toInt()
        repeat(dropletCount) {
            val side = if (random.nextBoolean()) 1f else -1f
            val angle = -PI.toFloat() * 0.5f + side * (0.12f + random.nextFloat() * 0.78f)
            val spd = (260f + random.nextFloat() * 540f) * (0.7f + weapon.shockwavePower * 0.48f)
            particles.add(
                WaterParticle(
                    x = p.x + side * random.nextFloat() * radius * 0.55f,
                    y = surfaceY - 4f,
                    vx = cos(angle) * spd + p.vx * 0.12f,
                    vy = sin(angle) * spd,
                    radius = 3.2f + random.nextFloat() * 5.8f,
                    life = 1.6f + random.nextFloat() * 0.8f,
                    maxLife = 2.4f,
                    kind = ParticleKind.DROPLET,
                ),
            )
        }

        // Sea mist cloud
        val mistCount = (18 + weapon.shockwavePower * 18).toInt()
        repeat(mistCount) {
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * radius * 1.1f,
                    y = surfaceY - random.nextFloat() * 26f,
                    vx = (random.nextFloat() - 0.5f) * 240f,
                    vy = -60f - random.nextFloat() * 190f,
                    radius = 18f + random.nextFloat() * 28f,
                    life = 0.8f + random.nextFloat() * 0.6f,
                    maxLife = 1.4f,
                    kind = ParticleKind.MIST,
                ),
            )
        }

        // Underwater cavitation bubbles
        val bubbleCount = (22 + weapon.shockwavePower * 26).toInt()
        repeat(bubbleCount) {
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * radius * 1.2f,
                    y = surfaceY + 25f + random.nextFloat() * radius * 0.9f,
                    vx = (random.nextFloat() - 0.5f) * 90f,
                    vy = -70f - random.nextFloat() * 110f,
                    radius = 3f + random.nextFloat() * 6f,
                    life = 1.2f + random.nextFloat() * 1.3f,
                    maxLife = 2.5f,
                    kind = ParticleKind.BUBBLE,
                ),
            )
        }

        // Extra fiery embers for meteors
        if (weapon == WeaponType.METEOR || weapon == WeaponType.METEOR_SHOWER) {
            repeat(if (weapon == WeaponType.METEOR) 28 else 12) {
                val angle = -PI.toFloat() * random.nextFloat()
                val spd = 220f + random.nextFloat() * 440f
                particles.add(
                    WaterParticle(
                        x = p.x + (random.nextFloat() - 0.5f) * 30f,
                        y = surfaceY - 8f,
                        vx = cos(angle) * spd,
                        vy = sin(angle) * spd,
                        radius = 4f + random.nextFloat() * 4.5f,
                        life = 0.65f + random.nextFloat() * 0.45f,
                        maxLife = 1.1f,
                        kind = ParticleKind.FIRE_EMBER,
                    ),
                )
            }
        }

        addCameraTrauma(weapon.cameraShake)
    }

    private fun detonateUnderwaterGeyser(p: ActiveProjectile) {
        val weapon = p.weapon
        val surfaceY = surfaceYAtWorldX(p.x)
        val centerIdx = ((p.x / COLUMN_SPACING) - baseWorldIndex).toInt()
        val radius = weapon.craterRadius
        val span = (radius * 2.1f / COLUMN_SPACING).toInt() + 4

        // Massive upward water geyser eruption
        for (i in (centerIdx - span)..(centerIdx + span)) {
            if (i in 0 until NUM_COLUMNS) {
                val dx = columnWorldX(i) - p.x
                val norm = abs(dx) / radius
                if (norm < 2.1f) {
                    val core = exp(-norm * norm * 1.5f)
                    val trough = exp(-((norm - 1.15f) * (norm - 1.15f)) * 4.2f)
                    heights[i] = (heights[i] - 110f * core + 48f * trough).coerceIn(-MAX_DISPLACEMENT, MAX_DISPLACEMENT)
                    velocities[i] += -68f * core + 34f * trough
                    foam[i] = min(1f, foam[i] + core)
                }
            }
        }

        shockwaves.add(
            ShockwaveEffect(
                x = p.x,
                y = p.y,
                radius = 16f,
                maxRadius = weapon.blastRadius * 1.05f,
                speed = 720f,
                power = weapon.shockwavePower,
                kind = ShockwaveKind.UNDERWATER_PULSE,
            ),
        )
        shockwaves.add(
            ShockwaveEffect(
                x = p.x,
                y = surfaceY,
                radius = 24f,
                maxRadius = weapon.blastRadius * 0.85f,
                speed = 640f,
                power = weapon.shockwavePower * 0.85f,
                kind = ShockwaveKind.AIR_BLAST,
            ),
        )

        flashes.add(
            ImpactFlash(
                x = p.x,
                y = p.y,
                maxRadius = weapon.blastRadius * 0.45f,
                duration = 0.24f,
                isWarm = true,
            ),
        )

        // Towering vertical geyser droplets
        repeat(85) {
            val angle = -PI.toFloat() * 0.5f + (random.nextFloat() - 0.5f) * 0.56f
            val spd = 420f + random.nextFloat() * 580f
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * 56f,
                    y = surfaceY,
                    vx = cos(angle) * spd,
                    vy = sin(angle) * spd,
                    radius = 4f + random.nextFloat() * 6.5f,
                    life = 1.9f + random.nextFloat() * 0.8f,
                    maxLife = 2.7f,
                    kind = ParticleKind.DROPLET,
                ),
            )
        }

        repeat(42) {
            particles.add(
                WaterParticle(
                    x = p.x + (random.nextFloat() - 0.5f) * 90f,
                    y = p.y + (random.nextFloat() - 0.5f) * 50f,
                    vx = (random.nextFloat() - 0.5f) * 140f,
                    vy = -90f - random.nextFloat() * 140f,
                    radius = 4f + random.nextFloat() * 7f,
                    life = 1.8f,
                    maxLife = 1.8f,
                    kind = ParticleKind.BUBBLE,
                ),
            )
        }

        addCameraTrauma(weapon.cameraShake)
    }

    private fun stepShockwaves(dt: Float) {
        val it = shockwaves.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.radius += s.speed * dt
            val progress = (s.radius / s.maxRadius).coerceIn(0f, 1f)
            s.alpha = (1f - progress) * (1f - progress)
            if (s.radius >= s.maxRadius) {
                it.remove()
            }
        }
    }

    private fun stepFlashes(dt: Float) {
        val it = flashes.iterator()
        while (it.hasNext()) {
            val f = it.next()
            f.age += dt
            if (f.age >= f.duration) {
                it.remove()
            }
        }
    }

    private fun stepParticles(dt: Float) {
        val wind = weatherMode.windBias
        val it = particles.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life -= dt
            if (p.life <= 0f) {
                it.remove()
                continue
            }
            when (p.kind) {
                ParticleKind.DROPLET -> {
                    p.vy += GRAVITY * dt
                    p.vx += wind * 0.22f * dt
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    val surfY = surfaceYAtWorldX(p.x)
                    if (p.vy > 80f && p.y >= surfY) {
                        if (!p.bounceRippleDone) {
                            p.bounceRippleDone = true
                            val idx = ((p.x / COLUMN_SPACING) - baseWorldIndex).toInt()
                            if (idx in 0 until NUM_COLUMNS) {
                                velocities[idx] += 2.2f
                                foam[idx] = min(1f, foam[idx] + 0.14f)
                            }
                        }
                        it.remove()
                    }
                }

                ParticleKind.MIST -> {
                    p.vx = p.vx * (1f - 1.8f * dt).coerceAtLeast(0f) + wind * 0.45f * dt
                    p.vy = p.vy * (1f - 1.6f * dt).coerceAtLeast(0f) - 18f * dt
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.radius += 24f * dt
                }

                ParticleKind.FIRE_EMBER -> {
                    p.vy += GRAVITY * 0.35f * dt
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    if (p.y >= surfaceYAtWorldX(p.x)) {
                        it.remove()
                    }
                }

                ParticleKind.BUBBLE -> {
                    p.vx += sin(simulationTime * 6f + p.y * 0.05f) * 45f * dt
                    p.vy -= 45f * dt
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    val surfY = surfaceYAtWorldX(p.x)
                    if (p.y <= surfY + 3f) {
                        val idx = ((p.x / COLUMN_SPACING) - baseWorldIndex).toInt()
                        if (idx in 0 until NUM_COLUMNS) {
                            foam[idx] = min(1f, foam[idx] + 0.08f)
                        }
                        it.remove()
                    }
                }

                ParticleKind.SMOKE -> {
                    p.vx += wind * 0.35f * dt
                    p.vy -= 22f * dt
                    p.x += p.vx * dt
                    p.y += p.vy * dt
                    p.radius += 12f * dt
                }
            }
        }
        // Hard cap for smooth mobile frame times
        if (particles.size > 680) {
            particles.subList(0, particles.size - 680).clear()
        }
    }

    private fun stepAtmosphere(realDt: Float, simDt: Float) {
        // Camera shake decay
        if (shakeTrauma > 0.05f) {
            cameraShakeX = (random.nextFloat() - 0.5f) * 2f * shakeTrauma
            cameraShakeY = (random.nextFloat() - 0.5f) * 2f * shakeTrauma
            shakeTrauma = max(0f, shakeTrauma - realDt * 42f)
        } else {
            shakeTrauma = 0f
            cameraShakeX = 0f
            cameraShakeY = 0f
        }

        // Storm rain & lightning
        if (weatherMode == WeatherMode.STORM) {
            val targetDrops = 110
            while (rainDrops.size < targetDrops) {
                rainDrops.add(
                    RainDrop(
                        x = cameraX + random.nextFloat() * viewportWorldWidth,
                        y = random.nextFloat() * SEA_LEVEL_Y,
                        length = 16f + random.nextFloat() * 18f,
                        speed = 920f + random.nextFloat() * 340f,
                    ),
                )
            }
            val it = rainDrops.iterator()
            while (it.hasNext()) {
                val r = it.next()
                r.x += weatherMode.windBias * 2.1f * simDt
                r.y += r.speed * simDt
                if (r.y >= SEA_LEVEL_Y + 20f) {
                    r.y = -20f - random.nextFloat() * 100f
                    r.x = cameraX + random.nextFloat() * (viewportWorldWidth + 320f)
                }
            }

            lightningTimer -= realDt
            if (lightningTimer <= 0f) {
                lightningFlash = 0.85f
                lightningOriginX = cameraX + viewportWorldWidth * (0.2f + random.nextFloat() * 0.6f)
                lightningTimer = 2.8f + random.nextFloat() * 5.2f
            }
        } else {
            if (rainDrops.isNotEmpty()) rainDrops.clear()
        }

        if (lightningFlash > 0f) {
            lightningFlash = max(0f, lightningFlash - realDt * 3.1f)
        }
    }

    private fun addCameraTrauma(amount: Float) {
        shakeTrauma = min(34f, max(shakeTrauma, amount) + amount * 0.25f)
    }

    private fun updatePeakTelemetry() {
        var maxAmp = 0f
        val startWorld = cameraX - 100f
        val endWorld = cameraX + viewportWorldWidth + 100f
        val startIdx = ((startWorld / COLUMN_SPACING) - baseWorldIndex).toInt().coerceIn(0, NUM_COLUMNS - 1)
        val endIdx = ((endWorld / COLUMN_SPACING) - baseWorldIndex).toInt().coerceIn(0, NUM_COLUMNS - 1)
        for (i in startIdx..endIdx) {
            val amp = abs(heights[i] + ambientWaveOffset(columnWorldX(i), simulationTime))
            if (amp > maxAmp) maxAmp = amp
        }
        peakWaveMeters = maxAmp / PIXELS_PER_METER
    }
}
