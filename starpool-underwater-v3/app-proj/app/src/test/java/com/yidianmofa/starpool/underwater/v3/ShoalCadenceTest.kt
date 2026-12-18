package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.*
import org.junit.Test

class ShoalCadenceTest {
    @Test fun immediateOnSpawnApproachAndCatch() {
        val c = ShoalCadence(1)
        assertTrue(c.due(0, 0f, 0f, -8f, false))
        assertFalse(c.due(0, .01f, 0f, -8f, false))
        assertTrue(c.due(0, .02f, 0f, -2f, false))
        assertTrue(c.due(0, .03f, 0f, -8f, true))
        assertTrue(c.due(0, .05f, 0f, -8f, false))
    }

    @Test fun distantWritesStaggerWithoutStarvation() {
        val c = ShoalCadence(32)
        val totals = IntArray(32)
        for (frame in 0..60) {
            var writes = 0
            for (i in totals.indices) if (c.due(i, frame/60f, 0f, -8f, false)) {
                totals[i]++
                writes++
            }
            if (frame > 0) assertTrue(writes in 8..14)
        }
        assertTrue(totals.all { it == 21 })
    }
}
