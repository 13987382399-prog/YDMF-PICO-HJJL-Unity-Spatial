package com.yidianmofa.starpool.underwater.v3

import kotlin.math.sin

/** Two independently timed wave fronts. The second continues after the first fades. */
internal class RippleClock {
    var age = Float.POSITIVE_INFINITY
        private set
    val active get() = age < LIFE + DELAY
    fun start() {
        if (age >= 0.30f) age = 0f
    }
    fun clear() { age = Float.POSITIVE_INFINITY }
    fun advance(dt: Float) {
        if (active && dt.isFinite() && dt > 0f) age += dt.coerceAtMost(0.1f)
    }
    fun progress(index: Int) = ((age - index * DELAY) / LIFE).coerceIn(0f,1f)
    fun width(index: Int): Float {
        val u = progress(index)
        return 0.43f + 2.15f * (1f - (1f-u)*(1f-u))
    }
    fun opacity(index: Int): Float {
        val u = progress(index)
        return (u / 0.065f).coerceAtMost(1f) * ((1f-u)/0.52f).coerceAtMost(1f)
    }
    fun sparkle() = 0.82f + 0.18f * sin(age * 7f)
    private companion object {
        const val LIFE = 3.0f
        const val DELAY = 0.63f
    }
}
