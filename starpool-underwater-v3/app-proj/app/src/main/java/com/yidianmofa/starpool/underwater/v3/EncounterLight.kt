package com.yidianmofa.starpool.underwater.v3

internal object EncounterLight {
    // Index zero is the ray. The five minnows answer in a short sequence.
    fun pulse(age: Float, index: Int): Float {
        val t = age - (index - 1).coerceAtLeast(0) * .075f
        return DeepRoute.ease(t / .13f) * DeepRoute.ease((1.65f - t) / 1.42f)
    }
}
