package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReefMotionV3Test {
    @Test fun identicalReplayAtDifferentFrameRates() {
        val poses = listOf(30, 60, 72, 90, 120).map { rate ->
            val sim = ReefMotionV3(10)
            repeat(rate * 30) { sim.advance(1f / rate) }
            sim.fish.flatMap { listOf(it.x, it.y, it.z, it.yaw, it.pitch, it.beat) }
        }
        for (pose in poses) assertEquals(poses.first(), pose)
    }

    @Test fun badInputsDoNotAdvanceOrTeleport() {
        val sim = ReefMotionV3(10)
        val x = sim.fish.map { it.x }
        for (dt in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY, 0.001f)) sim.advance(dt)
        assertEquals(x, sim.fish.map { it.x })
        sim.advance(63f)
        for (a in sim.fish) assertTrue(abs(a.x - x[a.id]) < 0.091f)
    }

    @Test fun staggeredTurnsAndGlides() {
        val sim = ReefMotionV3(10)
        val first = FloatArray(10)
        val second = FloatArray(10)
        val peak = FloatArray(10)
        val coast = FloatArray(10) { 1f }
        var minGap = 99f
        var smallestX = 100f; var largestX = -100f
        var minY = 100f; var maxY = -100f
        var minZ = 100f; var maxZ = -100f
        var visible = 0
        var frontal = 0
        for (k in 1..7200) {
            sim.advance(1f / 120f)
            var broad = 0
            for (a in sim.fish) {
                if (k < 1560 && k%60 == 0) {
                    if (a.x < -a.z * 0.82f && a.y > 0.65f) visible++
                    if (abs(cos(a.yaw)) > 0.5f) broad++
                }
                if (k < 1200) {
                    peak[a.id] = max(peak[a.id], a.speed)
                    coast[a.id] = min(coast[a.id], a.speed)
                }
                if (first[a.id] == 0f && a.vx > 0f) first[a.id] = k / 120f
                if (second[a.id] == 0f && first[a.id] > 0 && a.vx < -0.1f) second[a.id] = k / 120f
                smallestX = min(smallestX, a.x); largestX = max(largestX, a.x)
                minY = min(minY, a.y); maxY = max(maxY, a.y)
                minZ = min(minZ, a.z); maxZ = max(maxZ, a.z)
                for (b in sim.fish) if (a.id < b.id) {
                    val x=a.x-b.x; val y=a.y-b.y; val z=a.z-b.z
                    minGap = min(minGap, sqrt(x*x+y*y+z*z))
                }
            }
            if (k < 1560 && k%60 == 0) frontal = max(frontal, 10-broad)
        }
        println("first turns: ${first.toList()} second turns: ${second.toList()}")
        println("speed: ${peak.toList()} / ${coast.toList()}")
        println("minGap=$minGap x=$smallestX..$largestX y=$minY..$maxY z=$minZ..$maxZ onScreen=$visible/250 maxEndOn=$frontal")
        assertTrue(first.all { it > 0 && it < 12f })
        assertTrue(first.sorted()[7] - first.sorted()[2] > 0.4f)
        assertTrue(peak.indices.all { peak[it] > 1.8f * coast[it] })
        assertTrue(minGap > 0.20f)
        assertTrue(visible >= 220)
    }

    @Test fun movementAndTailPhaseAreContinuous() {
        val sim = ReefMotionV3(10)
        val tau = (2.0 * PI).toFloat()
        for (k in 1..14400) {
            val old = sim.fish.map { it.copyPose() }
            sim.advance(1f / 120f)
            for (a in sim.fish) {
                val p = old[a.id]
                val phaseStep = (a.beat - p[0] + tau) % tau
                assertEquals(a.frequency / 120f, phaseStep, 0.000002f)
                assertTrue(phaseStep in 0.001f..0.18f)
                val turn = atan2(sin(a.yaw-p[1]), cos(a.yaw-p[1]))
                assertTrue(abs(turn) < 0.022f)
                assertEquals(a.yawRate / 120f, turn, 0.000002f)
                assertTrue(a.speed in 0.11f..0.85f && abs(a.bend)<1.36f)
                assertEquals(a.vx, (a.x-p[2])*120f, 0.00008f)
                assertEquals(a.vy, (a.y-p[3])*120f, 0.00008f)
                assertEquals(a.vz, (a.z-p[4])*120f, 0.00008f)
            }
        }
    }

    private fun ReefFishV3.copyPose() = floatArrayOf(beat,yaw,x,y,z)
}
