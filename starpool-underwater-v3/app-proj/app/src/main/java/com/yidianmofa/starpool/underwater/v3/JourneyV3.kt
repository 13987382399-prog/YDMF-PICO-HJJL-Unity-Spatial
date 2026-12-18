package com.yidianmofa.starpool.underwater.v3

/**
 * 两幕之间的上下过渡（纯逻辑，可在 JVM 单测）。
 *
 * 人不动，整片海在动：
 *  - 下沉（去深水）：浅滩向上远去，四周变暗，最暗时换场景，深水从下方迎上来、慢慢亮起；
 *  - 上浮（回浅滩）：深水向下远去，四周变亮，最亮时换场景，水面从上方落近。
 * 位移只有 [TRAVEL_METERS]，而且最快的一段都藏在看不清的时候，避免晕动。
 */
internal class DepthTransitionV3 {
    enum class Direction { SINK, RISE }

    var direction: Direction = Direction.SINK
        private set
    var active: Boolean = false
        private set
    private var time = 0f
    private var swapped = false

    /** 当前显示的那片海的竖直偏移（米） */
    var offsetY: Float = 0f
        private set

    /** 光罩强度 0..1：下沉时是深海的暗，上浮时是水面的亮 */
    var veil: Float = 0f
        private set

    val locksInput: Boolean get() = active

    fun start(d: Direction) {
        direction = d
        active = true
        time = 0f
        swapped = false
        offsetY = 0f
        veil = 0f
    }

    /** 返回 true 表示此刻（光罩全满）该换场景 */
    fun tick(dt: Float): Boolean {
        if (!active || !dt.isFinite() || dt <= 0f) return false
        time += dt.coerceAtMost(0.1f)
        val out = outSec(direction)
        val delay = veilDelaySec(direction)
        val sign = if (direction == Direction.SINK) 1f else -1f
        var swapNow = false
        if (time < out) {
            val u = time / out
            offsetY = sign * TRAVEL_METERS * u * u
            veil = smooth((time - delay) / (out - delay))
        } else {
            if (!swapped) { swapped = true; swapNow = true }
            // 新场景从另一头接上：下沉时从下方迎上来，上浮时从上方落近
            val u = ((time - out) / (HOLD_SEC + IN_SEC)).coerceIn(0f, 1f)
            offsetY = -sign * TRAVEL_METERS * (1f - u) * (1f - u)
            veil = 1f - smooth((time - out - HOLD_SEC) / (IN_SEC * 0.85f))
            if (u >= 1f) { active = false; offsetY = 0f; veil = 0f }
        }
        return swapNow
    }

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    companion object {
        const val TRAVEL_METERS = 0.9f
        const val HOLD_SEC = 0.4f
        const val IN_SEC = 6.4f
        fun outSec(d: Direction) = if (d == Direction.SINK) 6.2f else 7.4f
        fun veilDelaySec(d: Direction) = if (d == Direction.SINK) 1.4f else 2.6f
        fun totalSec(d: Direction) = outSec(d) + HOLD_SEC + IN_SEC
    }
}

/**
 * 沉到深处之后的静止时刻：什么都不用做，漂着就好。
 * 时间从深水出现在眼前算起；期间不响应前进，水里的生物仍然可以轻触。
 */
internal class StillnessV3 {
    private var time = -1f

    val active: Boolean get() = time >= 0f
    val showWhisper: Boolean get() = time in WHISPER_FROM_SEC..WHISPER_TO_SEC

    fun begin() { time = 0f }
    fun cancel() { time = -1f }
    fun tick(dt: Float) {
        if (time < 0f || !dt.isFinite() || dt <= 0f) return
        time += dt.coerceAtMost(0.1f)
        if (time >= STILL_SEC) time = -1f
    }

    companion object {
        const val STILL_SEC = 11f
        const val WHISPER_FROM_SEC = 3.2f
        const val WHISPER_TO_SEC = 8.5f
        const val WHISPER = "不用动，让水托着你"
    }
}

/**
 * 「前行」按钮什么时候出现：看得到手时先让人划水，[PATIENCE_SEC] 秒没划成才把按钮拿出来；
 * 看不到手（没给权限、手放下）时按钮照常在。
 */
internal class ForwardButtonGateV3 {
    private var sinceHandsSeen = Float.MAX_VALUE
    private var sinceProgress = 0f

    /** 这一刻是否处于“用手划”的状态 */
    val usingHands: Boolean get() = sinceHandsSeen < HANDS_LOST_SEC
    val showButton: Boolean get() = !usingHands || sinceProgress >= PATIENCE_SEC

    /** [canSwim] 为 false（过渡、静止、字幕）时不计时 */
    fun tick(dt: Float, handsVisible: Boolean, stroked: Boolean, canSwim: Boolean) {
        if (!dt.isFinite() || dt <= 0f) return
        val h = dt.coerceAtMost(0.1f)
        if (handsVisible) {
            if (!usingHands) sinceProgress = 0f
            sinceHandsSeen = 0f
        } else if (sinceHandsSeen < HANDS_LOST_SEC) {
            sinceHandsSeen += h
        }
        if (stroked) sinceProgress = 0f else if (canSwim) sinceProgress += h
    }

    companion object {
        const val HANDS_LOST_SEC = 3f
        const val PATIENCE_SEC = 10f
    }
}
