package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.*
import org.junit.Test

class RippleClockTest {
    @Test fun staggeredWavesExpandThenDisappear() {
        val clock = RippleClock()
        assertFalse(clock.active)
        clock.start()
        var width = clock.width(0)
        repeat(40) { frame ->
            clock.advance(0.1f)
            assertTrue(clock.width(0) >= width)
            width = clock.width(0)
            assertTrue(clock.opacity(0) in 0f..1f)
            assertTrue(clock.opacity(1) in 0f..1f)
            if (frame == 3) {
                assertEquals(1f, clock.opacity(0), 0.001f)
                assertEquals(0f, clock.opacity(1), 0f)
            }
            if (frame == 11) assertTrue(clock.opacity(1) > 0.95f)
            if (frame == 30) {
                assertEquals(0f,clock.opacity(0),0f)
                assertTrue(clock.opacity(1) > 0f)
            }
        }
        assertFalse(clock.active)
        assertEquals(0f,clock.opacity(1),0f)
    }

    @Test fun repeatedInputAndModeChanges() {
        val clock = RippleClock()
        clock.start()
        clock.advance(0.1f)
        clock.advance(Float.NaN)
        clock.start()
        assertEquals(0.1f,clock.age,0f)
        repeat(5) { clock.advance(0.1f) }
        clock.start()
        assertEquals(0f,clock.age,0f)
        clock.clear()
        assertFalse(clock.active)
    }
}
