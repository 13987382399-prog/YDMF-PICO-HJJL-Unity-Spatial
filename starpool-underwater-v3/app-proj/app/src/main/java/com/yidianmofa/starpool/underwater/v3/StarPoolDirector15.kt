package com.yidianmofa.starpool.underwater.v3

import kotlin.jvm.Volatile

internal enum class StarPoolChapter(
    val id: String,
    val title: String,
    val subtitle: String,
) {
    SHALLOW_REEF("shallow", "浅滩微光", "第一幕 · 珊瑚浅滩"),
    DEEP_OCEAN("deep", "深水溯游", "第二幕 · 深渊洋流"),
}

/**
 * Pure JVM-testable session state coordinating both StarPool chapters inside one unified runtime:
 *  - Natural swim-through portal transition between SHALLOW_REEF exit & DEEP_OCEAN entry
 *  - Direct switcher / toggle controls
 *  - 2.8s bioluminescent `ecoPulse` ecosystem interaction envelope
 *  - HUD visibility & audio cue routing flags
 */
internal class StarPoolSession {
    var chapter: StarPoolChapter = StarPoolChapter.SHALLOW_REEF
        private set
    var hudVisible: Boolean = true
        private set
    var muted: Boolean = false
        private set
    var deepReady: Boolean = true
        private set
    var pendingDeepSwitch: Boolean = false
        private set
    var switchCount: Int = 0
        private set
    var pulseCount: Int = 0
        private set
    var interactionCount: Int = 0
        private set
    var pendingAudioCue: Boolean = false
        private set
    var lastSwitchReason: String = "init"
        private set
    var lastPulseReason: String = "none"
        private set
    var lastInteractKind: String = "none"
        private set

    /** 结尾字幕播放期间为 true：不再响应移动和切幕，直到 [restart] */
    @Volatile
    var inputLocked: Boolean = false
    // 线性旅程只由导演切幕，探索模式才允许手势、面板或键盘切幕。
    var guided = false
    var earlySwim = false
    val shallowLimit get() = if (earlySwim) .60f else shallowPortalZ
    fun descend() {
        if (guided && deepReady && chapter == StarPoolChapter.SHALLOW_REEF) {
            inputLocked = true
            chapter = StarPoolChapter.DEEP_OCEAN
            deepSwim.snapHome()
            switchCount++
            lastSwitchReason = "guided_descent"
        }
    }

    /** 深水一幕向前的止步距离（米）；默认不限制，由结尾流程设为终点位置 */
    var deepForwardLimit: Float = Float.MAX_VALUE

    /** 浅滩里游过这个距离后，再向前一步就穿过光球进入深水；默认值即原版行为 */
    var shallowPortalZ: Float = 0.59f

    /**
     * 完整旅程的节奏：浅滩要真正游到引路光球跟前（约 2.4 m）才穿过去，
     * 深水用更小的步子游到光之人形前（[endZ]）；两幕都用水感滑行，缓起缓停。
     */
    fun configureJourney(endZ: Float) {
        shallowSwim.stepMeters = 0.40f
        shallowSwim.maxForward = 6
        shallowSwim.fluid = true
        shallowPortalZ = 2.39f
        deepSwim.stepMeters = 0.30f
        deepSwim.maxForward = kotlin.math.ceil(endZ / deepSwim.stepMeters).toInt()
        deepSwim.fluid = true
        deepSwim.speedLimit = 0.46f
        deepForwardLimit = endZ
    }

    /** 前进次数（按钮、按键、完成一次划水都算），用来触发划水声 */
    var strokeCount: Int = 0
        private set

    private var handWasPulling = false
    private var strokeBeganAtPortal = false

    /**
     * 双手划水，每帧调用一次。[pushMeters] 是这一帧场景该前进的米数，[completed] 表示刚划完一下。
     * 到了光球前要“再划一下”才会沉下去：只有起手时就已经在光球前的那一下才算。
     * 返回 true 表示发生了切幕。
     */
    fun handStroke(pushMeters: Float, pulling: Boolean, completed: Boolean): Boolean {
        val began = pulling && !handWasPulling
        handWasPulling = pulling
        if (inputLocked) {
            strokeBeganAtPortal = false
            activeSwim.following = false
            return false
        }
        if (began) {
            strokeBeganAtPortal = chapter == StarPoolChapter.SHALLOW_REEF && shallowSwim.targetZ >= shallowPortalZ
        }
        activeSwim.following = pulling
        if (earlySwim) shallowSwim.push(pushMeters * .5f, shallowLimit)
        else activeSwim.push(pushMeters, if (chapter == StarPoolChapter.DEEP_OCEAN) deepForwardLimit else Float.MAX_VALUE)
        if (!completed) return false
        strokeCount++
        if (strokeBeganAtPortal) {
            strokeBeganAtPortal = false
            return switchTo(StarPoolChapter.DEEP_OCEAN, "hand_portal")
        }
        return false
    }

    /** 上浮回浅滩：由结尾流程发起，不受 [inputLocked] 限制 */
    fun surface() {
        pendingDeepSwitch = false
        shallowSwim.snapHome()
        if (chapter == StarPoolChapter.SHALLOW_REEF) return
        chapter = StarPoolChapter.SHALLOW_REEF
        switchCount++
        lastSwitchReason = "surface"
    }

    private var lastPulseNs: Long = -1L
    private var feedbackText: String = ""
    private var feedbackUntilNs: Long = -1L

    val shallowSwim = SwimStepV3(false)
    val deepSwim = SwimStepV3(true)

    val activeSwim: SwimStepV3
        get() = if (chapter == StarPoolChapter.SHALLOW_REEF) shallowSwim else deepSwim

    fun beginBackgroundDeepLoad() {
        deepReady = false
        pendingDeepSwitch = false
    }

    fun markDeepReady(): Boolean {
        deepReady = true
        if (pendingDeepSwitch) {
            pendingDeepSwitch = false
            return switchTo(StarPoolChapter.DEEP_OCEAN, "deep_preload_complete")
        }
        return false
    }

    fun switchTo(target: StarPoolChapter, reason: String): Boolean {
        if (guided || inputLocked) return false
        if (target == StarPoolChapter.DEEP_OCEAN && !deepReady) {
            pendingDeepSwitch = true
            return false
        }
        if (chapter == target) return false
        chapter = target
        activeSwim.snapHome()
        switchCount++
        pendingAudioCue = true
        lastSwitchReason = reason
        return true
    }

    fun postFeedback(text: String, nowNs: Long, reason: String = "interact") {
        feedbackText = text
        feedbackUntilNs = nowNs + FEEDBACK_DURATION_NS
        interactionCount++
        lastInteractKind = reason
        pendingAudioCue = true
    }

    fun activeFeedback(nowNs: Long): String? = when {
        pendingDeepSwitch && !deepReady -> "正在潜入深海..."
        feedbackText.isNotEmpty() && nowNs < feedbackUntilNs -> feedbackText
        else -> null
    }

    fun toggleChapter(reason: String = "toggle"): StarPoolChapter {
        val next = if (chapter == StarPoolChapter.SHALLOW_REEF) {
            StarPoolChapter.DEEP_OCEAN
        } else {
            StarPoolChapter.SHALLOW_REEF
        }
        switchTo(next, reason)
        return next
    }

    /**
     * Steps lateral/forward swimming within the active chapter; crossing the shallow exit threshold
     * forwards enters DEEP_OCEAN naturally, while backing past DEEP_OCEAN entry returns to SHALLOW_REEF.
     * Returns true if a chapter portal transition occurred.
     */
    fun stepSwim(right: Int, ahead: Int): Boolean {
        if (inputLocked || (guided && (right != 0 || ahead <= 0))) return false
        if (chapter == StarPoolChapter.SHALLOW_REEF && ahead > 0 && right == 0 && shallowSwim.targetZ >= shallowPortalZ) {
            return switchTo(StarPoolChapter.DEEP_OCEAN, "swim_portal")
        }
        if (chapter == StarPoolChapter.DEEP_OCEAN && ahead < 0 && right == 0 && deepSwim.targetZ <= 0.01f) {
            return switchTo(StarPoolChapter.SHALLOW_REEF, "swim_return")
        }
        if (chapter == StarPoolChapter.DEEP_OCEAN && ahead > 0 && deepSwim.targetZ >= deepForwardLimit - 0.01f) {
            return false
        }
        if (earlySwim) {
            if (ahead > 0 && shallowSwim.targetZ < shallowLimit) {
                shallowSwim.push(.20f, shallowLimit)
                strokeCount++
            }
            return false
        }
        if (ahead > 0) strokeCount++
        activeSwim.step(right, ahead, if (chapter == StarPoolChapter.DEEP_OCEAN) deepForwardLimit else Float.MAX_VALUE)
        return false
    }

    fun homeSwim() {
        if (inputLocked || guided) return
        activeSwim.home()
    }

    /** 「再来一次」：解除锁定，两幕位置归零，回到第一幕 */
    fun restart(reason: String = "replay") {
        inputLocked = false
        earlySwim = false
        pendingDeepSwitch = false
        shallowSwim.snapHome()
        deepSwim.snapHome()
        if (chapter != StarPoolChapter.SHALLOW_REEF) {
            chapter = StarPoolChapter.SHALLOW_REEF
            switchCount++
        }
        pendingAudioCue = true
        lastSwitchReason = reason
    }

    fun triggerEcoPulse(nowNs: Long, reason: String = "pulse"): Boolean {
        if (lastPulseNs > 0L && nowNs - lastPulseNs < 450_000_000L) return false
        lastPulseNs = nowNs
        pulseCount++
        pendingAudioCue = true
        lastPulseReason = reason
        return true
    }

    fun ecoPulseEnvelope(nowNs: Long): Float {
        if (lastPulseNs <= 0L) return 0f
        val ageNs = nowNs - lastPulseNs
        if (ageNs <= 0L || ageNs >= PULSE_END_NS) return 0f
        return when {
            ageNs < PULSE_RISE_NS -> ease(ageNs.toFloat() / PULSE_RISE_NS)
            ageNs < PULSE_HOLD_NS -> 1f
            else -> ease((PULSE_END_NS - ageNs).toFloat() / (PULSE_END_NS - PULSE_HOLD_NS))
        }
    }

    fun consumeAudioCue(): Boolean {
        if (!pendingAudioCue) return false
        pendingAudioCue = false
        return true
    }

    fun toggleHud(): Boolean {
        hudVisible = !hudVisible
        return hudVisible
    }

    fun toggleMute(): Boolean {
        muted = !muted
        return muted
    }

    fun setMutedState(value: Boolean) {
        muted = value
    }

    private fun ease(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    private companion object {
        const val PULSE_RISE_NS = 520_000_000L
        const val PULSE_HOLD_NS = 950_000_000L
        const val PULSE_END_NS = 2_800_000_000L
        const val FEEDBACK_DURATION_NS = 2_400_000_000L
    }
}

internal object StarPoolHub {
    @Volatile
    var active: StarPoolSession? = null

    @Volatile
    var onQuickInteract: ((StarPoolChapter) -> Unit)? = null

    /** 结束卡片出现后按 R 等同于点「再来一次」（键盘 / 模拟器用） */
    @Volatile
    var onReplayKey: (() -> Unit)? = null
    @Volatile
    var onJellyTap: (() -> Unit)? = null
    @Volatile
    var onExploreKey: (() -> Unit)? = null
}
