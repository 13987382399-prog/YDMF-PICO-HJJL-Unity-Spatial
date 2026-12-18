package com.yidianmofa.starpool.underwater.v3

import kotlin.math.sqrt
import org.junit.Assert.*
import org.junit.Test

class OceanDynamics15Test {
    @Test fun whaleFitsInsideWaterAndClearsTheRidgeForAFullOrbit() {
        val dir = OceanDirector15()
        dir.cueWhalePass()
        val w = dir.whale
        // Sampled radius of the skinned 14x whale is 9.34 m including fins.
        val radius = 9.5f
        var rolledLeft = false
        var rolledRight = false
        var returned = false
        repeat(260 * 30) { frame ->
            dir.advance(1f / 30f, 0f, 0f, 0f)
            assertTrue(sqrt(w.x*w.x + w.y*w.y + w.z*w.z) + radius < OceanDirector15.DOME_RADIUS)
            assertTrue(w.y + radius < OceanDirector15.SURFACE_HEIGHT)
            // The lateral reach is 6.21 m. Account for yaw at the edges.
            val front = 6.3f + 9.3f*kotlin.math.abs(kotlin.math.sin(w.yaw))
            assertTrue("rock clearance at $frame", w.z + minOf(radius, front) < -20.44f)
            if (w.bank < -3f) rolledLeft = true
            if (w.bank > 3f) rolledRight = true
            if (frame > 4500 && w.x < 0f && w.z > -32f) returned = true
        }
        assertTrue(rolledLeft && rolledRight && returned)
    }

    @Test fun whaleCrossesOnceAndTurnsOffStage() {
        val dir = OceanDirector15()
        dir.cueWhalePass()
        val w = dir.whale
        var crossings = 0
        var previous = w.x
        assertTrue(dir.whalePlaybackSpeed in 0.85f..0.98f)
        repeat(70 * 60) { tick ->
            dir.advance(1f / 60f,0f,0f,0f)
            if (previous < 0f && w.x >= 0f) {
                crossings++
                assertTrue(tick / 60 in 17..22)
            }
            assertTrue(kotlin.math.abs(w.x - previous) < 0.019f)
            if (w.vx < 0f) assertTrue(w.z < -38f)
            assertTrue(w.vx*kotlin.math.cos(w.yaw)-w.vz*kotlin.math.sin(w.yaw) > 0.5f)
            previous = w.x
        }
        assertEquals(1,crossings)
    }

    @Test
    fun waterMediumFieldAndReefProfile() {
        val c0 = OceanMediumField15.currentAt(0.5f, 2.4f, -6.0f, 0f)
        val c1 = OceanMediumField15.currentAt(0.5f, 2.4f, -6.0f, 4.0f)
        assertTrue(c0.x.isFinite() && c0.y.isFinite() && c0.z.isFinite())
        assertTrue(c0.x != c1.x)
        // Left basalt wall stands above mid shelf, which stands well above abyssal drop-off
        assertTrue(OceanMediumField15.reefClearanceY(-2.2f, -3.5f) > OceanMediumField15.reefClearanceY(-0.5f, -5.0f))
        assertTrue(OceanMediumField15.reefClearanceY(-0.5f, -5.0f) > OceanMediumField15.reefClearanceY(2.8f, -9.0f))
    }

    @Test
    fun fluidBoidsIndividualDiversitySeparationClearanceAndRhythm() {
        for (hz in listOf(25f, 60f, 90f)) {
            val dt = 1f / hz
            val sim = FluidBoids15()
            val initPos = sim.boids.map { Triple(it.x, it.y, it.z) }
            val initPairDist = dist3(sim.boids[0], sim.boids[5])
            var laterPairDist = initPairDist
            val yaws = DoubleArray(sim.boids.size)
            val steps = (60f / dt).toInt()
            for (step in 1..steps) {
                val depth = if (step % 500 in 120..300) 3.2f else 0.0f
                sim.advance(dt, 0f, depth)
                for (b in sim.boids) {
                    assertTrue(b.x.isFinite() && b.y.isFinite() && b.z.isFinite())
                    assertTrue(b.yaw.isFinite() && b.pitch.isFinite() && b.bank.isFinite())
                    assertTrue("Boid ${b.id} respects reef clearance", b.y >= OceanMediumField15.reefClearanceY(b.x, b.z) + 0.10f)
                }
                if (hz == 60f && step == 1800) {
                    laterPairDist = dist3(sim.boids[0], sim.boids[5])
                    for (i in sim.boids.indices) yaws[i] = sim.boids[i].yaw.toDouble()
                    var minSep = Float.MAX_VALUE
                    for (i in sim.boids.indices) {
                        for (j in i + 1 until sim.boids.size) {
                            minSep = minOf(minSep, dist3(sim.boids[i], sim.boids[j]))
                        }
                    }
                    assertTrue("Minimum separation maintained, got $minSep", minSep > 0.16f)
                }
            }
            if (hz == 60f) {
                // Non-rigid proof: inter-boid spacing actually changes & yaws show real diversity
                assertTrue("Inter-boid distance must deform organically, delta=${kotlin.math.abs(laterPairDist - initPairDist)}", kotlin.math.abs(laterPairDist - initPairDist) > 0.08f)
                val meanYaw = yaws.average()
                val yawVar = yaws.sumOf { (it - meanYaw) * (it - meanYaw) } / yaws.size
                assertTrue("Expected non-lockstep heading diversity across 32 boids, var=$yawVar", yawVar > 0.03)
                val netDrift = sim.boids.indices.sumOf { i ->
                    val dx = sim.boids[i].x - initPos[i].first
                    val dy = sim.boids[i].y - initPos[i].second
                    val dz = sim.boids[i].z - initPos[i].third
                    sqrt((dx * dx + dy * dy + dz * dz).toDouble())
                } / sim.boids.size
                assertTrue("Expected real flock swimming progress, avg=$netDrift", netDrift > 0.6)
            }
        }
    }

    @Test
    fun directorBreathingRoomEncounterAndClearance() {
        val dir = OceanDirector15()
        // Spatial breathing room: turtle, manta, and both jellies do NOT crowd the entry frame together
        val tmDx = dir.turtle.x - dir.manta.x; val tmDz = dir.turtle.z - dir.manta.z
        assertTrue("Turtle & manta spaced at entry", sqrt(tmDx * tmDx + tmDz * tmDz) > 4.5f)
        val jjDx = dir.jellies[0].x - dir.jellies[1].x; val jjDz = dir.jellies[0].z - dir.jellies[1].z
        assertTrue("Jellyfish spaced cleanly", sqrt(jjDx * jjDx + jjDz * jjDz) > 4.0f)

        assertEquals("CRUISE", dir.turtle.state)
        val speeds = mutableListOf<Float>()
        repeat(350) { idx ->
            dir.advance(0.05f, 0f, 0f, 0f)
            if (idx > 20) speeds.add(dir.turtle.lastSpeed)
        }
        val spread = (speeds.maxOrNull() ?: 0f) - (speeds.minOrNull() ?: 0f)
        assertTrue("Expected stroke-and-glide speed variation, got $spread", spread > 0.10f)

        val encDir = OceanDirector15()
        repeat(30) { encDir.advance(0.05f, 0f, 4.0f, 0f) }
        assertTrue("Expected turtle encounter", encDir.turtle.encounters >= 1)
        assertEquals("CURIOUS", encDir.turtle.state)
        repeat(50) { encDir.advance(0.05f, 0f, 4.0f, 0f) }
        assertEquals("GLIDE_PAST", encDir.turtle.state)
        repeat(260) { encDir.advance(0.05f, 0f, 0.0f, 0f) }
        assertEquals("CRUISE", encDir.turtle.state)
        assertTrue(encDir.turtle.armed)

        val dyn = OceanDirector15()
        val whaleStartX = dyn.whale.x
        val whaleStartZ = dyn.whale.z
        repeat(240) {
            dyn.advance(0.05f, -0.5f, 4.2f, 0f)
            val dx = dyn.manta.x - 0.5f
            val dz = dyn.manta.z + 4.2f
            assertTrue("Manta kept personal space", sqrt(dx * dx + dz * dz) > 1.85f)
            assertTrue("Whale stays in wide abyss oval", dyn.whale.z in -31f..-28.99f)
            assertTrue("Whale bend bounded", kotlin.math.abs(dyn.whale.bend) < 0.25f)
        }
        val wdx = dyn.whale.x - whaleStartX
        val wdz = dyn.whale.z - whaleStartZ
        assertTrue("Whale swims steadily across open water", sqrt(wdx * wdx + wdz * wdz) > 7.0f)
        assertEquals("SWOOP_PASS", dyn.manta.state)

        val baseY = dyn.jellies[0].y
        repeat(40) { dyn.advance(0.05f, 0f, 0f, 1.0f) }
        assertTrue("Tap boosts hero jellyfish", dyn.jellies[0].y > baseY + 0.08f)
        assertTrue(dyn.plumes.all { it.radius in 0f..0.03f && it.y.isFinite() })

        dyn.triggerTurtleCuriosity()
        assertEquals("CURIOUS", dyn.turtle.state)
    }

    @Test
    fun starPoolDualSceneNavigationAndInteractions() {
        val s = StarPoolSession()
        assertEquals(StarPoolChapter.SHALLOW_REEF, s.chapter)
        assertTrue(s.hudVisible)
        assertFalse(s.muted)

        // Advance forward across shallow reef (0.2m x 3 steps = 0.6m); 4th step enters DEEP_OCEAN naturally
        assertFalse(s.stepSwim(0, 1))
        assertFalse(s.stepSwim(0, 1))
        assertFalse(s.stepSwim(0, 1))
        assertEquals(0.6f, s.shallowSwim.targetZ, 0.001f)
        assertEquals(StarPoolChapter.SHALLOW_REEF, s.chapter)

        assertTrue("Expected swim-through transition to DEEP_OCEAN", s.stepSwim(0, 1))
        assertEquals(StarPoolChapter.DEEP_OCEAN, s.chapter)
        assertEquals("swim_portal", s.lastSwitchReason)
        assertTrue(s.consumeAudioCue())
        assertFalse(s.consumeAudioCue())

        // Stepping back at DEEP_OCEAN entry returns cleanly to SHALLOW_REEF
        assertTrue("Expected swim-back transition to SHALLOW_REEF", s.stepSwim(0, -1))
        assertEquals(StarPoolChapter.SHALLOW_REEF, s.chapter)
        assertEquals("swim_return", s.lastSwitchReason)

        // Direct toggle, eco-pulse envelope, HUD & mute switches
        assertEquals(StarPoolChapter.DEEP_OCEAN, s.toggleChapter("hud"))
        val t0 = 10_000_000_000L
        assertTrue(s.triggerEcoPulse(t0, "hud_pulse"))
        assertTrue(s.ecoPulseEnvelope(t0 + 600_000_000L) > 0.8f)
        assertEquals(0f, s.ecoPulseEnvelope(t0 + 3_000_000_000L), 0.001f)
        assertFalse(s.toggleHud())
        assertTrue(s.toggleHud())
        assertTrue(s.toggleMute())
    }

    @Test
    fun fishCatchDragScatterAndMantaReaction() {
        val sim = FluidBoids15()
        val f0 = sim.boids[0]
        val startFreq = f0.swimFreq

        // Scatter pushes nearby fish into rapid burst swim
        val scared = sim.scatterFrom(f0.x, f0.y, f0.z, radius = 3.2f)
        assertTrue("Expected school scatter reaction", scared >= 2)
        assertTrue("Expected boosted escape swim frequency", f0.swimFreq > startFreq + 3.0f)

        // Interactive catch + orbital drag + release
        val actCatch = sim.interactBoid(0, 0.35f, 2.05f, -4.0f)
        assertEquals("caught", actCatch)
        assertNotNull(sim.caughtBoid())
        sim.dragCaughtBoid(0.25f, 0.15f, -0.35f)
        val bxBefore = f0.x
        repeat(45) { sim.advance(0.04f, 0f, 1.8f) }
        assertTrue("Caught fish orbits actively around target", kotlin.math.abs(f0.x - bxBefore) > 0.04f || sim.catchTimer > 0f)
        assertEquals("released", sim.interactBoid(0, 0.35f, 2.05f, -4.0f))
        assertNull(sim.caughtBoid())

        val dir = OceanDirector15()
        dir.triggerMantaSwoop()
        assertEquals("SWOOP_PASS", dir.manta.state)
        dir.triggerWhaleSong()
        dir.advance(0.2f, 0f, 0f, 0f)
        assertTrue(dir.whale.pitch.isFinite())
    }

    @Test
    fun dualTrackCrossfadeAndOpticalFocusCurves() {
        val (s0, d0) = OceanAudio15.computeChapterCrossfade(0f)
        val (sMid, dMid) = OceanAudio15.computeChapterCrossfade(0.5f)
        val (s1, d1) = OceanAudio15.computeChapterCrossfade(1f)
        assertEquals(1f, s0, 0.001f)
        assertEquals(0f, d0, 0.001f)
        assertEquals(1f, sMid * sMid + dMid * dMid, 0.002f)
        assertEquals(0f, s1, 0.001f)
        assertEquals(1f, d1, 0.001f)

        val near = OceanAudio15.computeOpticalFocusSoftness(2.5f)
        val edgeNear = OceanAudio15.computeOpticalFocusSoftness(3.8f)
        val mid = OceanAudio15.computeOpticalFocusSoftness(9.8f)
        val far = OceanAudio15.computeOpticalFocusSoftness(18.0f)
        assertEquals(0f, near, 0.0001f)
        assertEquals(0f, edgeNear, 0.0001f)
        assertTrue(mid in 0.4f..0.6f)
        assertEquals(1f, far, 0.0001f)
    }

    private fun dist3(a: FluidBoids15.Boid, b: FluidBoids15.Boid): Float {
        val dx = a.x - b.x; val dy = a.y - b.y; val dz = a.z - b.z
        return sqrt(dx * dx + dy * dy + dz * dz)
    }
}
