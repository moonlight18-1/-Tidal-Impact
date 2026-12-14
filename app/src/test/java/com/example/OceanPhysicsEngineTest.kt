package com.example

import com.example.physics.OceanPhysicsEngine
import com.example.physics.WeaponType
import com.example.physics.WeatherMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OceanPhysicsEngineTest {

    @Test
    fun meteorDrop_createsCraterShockwaveAndParticles() {
        val engine = OceanPhysicsEngine()
        engine.triggerDropAt(worldX = 600f, tapWorldY = 200f, weapon = WeaponType.METEOR)
        assertTrue(engine.projectiles.isNotEmpty())

        var sawShockwave = false
        var sawParticles = false
        var maxWaveMeters = 0f

        repeat(120) {
            engine.update(1f / 60f, slowMotion = false)
            if (engine.shockwaves.isNotEmpty()) sawShockwave = true
            if (engine.particles.isNotEmpty()) sawParticles = true
            if (engine.peakWaveMeters > maxWaveMeters) maxWaveMeters = engine.peakWaveMeters
        }

        assertTrue("Expected shockwave rings after impact", sawShockwave)
        assertTrue("Expected splash particles after impact", sawParticles)
        assertTrue("Expected elevated peak wave height", maxWaveMeters > 0.5f)
    }

    @Test
    fun siegeMortar_submergesBeforeUnderwaterDetonation() {
        val engine = OceanPhysicsEngine()
        engine.triggerDropAt(worldX = 500f, tapWorldY = 360f, weapon = WeaponType.SIEGE_MORTAR)

        var sawSubmerged = false
        var sawShockwave = false
        repeat(100) {
            engine.update(1f / 60f, slowMotion = false)
            if (engine.projectiles.any { it.submerged }) {
                sawSubmerged = true
            }
            if (engine.shockwaves.isNotEmpty()) {
                sawShockwave = true
            }
        }

        assertTrue("Mortar should enter submerged phase before exploding", sawSubmerged)
        assertTrue("Mortar detonation should generate shockwaves", sawShockwave)
    }

    @Test
    fun endlessPanning_shiftsWaveWindowWithoutCrash() {
        val engine = OceanPhysicsEngine()
        val initialBase = engine.baseWorldIndex
        engine.panBy(5500f)
        engine.update(1f / 60f, slowMotion = false)
        assertTrue(engine.baseWorldIndex > initialBase)

        engine.panBy(-12000f)
        engine.update(1f / 60f, slowMotion = false)
        assertTrue(engine.baseWorldIndex < initialBase)

        val y = engine.surfaceYAtWorldX(engine.cameraX + 400f)
        assertTrue(y.isFinite())
    }

    @Test
    fun calmSea_clearsProjectilesAndResetsStormRainOnSunny() {
        val engine = OceanPhysicsEngine()
        engine.weatherMode = WeatherMode.STORM
        repeat(10) { engine.update(1f / 60f, slowMotion = false) }
        assertTrue(engine.rainDrops.isNotEmpty())

        engine.weatherMode = WeatherMode.SUNNY
        engine.calmSea()
        engine.update(1f / 60f, slowMotion = false)
        assertEquals(0, engine.rainDrops.size)
        assertEquals(0, engine.projectiles.size)
        assertEquals(0, engine.shockwaves.size)
    }
}
