package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class SwimStepTest {
    @Test fun strokeDirectionFiniteAndReturn() {
        val s = SwimStepV3()
        assertFalse(s.advance(.02f))
        s.step(1,1)
        assertFalse(s.advance(Float.NaN))
        assertFalse(s.advance(-1f))
        repeat(130) { s.advance(.01f) }
        assertTrue(s.idle); assertEquals(-.2f,s.x,1e-5f); assertEquals(.2f,s.z,1e-5f)
        s.home()
        repeat(120) { s.advance(.015f) }
        assertTrue(s.idle); assertEquals(0f,s.x,0f); assertEquals(0f,s.z,0f)
    }
    @Test fun boundedPerAxisAndNoTimeJump() {
        val s = SwimStepV3()
        for (dir in listOf(-1,1)) {
            repeat(150) { s.step(dir,-dir) }
            repeat(400) {
                val x=s.x; val z=s.z
                s.advance(99f)
                assertTrue(abs(x-s.x) <= .0241f && abs(z-s.z) <= .0241f)
                assertTrue(abs(s.x) <= .6001f && abs(s.z) <= .6001f)
            }
            assertTrue(s.idle)
        }
    }
}
