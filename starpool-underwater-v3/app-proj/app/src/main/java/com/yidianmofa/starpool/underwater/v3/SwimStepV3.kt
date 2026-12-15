package com.yidianmofa.starpool.underwater.v3

import kotlin.math.min
import kotlin.math.sqrt

/** Meter-limited, stage-relative navigation. A tap advances one stroke, not a permanent velocity. */
internal class SwimStepV3(private val deep:Boolean=false) {
    private var lateral = 0
    private var forward = 0
    var x = 0f
        private set
    var z = 0f
        private set
    val targetX: Float get() = -lateral * .2f
    val targetZ: Float get() = forward * (if(deep) .60f else .20f)
    val idle: Boolean get() = x == targetX && z == targetZ
    fun step(right: Int, ahead: Int) {
        lateral = (lateral + right).coerceIn(-3, 3)
        forward = if(deep) (forward + ahead).coerceIn(-3, 7) else (forward + ahead).coerceIn(-3,3)
    }
    fun home() { lateral = 0; forward = 0 }
    fun advance(dt: Float): Boolean {
        if (idle || !dt.isFinite() || dt <= 0f) return false
        val dx = targetX - x; val dz = targetZ - z
        val ds = sqrt(dx*dx + dz*dz)
        val maxStep = min(.05f, dt) * (if(deep) .90f else .48f)
        if (ds <= maxStep) { x = targetX; z = targetZ }
        else { x += dx * maxStep / ds; z += dz * maxStep / ds }
        return true
    }
}

/** Input and scene tick both run on the Android UI thread. No camera overrides. */
internal object SwimSessionV3 {
    var active: SwimStepV3? = null
}
