package com.yidianmofa.starpool.underwater.v3

/**
 * 结尾流程（纯逻辑，可在 JVM 单测）：
 *   深水游到尽头 -> 光之人形浮现 -> 停留片刻或轻触 -> 前四句字幕 -> 上浮（途中第五句）
 *   -> 回到浅滩「你已回到这里」-> 过一会儿才出现「再来一次」
 *
 * 触发用“停留”而不是拥抱姿态识别：一旦开始就会走完，不依赖手部追踪是否稳定。
 */
internal enum class EndingPhase { IDLE, APPROACH, ARRIVED, HEALING, RISING, ENDED }

internal enum class EndingEvent { ARRIVED, HEALING_STARTED, LINE_STARTED, RISE_STARTED, ENDED }

internal class EndingSequenceV3 {
    var phase: EndingPhase = EndingPhase.IDLE
        private set

    /** 光之人形的可见度 0..1 */
    var presence: Float = 0f
        private set

    /** 抵达后已停留的进度 0..1 */
    var dwellProgress: Float = 0f
        private set

    /** 当前字幕下标，-1 表示没有字幕 */
    var lineIndex: Int = -1
        private set
    var lineAlpha: Float = 0f
        private set

    /** 人形周围暖光扩散的强度 0..1 */
    var bloom: Float = 0f
        private set

    private var phaseTime = 0f
    private var lineTime = 0f
    private var dwellSec = 0f

    /** 字幕开始后锁住移动和切幕，避免中途把场景划走 */
    val locksInput: Boolean
        get() = phase == EndingPhase.HEALING || phase == EndingPhase.RISING || phase == EndingPhase.ENDED

    val lineText: String?
        get() = if (lineIndex in LINES.indices) LINES[lineIndex] else null

    /** 「你已回到这里」的透明度；回到浅滩、光散开之后才浮现 */
    val endTitleAlpha: Float
        get() = if (phase == EndingPhase.ENDED) smooth((phaseTime - END_TITLE_DELAY_SEC) / END_TITLE_FADE_SEC) else 0f

    /** 「再来一次」按钮：留出时间看水面和阳光，不催人走 */
    val showReplay: Boolean
        get() = phase == EndingPhase.ENDED && phaseTime >= REPLAY_DELAY_SEC

    fun reset() {
        phase = EndingPhase.IDLE
        presence = 0f
        dwellProgress = 0f
        lineIndex = -1
        lineAlpha = 0f
        bloom = 0f
        phaseTime = 0f
        lineTime = 0f
        dwellSec = 0f
    }

    /**
     * @param inDeep 当前是否在深水溯游一幕
     * @param swimZ 深水一幕里已经前进的距离（米）
     * @param tapped 这一帧用户是否轻触了光之人形
     */
    fun tick(dt: Float, inDeep: Boolean, swimZ: Float, tapped: Boolean, allowHealing: Boolean = true): EndingEvent? {
        if (!dt.isFinite() || dt <= 0f) return null
        val h = dt.coerceAtMost(0.1f)
        phaseTime += h

        when (phase) {
            EndingPhase.IDLE, EndingPhase.APPROACH, EndingPhase.ARRIVED -> {
                val target = if (inDeep) smooth((swimZ - APPEAR_Z) / (ARRIVE_Z - APPEAR_Z)) else 0f
                presence += (target - presence) * (h * 2.2f).coerceAtMost(1f)
                if (presence < 0.002f && target == 0f) presence = 0f

                val arrived = inDeep && swimZ >= ARRIVE_Z - 0.05f
                val next = when {
                    arrived -> EndingPhase.ARRIVED
                    inDeep && swimZ > APPEAR_Z -> EndingPhase.APPROACH
                    else -> EndingPhase.IDLE
                }
                val justArrived = next == EndingPhase.ARRIVED && phase != EndingPhase.ARRIVED
                if (next != phase) {
                    phase = next
                    phaseTime = 0f
                }
                if (phase == EndingPhase.ARRIVED) {
                    if (allowHealing) dwellSec += h
                    dwellProgress = (dwellSec / DWELL_SEC).coerceIn(0f, 1f)
                    if (dwellSec >= DWELL_SEC || (allowHealing && tapped && presence > 0.4f)) {
                        phase = EndingPhase.HEALING
                        phaseTime = 0f
                        lineIndex = 0
                        lineTime = 0f
                        lineAlpha = 0f
                        presence = 1f
                        return EndingEvent.HEALING_STARTED
                    }
                } else {
                    dwellSec = 0f
                    dwellProgress = 0f
                }
                if (justArrived) return EndingEvent.ARRIVED
            }

            EndingPhase.HEALING -> {
                presence = 1f
                lineTime += h
                val total = LINE_FADE_SEC + LINE_HOLD_SEC + LINE_FADE_SEC
                lineAlpha = lineAlphaAt(lineTime, LINE_HOLD_SEC)
                bloom = 0.28f * ((lineIndex + lineTime / total) / HEALING_LINES).coerceIn(0f, 1f)
                if (lineTime >= total) {
                    lineIndex++
                    lineTime = 0f
                    lineAlpha = 0f
                    if (lineIndex >= HEALING_LINES) {
                        // 最后一句在上浮途中说
                        phase = EndingPhase.RISING
                        phaseTime = 0f
                        return EndingEvent.RISE_STARTED
                    }
                    return EndingEvent.LINE_STARTED
                }
            }

            EndingPhase.RISING -> {
                // 人形留在原处，随深海一起沉远、淡去
                presence = 1f - smooth((phaseTime - 1.2f) / 3.0f)
                bloom = 0.28f * presence
                lineTime += h
                lineAlpha = lineAlphaAt(lineTime, RISE_LINE_HOLD_SEC)
                if (phaseTime >= RISE_SEC) {
                    phase = EndingPhase.ENDED
                    phaseTime = 0f
                    presence = 0f
                    bloom = 0f
                    lineIndex = -1
                    lineAlpha = 0f
                    return EndingEvent.ENDED
                }
            }

            EndingPhase.ENDED -> Unit
        }
        return null
    }

    private fun lineAlphaAt(t: Float, hold: Float): Float = when {
        t < LINE_FADE_SEC -> smooth(t / LINE_FADE_SEC)
        t < LINE_FADE_SEC + hold -> 1f
        else -> 1f - smooth((t - LINE_FADE_SEC - hold) / LINE_FADE_SEC)
    }

    private fun smooth(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    companion object {
        // Only the last three metres of the thread reveal the guardian.
        const val ARRIVE_Z = DeepRoute.END
        const val APPEAR_Z = ARRIVE_Z - 3f
        const val DWELL_SEC = 3.0f
        const val LINE_FADE_SEC = 0.6f
        const val LINE_HOLD_SEC = 4.3f

        /** 在人形面前说的句数；剩下的最后一句在上浮途中说，要赶在四周亮满之前说完 */
        const val HEALING_LINES = 4
        const val RISE_LINE_HOLD_SEC = 3.0f
        val RISE_SEC = DepthTransitionV3.totalSec(DepthTransitionV3.Direction.RISE)
        const val END_TITLE_DELAY_SEC = 0.4f
        const val END_TITLE_FADE_SEC = 1.6f
        const val REPLAY_DELAY_SEC = 8.0f

        /** 沿用《星潭沉眠》开发文档 4.8.2 的五句文案 */
        val LINES: List<String> = listOf(
            "此刻，你是安全的",
            "所有疲惫，都可卸下",
            "不愉快的，都留在这里",
            "你已经做得很好了",
            "带着温柔，继续前行",
        )

        const val ARRIVED_HINT = "停留片刻，或轻触眼前的微光"
        const val END_TITLE = "你已回到这里"
    }
}
