package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class JourneyV3Test {
    private val dt = 1f / 72f

    private fun checkTransition(d: DepthTransitionV3.Direction, outSign: Float) {
        val tr = DepthTransitionV3()
        tr.start(d)
        var swaps = 0
        var last = 0f
        var t = 0f
        while (tr.active && t < 30f) {
            val swap = tr.tick(dt)
            t += dt
            if (swap) {
                swaps++
                assertEquals("swap only when fully covered", 1f, tr.veil, 1e-3f)
            } else {
                val v = abs(tr.offsetY - last) / dt
                // 看得清的时候移动要慢
                if (tr.veil < 0.5f) assertTrue("visible speed $v", v < 0.45f)
            }
            if (swaps == 0) assertTrue(tr.offsetY * outSign >= 0f) else assertTrue(tr.offsetY * outSign <= 1e-4f)
            assertTrue(abs(tr.offsetY) <= DepthTransitionV3.TRAVEL_METERS + 1e-3f)
            last = tr.offsetY
        }
        assertEquals(1, swaps)
        assertEquals(DepthTransitionV3.totalSec(d), t, 0.05f)
        assertEquals(0f, tr.veil, 0f)
        assertEquals(0f, tr.offsetY, 0f)
    }

    @Test fun sinkingMovesTheOldSceneUp() = checkTransition(DepthTransitionV3.Direction.SINK, 1f)
    @Test fun risingMovesTheOldSceneDown() = checkTransition(DepthTransitionV3.Direction.RISE, -1f)

    @Test
    fun stillnessEndsByItself() {
        val s = StillnessV3()
        assertFalse(s.active)
        s.begin()
        var t = 0f
        var whisper = false
        while (s.active && t < 30f) { s.tick(dt); whisper = whisper || s.showWhisper; t += dt }
        assertTrue(whisper)
        assertEquals(StillnessV3.STILL_SEC, t, 0.05f)
    }

    @Test
    fun forwardButtonStaysAwayWhileHandsWorkAndReturnsWhenTheyDoNot() {
        val g = ForwardButtonGateV3()
        assertTrue(g.showButton)
        fun run(sec: Float, hands: Boolean, canSwim: Boolean = true) {
            var t = 0f
            while (t < sec) { g.tick(dt, hands, false, canSwim); t += dt }
        }
        run(5f, true); assertFalse(g.showButton)
        run(20f, true, canSwim = false); assertFalse(g.showButton)
        run(6f, true); assertTrue(g.showButton)
        g.tick(dt, true, true, true); assertFalse(g.showButton)
        run(1f, false); assertFalse(g.showButton)
        run(3f, false); assertTrue(g.showButton)
    }

    @Test
    fun fluidGlideEasesInAndOutWithoutOvershoot() {
        val s = SwimStepV3().apply { fluid = true; stepMeters = 0.4f; maxForward = 6 }
        s.step(0, 1)
        s.advance(dt)
        val first = s.z / dt
        var peak = 0f
        var last = s.z
        var t = 0f
        while (!s.idle && t < 10f) {
            s.advance(dt); t += dt
            peak = maxOf(peak, (s.z - last) / dt)
            assertTrue(s.z >= last - 1e-5f && s.z <= 0.4005f)
            last = s.z
        }
        assertTrue(s.idle)
        assertEquals(0.4f, s.z, 1e-5f)
        assertTrue(first < peak * 0.4f)
        assertTrue(t in 1.2f..5f)
    }

    @Test
    fun fluidSpeedIsCapped() {
        val s = SwimStepV3().apply { fluid = true; stepMeters = 0.4f; maxForward = 6 }
        s.push(10f, 2.4f)
        assertEquals(2.4f, s.targetZ, 1e-4f)
        s.following = true
        var last = 0f
        repeat(400) {
            s.advance(dt)
            assertTrue((s.z - last) / dt <= SwimStepV3.MAX_FLUID_SPEED + 0.01f)
            last = s.z
        }
    }

    /** 用模拟的双手动作走完整段：划到光球前停住，再划一下才沉下去；深水停在光之人形前 */
    @Test
    fun handStrokesCarryTheWholeJourney() {
        val session = StarPoolSession().apply { configureJourney(EndingSequenceV3.ARRIVE_Z) }
        val d = PalmStrokeDetectorV3()
        fun stroke(): Boolean {
            var crossed = false
            fun frames(speed: Float, sec: Float) {
                var t = 0f
                while (t < sec) {
                    val fired = d.feed(dt, speed * dt, speed * dt)
                    if (session.handStroke(d.drive + d.glide, d.pulling, fired)) crossed = true
                    session.activeSwim.advance(dt)
                    t += dt
                }
            }
            frames(-0.9f, 0.45f); frames(0f, 0.2f); frames(0.8f, 0.5f)
            return crossed
        }
        var n = 0
        while (session.shallowSwim.targetZ < session.shallowPortalZ) { assertFalse(stroke()); n++; assertTrue(n < 15) }
        assertTrue("shallow strokes $n", n in 4..8)
        assertEquals(StarPoolChapter.SHALLOW_REEF, session.chapter)
        assertTrue(stroke())
        assertEquals(StarPoolChapter.DEEP_OCEAN, session.chapter)

        session.inputLocked = true
        val before = session.deepSwim.targetZ
        repeat(2) { assertFalse(stroke()) }
        assertEquals(before, session.deepSwim.targetZ, 1e-4f)
        session.inputLocked = false

        repeat(40) { assertFalse(stroke()) }
        assertEquals(EndingSequenceV3.ARRIVE_Z, session.deepSwim.targetZ, 1e-3f)
        assertTrue(session.deepSwim.z > EndingSequenceV3.ARRIVE_Z - 0.05f)

        session.inputLocked = true
        session.surface()
        assertEquals(StarPoolChapter.SHALLOW_REEF, session.chapter)
        assertEquals(0f, session.shallowSwim.z, 0f)
    }
}
