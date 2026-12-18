package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EndingV3Test {
    private val dt = 1f / 72f
    private val arriveZ = EndingSequenceV3.ARRIVE_Z
    private val approachZ = (EndingSequenceV3.APPEAR_Z + EndingSequenceV3.ARRIVE_Z) * 0.5f
    private val entryZ = EndingSequenceV3.APPEAR_Z * 0.5f

    private fun run(seq: EndingSequenceV3, seconds: Float, inDeep: Boolean, z: Float): List<EndingEvent> {
        val events = ArrayList<EndingEvent>()
        var t = 0f
        while (t < seconds) {
            seq.tick(dt, inDeep, z, false)?.let { events.add(it) }
            t += dt
        }
        return events
    }

    @Test
    fun staysIdleOutsideDeepChapterOrNearEntry() {
        val seq = EndingSequenceV3()
        run(seq, 5f, inDeep = false, z = arriveZ)
        assertEquals(EndingPhase.IDLE, seq.phase)
        assertEquals(0f, seq.presence, 1e-4f)
        run(seq, 5f, inDeep = true, z = entryZ)
        assertEquals(EndingPhase.IDLE, seq.phase)
        assertFalse(seq.locksInput)
    }

    @Test
    fun lightBeingFadesInOnApproachAndDwellStartsHealing() {
        val seq = EndingSequenceV3()
        run(seq, 2f, inDeep = true, z = approachZ)
        assertEquals(EndingPhase.APPROACH, seq.phase)
        assertTrue(seq.presence > 0.3f)

        val events = run(seq, EndingSequenceV3.DWELL_SEC + 0.2f, inDeep = true, z = arriveZ)
        assertEquals(listOf(EndingEvent.ARRIVED, EndingEvent.HEALING_STARTED), events)
        assertEquals(EndingPhase.HEALING, seq.phase)
        assertTrue(seq.locksInput)
        assertEquals(EndingSequenceV3.LINES[0], seq.lineText)
    }

    @Test
    fun swimmingBackBeforeDwellCompletesCancelsArrival() {
        val seq = EndingSequenceV3()
        run(seq, 1.5f, inDeep = true, z = arriveZ)
        assertEquals(EndingPhase.ARRIVED, seq.phase)
        run(seq, 0.5f, inDeep = true, z = approachZ)
        assertEquals(EndingPhase.APPROACH, seq.phase)
        assertEquals(0f, seq.dwellProgress, 1e-4f)
        // 重新抵达要从头计时
        run(seq, 2.5f, inDeep = true, z = arriveZ)
        assertEquals(EndingPhase.ARRIVED, seq.phase)
    }

    @Test
    fun tapOnLightBeingSkipsTheDwell() {
        val seq = EndingSequenceV3()
        run(seq, 1.0f, inDeep = true, z = arriveZ)
        assertEquals(EndingPhase.ARRIVED, seq.phase)
        assertEquals(EndingEvent.HEALING_STARTED, seq.tick(dt, true, arriveZ, true))
    }

    @Test
    fun fourLinesAtTheLightBeingThenTheLastLineWhileRisingThenBackInTheShallows() {
        val seq = EndingSequenceV3()
        run(seq, EndingSequenceV3.DWELL_SEC + 0.5f, inDeep = true, z = arriveZ)
        assertEquals(EndingPhase.HEALING, seq.phase)

        // 开始后即使回到别处也会走完
        val perLine = EndingSequenceV3.LINE_FADE_SEC * 2 + EndingSequenceV3.LINE_HOLD_SEC
        val events = run(seq, perLine * EndingSequenceV3.HEALING_LINES + 0.3f, inDeep = false, z = 0f)
        assertEquals(EndingSequenceV3.HEALING_LINES - 1, events.count { it == EndingEvent.LINE_STARTED })
        assertEquals(EndingEvent.RISE_STARTED, events.last())
        assertEquals(EndingPhase.RISING, seq.phase)
        assertEquals(EndingSequenceV3.LINES.last(), seq.lineText)

        val tail = run(seq, EndingSequenceV3.RISE_SEC + 0.2f, false, 0f)
        assertEquals(listOf(EndingEvent.ENDED), tail)
        assertNull(seq.lineText)
        assertEquals(0f, seq.presence, 1e-4f)
        assertTrue(seq.locksInput)
        // 先出标题，过一阵才出按钮
        run(seq, 3f, false, 0f)
        assertEquals(1f, seq.endTitleAlpha, 1e-3f)
        assertFalse(seq.showReplay)
        run(seq, EndingSequenceV3.REPLAY_DELAY_SEC, false, 0f)
        assertTrue(seq.showReplay)
    }

    @Test
    fun lastLineFinishesBeforeTheSceneIsFullyBright() {
        val line = EndingSequenceV3.LINE_FADE_SEC * 2 + EndingSequenceV3.RISE_LINE_HOLD_SEC
        assertTrue(line < DepthTransitionV3.outSec(DepthTransitionV3.Direction.RISE))
    }

    @Test
    fun resetReturnsToIdleForReplay() {
        val seq = EndingSequenceV3()
        run(seq, 40f, inDeep = true, z = arriveZ)
        assertEquals(EndingPhase.ENDED, seq.phase)
        seq.reset()
        assertEquals(EndingPhase.IDLE, seq.phase)
        assertFalse(seq.locksInput)
        assertEquals(0f, seq.bloom, 1e-4f)
        // 第二遍仍能走到字幕
        val events = run(seq, EndingSequenceV3.DWELL_SEC + 0.5f, inDeep = true, z = arriveZ)
        assertNotNull(events.firstOrNull { it == EndingEvent.HEALING_STARTED })
    }

    @Test
    fun sessionLockBlocksSwimAndChapterSwitchUntilRestart() {
        val session = StarPoolSession()
        session.switchTo(StarPoolChapter.DEEP_OCEAN, "test")
        repeat(7) { session.stepSwim(0, 1) }
        assertEquals(4.2f, session.deepSwim.targetZ, 1e-3f)

        session.inputLocked = true
        assertFalse(session.stepSwim(0, -1))
        assertEquals(4.2f, session.deepSwim.targetZ, 1e-3f)
        assertFalse(session.switchTo(StarPoolChapter.SHALLOW_REEF, "hud_button"))
        assertEquals(StarPoolChapter.DEEP_OCEAN, session.chapter)

        session.restart()
        assertFalse(session.inputLocked)
        assertEquals(StarPoolChapter.SHALLOW_REEF, session.chapter)
        assertEquals(0f, session.deepSwim.z, 1e-4f)
        assertEquals(0f, session.deepSwim.targetZ, 1e-4f)
        assertTrue(session.stepSwim(0, 1).not())
        assertEquals(0.2f, session.shallowSwim.targetZ, 1e-3f)
    }

    @Test
    fun journeyNeedsSwimmingUpToTheOrbThenSmallerStepsToTheLightBeing() {
        val session = StarPoolSession()
        session.configureJourney(EndingSequenceV3.ARRIVE_Z)
        // 浅滩：6 步游到光球前，第 7 步才穿过去
        repeat(6) { assertFalse(session.stepSwim(0, 1)) }
        assertEquals(2.4f, session.shallowSwim.targetZ, 1e-3f)
        assertEquals(StarPoolChapter.SHALLOW_REEF, session.chapter)
        assertTrue(session.stepSwim(0, 1))
        assertEquals(StarPoolChapter.DEEP_OCEAN, session.chapter)
        // 深水：每次 0.3 米，40 步抵达星光
        repeat(8) { session.stepSwim(0, 1) }
        assertEquals(2.4f, session.deepSwim.targetZ, 1e-3f)
        repeat(32) { session.stepSwim(0, 1) }
        assertEquals(EndingSequenceV3.ARRIVE_Z, session.deepSwim.targetZ, 1e-3f)
    }

    @Test
    fun defaultSessionKeepsTheOriginalStepSizes() {
        val session = StarPoolSession()
        repeat(3) { assertFalse(session.stepSwim(0, 1)) }
        assertEquals(0.6f, session.shallowSwim.targetZ, 1e-3f)
        assertTrue(session.stepSwim(0, 1))
        repeat(9) { session.stepSwim(0, 1) }
        assertEquals(4.2f, session.deepSwim.targetZ, 1e-3f)
    }

    @Test
    fun deepForwardLimitStopsAtTheEndingSpotButAllowsGoingBack() {
        val session = StarPoolSession()
        session.deepForwardLimit = 2.4f
        session.switchTo(StarPoolChapter.DEEP_OCEAN, "test")
        repeat(7) { session.stepSwim(0, 1) }
        assertEquals(2.4f, session.deepSwim.targetZ, 1e-3f)
        session.stepSwim(0, -1)
        assertEquals(2.4f - 0.6f, session.deepSwim.targetZ, 1e-3f)
        session.stepSwim(1, 0)
        assertEquals(-0.2f, session.deepSwim.targetX, 1e-3f)
    }
}
