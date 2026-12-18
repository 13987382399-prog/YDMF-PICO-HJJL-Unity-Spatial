package com.yidianmofa.starpool.underwater.v3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PalmStrokeV3Test {
    private val dt = 1f / 72f

    /** 让一只手以给定速度（m/s，向前为正）移动若干秒，返回期间触发的划水次数 */
    private fun move(d: PalmStrokeDetectorV3, speed: Float, seconds: Float, left: Boolean = true): Int {
        var n = 0
        var t = 0f
        while (t < seconds) {
            val step = speed * dt
            if (d.feed(dt, if (left) step else 0f, if (left) 0f else step)) n++
            t += dt
        }
        return n
    }

    @Test
    fun stillHandsNeverFire() {
        val d = PalmStrokeDetectorV3()
        assertEquals(0, move(d, 0f, 10f))
    }

    @Test
    fun smallJitterDoesNotFire() {
        val d = PalmStrokeDetectorV3()
        var n = 0
        repeat(720) { i ->
            val jitter = if (i % 2 == 0) 0.002f else -0.002f
            if (d.feed(dt, jitter, -jitter)) n++
        }
        assertEquals(0, n)
    }

    @Test
    fun oneBackwardPullFiresExactlyOnce() {
        val d = PalmStrokeDetectorV3()
        // 以 0.9 m/s 向后拉 0.5 s（约 45 cm）
        assertEquals(1, move(d, -0.9f, 0.5f))
        // 停在身前不动，不会追加
        assertEquals(0, move(d, 0f, 2f))
    }

    @Test
    fun repeatedStrokesNeedAForwardRecovery() {
        val d = PalmStrokeDetectorV3()
        var n = 0
        repeat(4) {
            n += move(d, -0.9f, 0.5f)   // 向后划
            n += move(d, 0.7f, 0.6f)    // 向前回摆（不计划水）
        }
        assertEquals(4, n)
    }

    @Test
    fun forwardReachAloneDoesNotFire() {
        val d = PalmStrokeDetectorV3()
        assertEquals(0, move(d, 0.9f, 0.6f))
    }

    @Test
    fun slowDriftBackwardDoesNotFire() {
        val d = PalmStrokeDetectorV3()
        // 0.15 m/s 慢慢收手，速度不够
        assertEquals(0, move(d, -0.15f, 4f))
    }

    @Test
    fun trackingLossAndJumpResetInsteadOfFiring() {
        val d = PalmStrokeDetectorV3()
        move(d, -0.9f, 0.1f)
        // 丢失一帧，再以一次 0.6 m 的跳变重新出现
        d.feed(dt, null, null)
        assertEquals(false, d.feed(dt, -0.6f, null))
        assertEquals(0, move(d, 0f, 1f))
    }

    @Test
    fun alternatingHandsRespectCooldown() {
        val d = PalmStrokeDetectorV3()
        var n = 0
        var t = 0f
        // 两只手同时向后划 0.5 s：冷却时间内只算一次
        while (t < 0.5f) {
            if (d.feed(dt, -0.9f * dt, -0.9f * dt)) n++
            t += dt
        }
        assertEquals(1, n)
    }

    private class Pushed { var meters = 0f; var glide = 0f }

    private fun pushed(speed: Float, seconds: Float): Pushed {
        val d = PalmStrokeDetectorV3()
        val out = Pushed()
        var t = 0f
        while (t < seconds) { d.feed(dt, speed * dt, null); out.meters += d.drive + d.glide; out.glide += d.glide; t += dt }
        repeat(40) { d.feed(dt, 0f, null); out.meters += d.drive + d.glide; out.glide += d.glide }
        return out
    }

    @Test
    fun strongStrokeCarriesFartherThanAGentleOne() {
        val gentle = pushed(-0.5f, 0.5f)
        val strong = pushed(-1.4f, 0.4f)
        assertTrue(gentle.meters > 0.15f)
        assertTrue(strong.meters > gentle.meters * 1.8f)
        assertTrue(strong.glide > gentle.glide)
        assertTrue(strong.meters < 0.9f)
    }

    @Test
    fun twoHandsTogetherDoNotDoubleTheDistance() {
        val one = PalmStrokeDetectorV3(); val two = PalmStrokeDetectorV3()
        var a = 0f; var b = 0f
        repeat(36) {
            one.feed(dt, -0.9f * dt, null); a += one.drive + one.glide
            two.feed(dt, -0.9f * dt, -0.9f * dt); b += two.drive + two.glide
        }
        assertEquals(a, b, 1e-4f)
    }

    @Test
    fun handLeavingViewAtTheEndOfAStrokeStillGlides() {
        val d = PalmStrokeDetectorV3()
        move(d, -0.9f, 0.4f)
        d.feed(dt, null, null)
        assertTrue(d.glide > 0f)
        d.feed(dt, null, null)
        assertEquals(0f, d.glide, 0f)
    }

    @Test
    fun smallHandMovesDoNotMoveTheScene() {
        val d = PalmStrokeDetectorV3()
        var total = 0f
        repeat(4) { d.feed(dt, -0.8f * dt, null); total += d.drive + d.glide }
        repeat(40) { d.feed(dt, 0f, null); total += d.drive + d.glide }
        assertEquals(0f, total, 1e-5f)
    }
}
