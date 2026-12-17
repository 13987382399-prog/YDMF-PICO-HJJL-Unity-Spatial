package com.yidianmofa.starpool.underwater.v3
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class Drift09Test {
    @Test fun clownfishPairMotion() {
        val m = Drift09(); assertEquals(2, m.school.size)
        val seen = m.school.map { mutableSetOf<Int>() }
        repeat(900) {
            m.update(0.033f, 0f, 0f)
            for (f in m.school) {
                assertTrue(f.effort in 2f..14f && f.yaw.isFinite())
                seen[f.i].add((f.beat * 10).toInt())
            }
        }
        assertTrue(seen.all { it.size > 54 })
    }

    @Test fun alertAndRelax() {
        val m = Drift09()
        repeat(80) { m.update(0.05f, 0.6f, 3.7f) }
        assertTrue(m.school.all { it.near > 0.84f })
        repeat(90) { m.update(0.05f, 0f, 0f) }
        assertTrue(m.school.all { it.near < 0.016f })
    }

    @Test fun hardResumeBoundAndInvalidInput() {
        val m = Drift09(); val f = m.school[0]; val x = f.x
        m.update(Float.NaN, 0f, 0f); m.update(4f, Float.NaN, 0f); m.update(-1f, 0f, 4f)
        assertEquals(x, f.x, 0.00001f)
        m.update(113f, 0.6f, 4f); assertTrue(abs(f.x - x) < 0.25f)
    }
}
