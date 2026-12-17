package com.yidianmofa.starpool.underwater.v2

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.*
import org.junit.Test

class BubbleTideTest {
    @Test fun bothPocketsBreatheWithoutVisibleResets() {
        val last = arrayOfNulls<BubbleTide.Pose>(BubbleTide.count)
        val bursts = IntArray(BubbleTide.count)
        var peak = 0
        var total = 0
        var activeFrames = 0
        val frameCount = 120 * 120
        for (frame in 0 until frameCount) {
            var active = 0
            for (i in last.indices) {
                val sec = frame / 120f
                val p = BubbleTide.sample(i, sec)
                val before = last[i]
                if (p != null) {
                    active++
                    assertTrue(p.y in -0.88f..4.02f)
                    assertTrue(p.z in -3.30f..-2.58f)
                    assertTrue(p.x in -0.13f..2.20f)
                    assertTrue(p.size > 0f && p.size / p.squash < 0.080f)
                    if (before != null) {
                        assertTrue("non-rising bubble at $sec", p.y > before.y)
                        assertTrue(p.y - before.y < 0.007f)
                        assertTrue(abs(p.x - before.x) < 0.003f)
                        assertTrue(abs(p.z - before.z) < 0.002f)
                        assertTrue(abs(p.size - before.size) < 0.003f)
                    } else if (frame > 0) {
                        bursts[i]++
                        assertTrue("visible spawn", p.size < 0.002f)
                    }
                } else if (before != null) {
                    assertTrue("visible exit", before.size < 0.002f)
                }
                last[i] = p
            }
            peak = max(peak, active)
            total += active
            if (active > 0) activeFrames++
        }
        val mean = total.toFloat() / frameCount
        println("120s: peak=$peak mean=$mean activeFrames=$activeFrames/$frameCount starts=${bursts.toList()}")
        assertTrue(peak <= 7)
        assertTrue(mean in 3f..5.2f)
        assertTrue(bursts.all { it in 8..11 })
    }

    @Test fun noStraightColumnAtRestOrInFlight() {
        var samples = 0
        var minWidth = 10f
        var maxWidth = 0f
        for (k in 0 until 1200) {
            val packet = (0..3).mapNotNull { BubbleTide.sample(it, k / 12f) }
            if (packet.size != 4 || packet.any { it.size < .010f }) continue
            val width = packet.maxOf { it.x } - packet.minOf { it.x }
            minWidth = min(minWidth, width)
            maxWidth = max(maxWidth, width)
            if (width > 0.045f) samples++
        }
        println("pocket width $minWidth..$maxWidth m; shifted samples $samples")
        assertTrue(samples > 450)
        assertTrue(maxWidth > .09f && maxWidth < .26f)
    }

    @Test fun sampleDoesNotDependOnFrameRateOrOrder() {
        for (i in 0 until BubbleTide.count) {
            assertNull(BubbleTide.sample(i, Float.NaN))
            assertNull(BubbleTide.sample(i, -1f))
            val expected = (0..60).map { BubbleTide.sample(i, it.toFloat()) }
            for (hz in listOf(30, 60, 72, 90, 120)) {
                for (n in 60 downTo 0) assertEquals(expected[n], BubbleTide.sample(i, n * hz / hz.toFloat()))
            }
        }
    }
}
