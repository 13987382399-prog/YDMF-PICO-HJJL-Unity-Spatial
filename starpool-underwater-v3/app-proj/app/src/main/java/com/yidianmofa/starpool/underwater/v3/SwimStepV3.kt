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
    val sceneX get() = if (deep) x - DeepRoute.side(z) else x
    val sceneY get() = if (deep) -DeepRoute.lift(z) else 0f
    val targetX: Float get() = -lateral * .2f
    /** 每一步前进的米数、最多向前几步、滑行速度（米/秒）；默认值即原版行为 */
    var stepMeters: Float = if (deep) .60f else .20f
    var maxForward: Int = if (deep) 7 else 3
    var glideSpeed: Float = if (deep) .90f else .48f

    /**
     * 水感滑行：开启后目标位置是连续的米数，场景像被水带着走——缓起、缓停，
     * 划水过程中跟得紧一些（[following]），松手后慢慢滑停。关闭时为原版的匀速步进。
     */
    var fluid: Boolean = false
    var speedLimit: Float = MAX_FLUID_SPEED
    /** 双手正在向后拉水时为 true */
    var following: Boolean = false
    private var goal = 0f
    private var vx = 0f
    private var vz = 0f
    private var omega = GLIDE_OMEGA

    val targetZ: Float get() = if (fluid) goal else forward * stepMeters
    val idle: Boolean get() = x == targetX && z == targetZ && vx == 0f && vz == 0f

    /** [limit] 为最远能到的距离（米），只在水感模式下生效 */
    fun step(right: Int, ahead: Int, limit: Float = Float.MAX_VALUE) {
        lateral = (lateral + right).coerceIn(-3, 3)
        if (fluid) goal = (goal + ahead * stepMeters).coerceIn(-3 * stepMeters, min(limit, maxForward * stepMeters))
        else forward = (forward + ahead).coerceIn(-3, maxForward)
    }
    /** 把目标位置向前推 [meters] 米（划水用，只能向前） */
    fun push(meters: Float, limit: Float) {
        if (!fluid || !meters.isFinite() || meters <= 0f) return
        goal = maxOf(goal, min(goal + meters, min(limit, maxForward * stepMeters)))
    }
    fun home() { lateral = 0; forward = 0; goal = 0f }
    /** Immediate reset without the glide back; the caller re-applies the world transform. */
    fun snapHome() { home(); x = 0f; z = 0f; vx = 0f; vz = 0f; following = false }
    fun advance(dt: Float): Boolean {
        if (idle || !dt.isFinite() || dt <= 0f) return false
        if (fluid) { advanceFluid(min(.05f, dt)); return true }
        val dx = targetX - x; val dz = targetZ - z
        val ds = sqrt(dx*dx + dz*dz)
        val maxStep = min(.05f, dt) * glideSpeed
        if (ds <= maxStep) { x = targetX; z = targetZ }
        else { x += dx * maxStep / ds; z += dz * maxStep / ds }
        return true
    }

    /** 临界阻尼弹簧：不会冲过头；速度封顶 [MAX_FLUID_SPEED]，避免晕动 */
    private fun advanceFluid(dt: Float) {
        val n = 4
        val h = dt / n
        repeat(n) {
            omega += ((if (following) FOLLOW_OMEGA else GLIDE_OMEGA) - omega) * min(1f, h * 5f)
            vx += (omega * omega * (targetX - x) - 2f * omega * vx) * h
            vz += (omega * omega * (goal - z) - 2f * omega * vz) * h
            val sp = sqrt(vx * vx + vz * vz)
            if (sp > speedLimit) { vx *= speedLimit / sp; vz *= speedLimit / sp }
            x += vx * h
            z += vz * h
        }
        val dx = targetX - x; val dz = goal - z
        if (dx * dx + dz * dz < 4e-6f && vx * vx + vz * vz < 4e-5f) { x = targetX; z = goal; vx = 0f; vz = 0f }
    }

    companion object {
        const val GLIDE_OMEGA = 2.4f
        const val FOLLOW_OMEGA = 5.5f
        const val MAX_FLUID_SPEED = 0.70f
    }
}

/** Input and scene tick both run on the Android UI thread. No camera overrides. */
internal object SwimSessionV3 {
    var active: SwimStepV3? = null
}
