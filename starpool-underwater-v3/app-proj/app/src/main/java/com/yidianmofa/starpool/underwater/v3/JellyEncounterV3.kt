package com.yidianmofa.starpool.underwater.v3

/**
 * One small, non-stacking response per deliberate tap. Both calls run on the
 * scene's main dispatcher; nanoTime deltas decouple the envelope from FPS.
 */
internal class JellyEncounterV3 {
    private var lastTapNs: Long? = null

    fun trigger(nowNs: Long): Boolean {
        val previous = lastTapNs
        if (previous != null && nowNs - previous < REARM_NS) return false
        lastTapNs = nowNs
        return true
    }

    fun response(nowNs: Long): Float {
        val start = lastTapNs ?: return 0f
        val age = nowNs - start
        return when {
            age <= 0L || age >= END_NS -> 0f
            age < RISE_NS -> ease(age.toFloat() / RISE_NS)
            age < RELEASE_NS -> 1f
            else -> ease((END_NS - age).toFloat() / (END_NS - RELEASE_NS))
        }
    }

    private fun ease(t: Float) = t * t * (3f - 2f * t)

    private companion object {
        const val RISE_NS = 650_000_000L
        const val RELEASE_NS = 900_000_000L
        const val END_NS = 2_700_000_000L
        const val REARM_NS = 3_000_000_000L
    }
}
