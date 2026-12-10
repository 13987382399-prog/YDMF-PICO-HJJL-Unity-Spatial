package com.yidianmofa.starpool.interaction

import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.SwimSample

/**
 * 拥抱姿态判定（对应开发文档 4.8.1）：
 * 1. 双手掌心间距 0.30–0.85m
 * 2. 双手掌心相对地板高度 1.05–1.65m
 * 3. 双手掌心朝向身体前方/相对环抱
 * 4. 手腕间距 > 掌心间距（保证“张开环抱”而非合掌）
 * 防抖：连续 9 帧满足后开始累计，持续 ≥300ms 触发。
 */
class EmbraceDetector {
    private var consecutiveFrames = 0
    private var holdSec = 0f

    var isEmbracing: Boolean = false
        private set

    fun reset() {
        consecutiveFrames = 0
        holdSec = 0f
        isEmbracing = false
    }

    fun tick(dt: Float, sample: SwimSample, floorY: Float, camForward: Vector3): Boolean {
        val lPalm = sample.leftPalm
        val rPalm = sample.rightPalm
        if (lPalm == null || rPalm == null) {
            reset()
            return false
        }

        val palmSpan = MathExt.vecDistance(lPalm, rPalm)
        val relHeight = ((lPalm.y + rPalm.y) * 0.5f) - floorY

        val spanOk = palmSpan in Tuning.EMBRACE_MIN_SPAN..Tuning.EMBRACE_MAX_SPAN
        val heightOk = relHeight in Tuning.EMBRACE_MIN_HEIGHT..Tuning.EMBRACE_MAX_HEIGHT

        // 手腕间距大于掌心间距（避免合掌祈祷误触发；若缺少手腕数据则放行）
        val lWrist = sample.leftWrist
        val rWrist = sample.rightWrist
        val openArmsOk = if (lWrist != null && rWrist != null) {
            val wristSpan = MathExt.vecDistance(lWrist, rWrist)
            wristSpan >= palmSpan * 0.95f
        } else {
            true
        }

        // 双掌朝向身体前方或彼此相对
        val lFwd = sample.leftPalmForward
        val rFwd = sample.rightPalmForward
        val facingOk = if (lFwd != null && rFwd != null) {
            val facingCam = MathExt.vecDot(lFwd, camForward) > -0.25f &&
                MathExt.vecDot(rFwd, camForward) > -0.25f
            val facingEachOther = MathExt.vecDot(lFwd, rFwd) < 0.35f
            facingCam || facingEachOther
        } else {
            true
        }

        val frameOk = spanOk && heightOk && openArmsOk && facingOk
        if (frameOk) {
            consecutiveFrames++
            if (consecutiveFrames >= Tuning.EMBRACE_DEBOUNCE_FRAMES) {
                holdSec += dt
            }
        } else {
            consecutiveFrames = 0
            holdSec = 0f
        }

        isEmbracing = holdSec >= Tuning.EMBRACE_HOLD_SEC
        return isEmbracing
    }
}
