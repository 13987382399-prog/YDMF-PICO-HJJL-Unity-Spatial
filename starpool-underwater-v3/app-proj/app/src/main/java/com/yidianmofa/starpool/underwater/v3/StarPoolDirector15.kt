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
        if (target == StarPoolChapter.DEEP_OCEAN && !deepReady) {
            pendingDeepSwitch = true
            return false
        }
        if (chapter == target) return false
        chapter = target
        activeSwim.home()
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
        if (chapter == StarPoolChapter.SHALLOW_REEF && ahead > 0 && right == 0 && shallowSwim.targetZ >= 0.59f) {
            return switchTo(StarPoolChapter.DEEP_OCEAN, "swim_portal")
        }
        if (chapter == StarPoolChapter.DEEP_OCEAN && ahead < 0 && right == 0 && deepSwim.targetZ <= 0.01f) {
            return switchTo(StarPoolChapter.SHALLOW_REEF, "swim_return")
        }
        activeSwim.step(right, ahead)
        return false
    }

    fun homeSwim() {
        activeSwim.home()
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
}
