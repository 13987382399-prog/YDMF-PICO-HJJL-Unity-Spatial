package com.yidianmofa.starpool

import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.content.HealingSequence
import com.yidianmofa.starpool.interaction.EmbraceDetector
import com.yidianmofa.starpool.interaction.SwimEngine
import com.yidianmofa.starpool.state.ExperienceState
import com.yidianmofa.starpool.state.StateMachine
import com.yidianmofa.starpool.state.SwimSample
import com.yidianmofa.starpool.state.WaterZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StarPoolCoreTest {

    @Test
    fun healingCopyFollowsStrictDiscipline() {
        val forbidden = listOf("你应该", "必须", "加油", "坚持", "治疗", "治愈")
        assertEquals(5, HealingSequence.lines.size)
        for (line in HealingSequence.lines) {
            assertTrue("Line '${line.text}' exceeds 12 chars", line.text.length <= 12)
            for (bad in forbidden) {
                assertFalse("Line '${line.text}' contains forbidden word '$bad'", line.text.contains(bad))
            }
        }
    }

    @Test
    fun fullTwelveStateFlowAndEmbracePauseResume() {
        val visited = mutableListOf<ExperienceState>()
        val sm = StateMachine(onStateEnter = { _, next -> visited.add(next) })
        val dt = 0.05f

        // BOOT -> SCANNING
        sm.confirmBootAndPermissions(handGranted = true, spatialGranted = true)
        assertEquals(ExperienceState.SCANNING, sm.current)

        // SCANNING -> HAND_CALIBRATION via scan ratio
        sm.updateScanProgress(0.90f)
        assertEquals(ExperienceState.HAND_CALIBRATION, sm.current)

        // HAND_CALIBRATION -> SHORE (hold 0.5s)
        repeat(12) { sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = false, hasRealPlanes = true) }
        assertEquals(ExperienceState.SHORE, sm.current)

        // SHORE -> DIVING (pinch >= 0.1s)
        repeat(4) { sm.tick(dt, handsStable = true, bothPinching = true, aimFallbackTrigger = false, isEmbracing = false, hasRealPlanes = true) }
        assertEquals(ExperienceState.DIVING, sm.current)

        // DIVING -> FLOATING (2.0s)
        repeat(45) { sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = false, hasRealPlanes = true) }
        assertEquals(ExperienceState.FLOATING, sm.current)
        assertEquals(1f, sm.worldFadeAlpha, 0.01f)

        // FLOATING -> GUIDED via 3 swim strokes
        repeat(3) { sm.onValidSwimStroke() }
        assertEquals(ExperienceState.GUIDED, sm.current)

        // GUIDED -> ARRIVAL via 100% progress
        sm.updateCourseProgress(0.50f)
        assertEquals(WaterZone.DEEP, sm.uiState.value.waterZone)
        sm.updateCourseProgress(0.80f)
        assertEquals(WaterZone.SANCTUARY, sm.uiState.value.waterZone)
        sm.updateCourseProgress(1.0f)
        assertEquals(ExperienceState.ARRIVAL, sm.current)

        // ARRIVAL -> EMBRACING
        sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = true, hasRealPlanes = true)
        assertEquals(ExperienceState.EMBRACING, sm.current)

        // Advance into stage 2 (index 1), then release hands -> must pause at ARRIVAL keeping stage index!
        repeat(95) { sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = true, hasRealPlanes = true) }
        val pausedStage = sm.healingStageIndex
        assertTrue("Expected stage >= 1, got $pausedStage", pausedStage >= 1)

        sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = false, hasRealPlanes = true)
        assertEquals(ExperienceState.ARRIVAL, sm.current)
        assertTrue(sm.uiState.value.embracePaused)

        // Re-embrace -> resumes from pausedStage without resetting to 0!
        sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = true, hasRealPlanes = true)
        assertEquals(ExperienceState.EMBRACING, sm.current)
        assertEquals(pausedStage, sm.healingStageIndex)

        // Finish remaining healing stages -> BLOOM -> RETURNING -> ENDED
        repeat(600) { sm.tick(dt, handsStable = true, bothPinching = false, aimFallbackTrigger = false, isEmbracing = true, hasRealPlanes = true) }
        assertEquals(ExperienceState.ENDED, sm.current)
        assertEquals(0f, sm.worldFadeAlpha, 0.01f)
        assertTrue(visited.contains(ExperienceState.BLOOM))
        assertTrue(visited.contains(ExperienceState.RETURNING))
    }

    @Test
    fun embraceDetectorRejectsPrayingHandsAndAcceptsOpenHug() {
        val detector = EmbraceDetector()
        val floorY = -1.55f
        val camFwd = Vector3(0f, 0f, -1f)

        // Praying hands (palmSpan = 0.08m < 0.30m) should NOT trigger
        val praying = SwimSample(
            leftPalm = Vector3(-0.04f, -0.20f, -0.45f),
            rightPalm = Vector3(0.04f, -0.20f, -0.45f),
            leftWrist = Vector3(-0.08f, -0.26f, -0.42f),
            rightWrist = Vector3(0.08f, -0.26f, -0.42f),
            leftPalmForward = Vector3(1f, 0f, 0f),
            rightPalmForward = Vector3(-1f, 0f, 0f),
        )
        repeat(40) { assertFalse(detector.tick(0.016f, praying, floorY, camFwd)) }

        // Open hug (palmSpan = 0.56m, height = 1.35m above floor, wristSpan > palmSpan)
        val openHug = SwimSample(
            leftPalm = Vector3(-0.28f, -0.20f, -0.50f),
            rightPalm = Vector3(0.28f, -0.20f, -0.50f),
            leftWrist = Vector3(-0.34f, -0.24f, -0.42f),
            rightWrist = Vector3(0.34f, -0.24f, -0.42f),
            leftPalmForward = Vector3(0.5f, 0f, -0.86f),
            rightPalmForward = Vector3(-0.5f, 0f, -0.86f),
        )
        var detected = false
        repeat(35) {
            if (detector.tick(0.016f, openHug, floorY, camFwd)) detected = true
        }
        assertTrue("Open hug should trigger after 9-frame debounce + 300ms hold", detected)
    }

    @Test
    fun swimEngineClampsToCourseLengthAndDecaysSmoothly() {
        val engine = SwimEngine()
        val camFwd = Vector3(0f, 0f, -1f)
        // Simulate 100 frames of steady backstroke
        var z = -0.6f
        repeat(100) { i ->
            z += 0.03f
            if (z > -0.2f) z = -0.6f
            engine.tick(
                dt = 0.016f,
                sample = SwimSample(rightPalm = Vector3(0.2f, -0.2f, z)),
                camForward = camFwd,
                canAdvanceCourse = true,
                zone = WaterZone.SHALLOW,
                pausedByHandLoss = false,
                rayFallbackImpulse = false,
            )
            assertTrue("Velocity must never exceed MAX_SPEED", engine.velocity <= Tuning.MAX_SPEED + 1e-4f)
            assertTrue("Distance must clamp to COURSE_LENGTH", engine.traveledMeters <= Tuning.COURSE_LENGTH + 1e-4f)
        }
        assertTrue("Expected forward progress from strokes", engine.traveledMeters > 0.2f)
    }
}
