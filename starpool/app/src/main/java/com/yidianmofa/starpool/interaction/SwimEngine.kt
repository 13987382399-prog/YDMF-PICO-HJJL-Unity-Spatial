package com.yidianmofa.starpool.interaction

import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.SwimIntensity
import com.yidianmofa.starpool.state.SwimSample
import com.yidianmofa.starpool.state.WaterZone
import kotlin.math.exp
import kotlin.math.max

data class SwimTickResult(
    val velocity: Float,
    val traveledMeters: Float,
    val progress: Float,
    val intensity: SwimIntensity,
    val strokeTriggered: Boolean,
    val hitBoundary: Boolean,
    val activeHandPos: Vector3?,
)

/**
 * 划水引擎（核心手感）：
 * - 用户物理站位不动，反向平移 worldRoot（3DoF 平移，零转向眩晕）
 * - 掌心速度 EMA 平滑，兼容“向后拨水”与“向前探手划水”，过滤侧向抖动
 * - 三档水域阻力系数与三档视觉/音效反馈同帧触发
 */
class SwimEngine {
    private var prevLeftPalm: Vector3? = null
    private var prevRightPalm: Vector3? = null
    private var smoothedLeft = Vector3.ZERO
    private var smoothedRight = Vector3.ZERO

    var velocity: Float = 0f
        private set
    var traveledMeters: Float = 0f
        private set

    private var strokeCooldown: Float = 0f
    private var boundarySoundCooldown: Float = 0f

    fun reset() {
        prevLeftPalm = null
        prevRightPalm = null
        smoothedLeft = Vector3.ZERO
        smoothedRight = Vector3.ZERO
        velocity = 0f
        traveledMeters = 0f
        strokeCooldown = 0f
        boundarySoundCooldown = 0f
    }

    fun tick(
        dt: Float,
        sample: SwimSample,
        camForward: Vector3,
        canAdvanceCourse: Boolean,
        zone: WaterZone,
        pausedByHandLoss: Boolean,
        rayFallbackImpulse: Boolean,
    ): SwimTickResult {
        strokeCooldown = max(0f, strokeCooldown - dt)
        boundarySoundCooldown = max(0f, boundarySoundCooldown - dt)

        val drag = when (zone) {
            WaterZone.SHALLOW -> Tuning.DRAG_SHALLOW
            WaterZone.DEEP -> Tuning.DRAG_DEEP
            WaterZone.SANCTUARY -> Tuning.DRAG_SANCTUARY
        }

        var rawDrive = 0f
        var activeHand: Vector3? = null

        if (!pausedByHandLoss) {
            val lDrive = computeHandStrokeSpeed(dt, sample.leftPalm, prevLeftPalm, smoothedLeft, camForward) {
                smoothedLeft = it
            }
            val rDrive = computeHandStrokeSpeed(dt, sample.rightPalm, prevRightPalm, smoothedRight, camForward) {
                smoothedRight = it
            }
            prevLeftPalm = sample.leftPalm
            prevRightPalm = sample.rightPalm

            if (rDrive >= lDrive) {
                rawDrive = rDrive
                activeHand = sample.rightPalm ?: sample.leftPalm
            } else {
                rawDrive = lDrive
                activeHand = sample.leftPalm ?: sample.rightPalm
            }

            if (rayFallbackImpulse && rawDrive < 0.65f) {
                rawDrive = 0.72f
            }
        } else {
            prevLeftPalm = null
            prevRightPalm = null
        }

        val targetSpeed = ((rawDrive * Tuning.SWIM_GAIN) / drag).coerceIn(0f, Tuning.MAX_SPEED)
        var strokeTriggered = false

        val intensity = when {
            targetSpeed >= Tuning.SWIM_STRONG_THRESHOLD -> SwimIntensity.STRONG
            targetSpeed >= Tuning.SWIM_MEDIUM_THRESHOLD -> SwimIntensity.MEDIUM
            targetSpeed >= Tuning.SWIM_THRESHOLD -> SwimIntensity.LIGHT
            else -> SwimIntensity.NONE
        }

        if (intensity != SwimIntensity.NONE) {
            velocity = max(velocity, targetSpeed)
            if (strokeCooldown <= 0f) {
                strokeTriggered = true
                strokeCooldown = Tuning.STROKE_COOLDOWN_SEC
            }
        } else {
            velocity *= exp(-Tuning.DAMPING * drag * dt)
            if (velocity < 0.01f) velocity = 0f
        }

        var hitBoundary = false
        if (canAdvanceCourse && velocity > 0f) {
            val nextDist = traveledMeters + velocity * dt
            if (nextDist >= Tuning.COURSE_LENGTH) {
                traveledMeters = Tuning.COURSE_LENGTH
                if (boundarySoundCooldown <= 0f && intensity != SwimIntensity.NONE) {
                    hitBoundary = true
                    boundarySoundCooldown = 1.0f
                }
            } else {
                traveledMeters = nextDist
            }
        }

        val progress = MathExt.clamp01(traveledMeters / Tuning.COURSE_LENGTH)
        return SwimTickResult(
            velocity = velocity,
            traveledMeters = traveledMeters,
            progress = progress,
            intensity = intensity,
            strokeTriggered = strokeTriggered,
            hitBoundary = hitBoundary,
            activeHandPos = activeHand,
        )
    }

    /** Demo 演示一键推进一小段划水 */
    fun injectDemoStroke(meters: Float = 2.8f) {
        velocity = 0.85f
        traveledMeters = (traveledMeters + meters).coerceAtMost(Tuning.COURSE_LENGTH)
    }

    private inline fun computeHandStrokeSpeed(
        dt: Float,
        curr: Vector3?,
        prev: Vector3?,
        lastSmooth: Vector3,
        camForward: Vector3,
        updateSmooth: (Vector3) -> Unit,
    ): Float {
        if (curr == null || prev == null) {
            updateSmooth(MathExt.vecScale(lastSmooth, 0.7f))
            return 0f
        }
        val rawV = MathExt.vecScale(MathExt.vecSub(curr, prev), 1f / dt)
        val smooth = MathExt.vecAdd(
            MathExt.vecScale(rawV, Tuning.SWIM_EMA_ALPHA),
            MathExt.vecScale(lastSmooth, 1f - Tuning.SWIM_EMA_ALPHA),
        )
        updateSmooth(smooth)
        // 同时响应自然向后拨水（推水前进）与前探划动，抑制纯左右抖动
        val proj = MathExt.vecDot(smooth, camForward)
        val backStroke = max(0f, -proj)
        val forwardStroke = max(0f, proj) * 0.85f
        return max(backStroke, forwardStroke)
    }
}
