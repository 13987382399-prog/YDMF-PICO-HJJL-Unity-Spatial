package com.yidianmofa.starpool.underwater.v3

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandPose
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.sqrt

/**
 * 双手划水识别（纯逻辑，可在 JVM 单测）。
 *
 * 每帧喂入每只手沿“头部朝前方向”的位移（米，向前为正；手丢失传 null）。给出两类结果：
 * - 连续量：手向后拉的过程中 [drive] 是这一帧该带动场景的米数，松手那一帧 [glide] 是按力度给的滑行米数；
 * - 离散量：连续拉过 [PULL_METERS] 时返回一次 true，表示“完成了一次划水”（用于音效和穿过光球）。
 * 同一只手必须先向前回摆才能再次划水，所以前后乱晃不会连发，静止的手永远不会触发。
 */
internal class PalmStrokeDetectorV3 {
    private class Hand {
        var vel = 0f
        var pull = 0f
        var peak = 0f
        var armed = true
        var active = false
        var counted = false
        fun reset() { vel = 0f; pull = 0f; peak = 0f; armed = true; active = false; counted = false }
    }

    private val hands = arrayOf(Hand(), Hand())
    private var cooldown = 0f
    private var strokePeak = 0f
    private var strokeValid = false

    /** 这一帧手带动场景前进的米数（取两只手里较大的，不叠加） */
    var drive = 0f
        private set

    /** 一次划水结束时追加的滑行米数：划得越快，滑得越远 */
    var glide = 0f
        private set

    /** 至少一只手正在向后拉水 */
    var pulling = false
        private set

    fun reset() {
        hands.forEach { it.reset() }
        cooldown = 0f
        strokePeak = 0f
        strokeValid = false
        drive = 0f
        glide = 0f
        pulling = false
    }

    fun feed(dt: Float, leftForwardDelta: Float?, rightForwardDelta: Float?): Boolean {
        drive = 0f
        glide = 0f
        if (!dt.isFinite() || dt <= 0f) return false
        val h = dt.coerceIn(0.004f, 0.05f)
        cooldown = (cooldown - h).coerceAtLeast(0f)
        var fired = false
        for (i in 0..1) {
            val hand = hands[i]
            val d = if (i == 0) leftForwardDelta else rightForwardDelta
            // 追踪丢失或瞬移（重新捕获时的跳变）都清零，避免误触发。
            // 划到身后时手会离开视野，这属于正常收尾，已经划出的力度仍然保留（见下方 strokeValid）。
            if (d == null || !d.isFinite() || kotlin.math.abs(d) > MAX_STEP_METERS) {
                hand.reset()
                continue
            }
            hand.vel += (d / h - hand.vel) * EMA_ALPHA
            when {
                hand.vel <= -PULL_SPEED -> if (hand.armed || hand.active) {
                    hand.active = true
                    hand.armed = false
                    hand.pull += -d
                    hand.peak = maxOf(hand.peak, -hand.vel)
                    if (hand.pull > DEAD_METERS) drive = maxOf(drive, -d * DRIVE_GAIN)
                    if (hand.pull >= PULL_METERS) {
                        strokeValid = true
                        strokePeak = maxOf(strokePeak, hand.peak)
                        if (!hand.counted) {
                            hand.counted = true
                            if (cooldown <= 0f) {
                                fired = true
                                cooldown = COOLDOWN_SEC
                            }
                        }
                    }
                }
                hand.vel > -IDLE_SPEED -> {
                    // 没划够的半截动作不算，可以直接重来；划够了就要先回摆
                    if (hand.active && !hand.counted) hand.armed = true
                    if (hand.vel >= REARM_SPEED) hand.armed = true
                    hand.active = false
                    hand.counted = false
                    hand.pull = 0f
                    hand.peak = 0f
                }
            }
        }
        pulling = hands[0].active || hands[1].active
        if (!pulling && strokeValid) {
            glide = (strokePeak * GLIDE_SEC).coerceIn(GLIDE_MIN_METERS, GLIDE_MAX_METERS)
            strokeValid = false
            strokePeak = 0f
        }
        return fired
    }

    companion object {
        const val EMA_ALPHA = 0.35f
        const val PULL_SPEED = 0.35f      // 判定为“在向后划”的最低速度 m/s
        const val IDLE_SPEED = 0.10f
        const val REARM_SPEED = 0.15f     // 向前回摆超过这个速度后才能再划
        const val DEAD_METERS = 0.05f     // 手拉过这么多场景才开始跟，滤掉随手的小动作
        const val PULL_METERS = 0.16f     // 一次划水至少拉过的距离
        const val COOLDOWN_SEC = 0.55f
        const val MAX_STEP_METERS = 0.25f // 单帧位移超过它视为追踪跳变

        /** 手感三项：场景跟手的比例、松手后的滑行时间系数、滑行距离范围 */
        const val DRIVE_GAIN = 0.8f
        const val GLIDE_SEC = 0.16f
        const val GLIDE_MIN_METERS = 0.05f
        const val GLIDE_MAX_METERS = 0.28f
    }
}

/**
 * 把 PICO 手部 / 头显追踪接到 [PalmStrokeDetectorV3]。
 *
 * - 只有拿到手部追踪权限后才启动追踪（权限弹窗关掉之后再调 [tryStart] 即可，重复调用无副作用）。
 * - 任何一步失败都只记日志并保持未启动；原有的「前行」按钮、滑动和键盘输入不受影响。
 */
internal class HandStrokeInputV3 {
    private var handProvider: HandTrackingProvider? = null
    private var hmdProvider: HMDTrackingProvider? = null
    private val detector = PalmStrokeDetectorV3()
    private var lastLeft: Vector3? = null
    private var lastRight: Vector3? = null
    val leftPalm get() = lastLeft
    val rightPalm get() = lastRight
    private var forwardX = 0f
    private var forwardZ = -1f
    fun soundPan(x: Float, z: Float): Float =
        ((-forwardZ*x + forwardX*z) / sqrt(x*x + z*z + 0.01f)).coerceIn(-1f, 1f)
    private var strokes = 0

    var started: Boolean = false
        private set

    /** 这一帧至少看得到一只手 */
    var handsVisible: Boolean = false
        private set

    /** 这一帧场景该前进的米数（跟手 + 松手滑行），以及手是否正在拉水 */
    val pushMeters: Float get() = if (started) detector.drive + detector.glide else 0f
    val pulling: Boolean get() = started && detector.pulling

    fun tryStart(context: Context): Boolean {
        if (started) return true
        val granted = context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        return try {
            val hmd = HMDTrackingProvider().also { it.start() }
            val hand = HandTrackingProvider().also { it.start() }
            hmdProvider = hmd
            handProvider = hand
            detector.reset()
            started = true
            Log.i(TAG, "hand stroke input started")
            true
        } catch (t: Throwable) {
            Log.w(TAG, "hand stroke input unavailable: ${t.message}")
            stop()
            false
        }
    }

    /** 每帧调用；返回 true 表示刚完成一次划水 */
    fun poll(dt: Float): Boolean {
        if (!started) return false
        return try {
            hmdProvider?.latestData?.hmdPose?.let { pose ->
                val f = rotate(pose.rotation, 0f, 0f, -1f)
                val len = sqrt(f.x * f.x + f.z * f.z)
                if (len > 1e-4f) {
                    forwardX = f.x / len
                    forwardZ = f.z / len
                }
            }
            val data = handProvider?.latestData
            val left = palm(data?.left)
            val right = palm(data?.right)
            handsVisible = left != null || right != null
            val dl = forwardDelta(left, lastLeft)
            val dr = forwardDelta(right, lastRight)
            lastLeft = left
            lastRight = right
            val fired = detector.feed(dt, dl, dr)
            if (fired) {
                strokes++
                Log.i(TAG, "stroke #$strokes")
            }
            fired
        } catch (t: Throwable) {
            Log.w(TAG, "hand stroke poll failed, disabling: ${t.message}")
            stop()
            false
        }
    }

    fun stop() {
        runCatching { handProvider?.stop() }
        runCatching { hmdProvider?.stop() }
        handProvider = null
        hmdProvider = null
        lastLeft = null
        lastRight = null
        detector.reset()
        handsVisible = false
        started = false
    }

    private fun palm(pose: HandPose?): Vector3? {
        if (pose == null) return null
        val joint = runCatching { pose[HandJoint.Index.PALM] }.getOrNull()
            ?: runCatching { pose[HandJoint.Index.WRIST] }.getOrNull()
            ?: return null
        return joint.position
    }

    private fun forwardDelta(now: Vector3?, last: Vector3?): Float? {
        if (now == null || last == null) return null
        return (now.x - last.x) * forwardX + (now.z - last.z) * forwardZ
    }

    private fun rotate(q: Quat, vx: Float, vy: Float, vz: Float): Vector3 {
        // v' = v + 2 * cross(q.xyz, cross(q.xyz, v) + q.w * v)
        val tx = 2f * (q.y * vz - q.z * vy)
        val ty = 2f * (q.z * vx - q.x * vz)
        val tz = 2f * (q.x * vy - q.y * vx)
        return Vector3(
            vx + q.w * tx + (q.y * tz - q.z * ty),
            vy + q.w * ty + (q.z * tx - q.x * tz),
            vz + q.w * tz + (q.x * ty - q.y * tx),
        )
    }

    companion object {
        /** 总开关：设为 false 则完全不申请权限、不启动追踪，行为与原版一致 */
        const val ENABLED = true
        const val PERMISSION = "com.picovr.permission.HAND_TRACKING"
        private const val TAG = "StarPoolHands"
    }
}
