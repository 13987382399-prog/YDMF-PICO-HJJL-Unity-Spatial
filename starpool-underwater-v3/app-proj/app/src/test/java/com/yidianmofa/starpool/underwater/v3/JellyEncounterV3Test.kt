package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JellyEncounterV3Test {
    private val origin = 3_123_456_789_123L
    private val pulse = JellyEncounterV3()
    private fun at(ms: Long) = origin + ms * 1_000_000L

    @Test fun idleDoesNotPlayAnAutomaticEncounter() {
        for (ms in 0L..60_000L step 13L) assertEquals(0f, pulse.response(at(ms)), 0f)
        assertEquals(0f, JellyEncounterV3().response(Long.MAX_VALUE), 0f)
    }

    @Test fun acceptedTapRisesHoldsAndSettles() {
        assertTrue(pulse.trigger(origin))
        for ((ms, expected) in listOf(
            -1L to 0f, 0L to 0f, 325L to 0.5f, 650L to 1f, 900L to 1f,
            1800L to 0.5f, 2700L to 0f, 600_000L to 0f,
        )) assertEquals(expected, pulse.response(at(ms)), 0.000001f)
    }

    @Test fun rapidInputCannotAmplifyOrExtendAnEncounter() {
        assertTrue(pulse.trigger(origin))
        assertFalse(pulse.trigger(origin - 1))
        for (ms in 0L until 3000L) assertFalse(pulse.trigger(at(ms)))
        assertEquals(0f, pulse.response(at(2999)), 0f)
        assertTrue(pulse.trigger(at(3000)))
        assertEquals(1f, pulse.response(at(3650)), 0f)
    }

    @Test fun samplesAreBoundedSmoothAndIndependentOfFrameHistory() {
        assertTrue(pulse.trigger(origin))
        var previous = 0f
        for (ms in 0L..3000L) {
            val current = pulse.response(at(ms))
            assertTrue(current in 0f..1f)
            if (ms <= 650) assertTrue(current >= previous)
            if (ms >= 900) assertTrue(current <= previous)
            assertTrue(kotlin.math.abs(current - previous) < 0.0024f)
            previous = current
        }
        for (hz in listOf(30, 60, 72, 90, 120)) {
            val fresh = JellyEncounterV3()
            fresh.trigger(origin)
            for (frame in 0..hz * 3) {
                val now = origin + frame * 1_000_000_000L / hz
                assertEquals(fresh.response(now), pulse.response(now), 0f)
            }
        }
    }

    @Test fun nanoTimeCanBeNegativeAndWrapBetweenFrames() {
        val start = Long.MAX_VALUE - 1L
        assertTrue(pulse.trigger(start))
        assertEquals(1f, pulse.response(Long.MIN_VALUE + 700_000_000L), 0f)
        assertFalse(pulse.trigger(Long.MIN_VALUE + 1_500_000_000L))
        assertTrue(pulse.trigger(Long.MIN_VALUE + 3_000_000_000L))
    }
}
