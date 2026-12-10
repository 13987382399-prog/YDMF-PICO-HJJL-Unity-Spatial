package com.yidianmofa.starpool.perception

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandPose
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.SwimSample

private const val TAG = "STARP_HAND"

/**
 * 手部 + 头显追踪封装：
 * - 统一坐标系转换至 sceneRoot
 * - 读取掌心(PALM) / 手腕(WRIST) / 五指尖 / Pinch / Aim 射线兜底
 * - 渲染柔和淡蓝水彩荧光手部虚影 + 指尖光点（绝不用写实人手）
 * - 手部丢失分三档柔和降级（150ms 保持 / 500ms 轻提示 / 3s 暂停划水，绝不弹窗报错）
 */
class HandTracking(private val sceneRoot: Entity) {
    private val handProvider = HandTrackingProvider()
    private val hmdProvider = HMDTrackingProvider()
    private var started = false

    private val visualsRoot = Entity().apply { setName("LuminousHandsRoot") }
    private val leftPalmOrb: Entity
    private val rightPalmOrb: Entity
    private val leftFingerTips: List<Entity>
    private val rightFingerTips: List<Entity>
    private val handMaterials = mutableListOf<UnlitMaterial>()

    private var lastLeftPalm: Vector3? = null
    private var lastRightPalm: Vector3? = null
    private var lastLeftWrist: Vector3? = null
    private var lastRightWrist: Vector3? = null
    private var leftMissingSec: Float = 99f
    private var rightMissingSec: Float = 99f
    private var bothMissingSec: Float = 0f

    var hmdPosition: Vector3 = Vector3(0f, 0f, 0f)
        private set
    var hmdForward: Vector3 = Vector3(0f, 0f, -1f)
        private set
    var hmdRotation: Quat = Quat.identity()
        private set

    var softHint: String? = null
        private set
    var handsPausedSwimming: Boolean = false
        private set

    private val tipJoints = listOf(
        HandJoint.Index.THUMB_TIP,
        HandJoint.Index.INDEX_TIP,
        HandJoint.Index.MIDDLE_TIP,
        HandJoint.Index.RING_TIP,
        HandJoint.Index.LITTLE_TIP,
    )

    init {
        val palmMesh = MeshResource.createSphere(0.032f)
        val tipMesh = MeshResource.createSphere(0.011f)

        fun makeGlowMat(color: Color4): UnlitMaterial =
            UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(color)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0.75f)
                handMaterials.add(this)
            }

        leftPalmOrb = ModelEntity(palmMesh, makeGlowMat(Tuning.COLOR_HAND_GLOW)).apply { enabled = false }
        rightPalmOrb = ModelEntity(palmMesh, makeGlowMat(Tuning.COLOR_HAND_GLOW)).apply { enabled = false }
        leftFingerTips = tipJoints.map {
            ModelEntity(tipMesh, makeGlowMat(Color4(0.85f, 0.98f, 1.0f, 0.9f))).apply { enabled = false }
        }
        rightFingerTips = tipJoints.map {
            ModelEntity(tipMesh, makeGlowMat(Color4(0.85f, 0.98f, 1.0f, 0.9f))).apply { enabled = false }
        }

        visualsRoot.addChild(leftPalmOrb)
        visualsRoot.addChild(rightPalmOrb)
        leftFingerTips.forEach { visualsRoot.addChild(it) }
        rightFingerTips.forEach { visualsRoot.addChild(it) }
    }

    fun attachToScene() {
        sceneRoot.addChild(visualsRoot)
    }

    fun start() {
        if (started) return
        started = true
        runCatching { hmdProvider.start() }.onFailure { Log.w(TAG, "HMD start: ${it.message}") }
        runCatching { handProvider.start() }.onFailure { Log.w(TAG, "Hand start: ${it.message}") }
    }

    fun stop() {
        if (!started) return
        started = false
        runCatching { handProvider.stop() }
        runCatching { hmdProvider.stop() }
    }

    fun sample(dt: Float, showHandsVisual: Boolean): SwimSample {
        // 1. 采样 HMD 位姿
        runCatching { hmdProvider.latestData }.getOrNull()?.hmdPose?.let { pose ->
            hmdPosition = sceneRoot.convertPositionFrom(pose.position, null)
            hmdRotation = sceneRoot.convertRotationFrom(pose.rotation, null)
            val rawFwd = MathExt.rotateByQuat(hmdRotation, Vector3(0f, 0f, -1f))
            hmdForward = MathExt.vecNormalizeOr(Vector3(rawFwd.x, 0f, rawFwd.z), Vector3(0f, 0f, -1f))
        }

        // 2. 采样双手 26 关节 + Pinch + Aim
        val data = runCatching { handProvider.latestData }.getOrNull()
        val leftPose = data?.left
        val rightPose = data?.right

        val rawLeftPalm = extractPalmPosition(leftPose)
        val rawRightPalm = extractPalmPosition(rightPose)
        val rawLeftWrist = extractJointPosition(leftPose, HandJoint.Index.WRIST)
        val rawRightWrist = extractJointPosition(rightPose, HandJoint.Index.WRIST)

        // 丢失缓冲：单帧丢失保持上一帧最多 150ms
        val effLeftPalm = if (rawLeftPalm != null) {
            leftMissingSec = 0f
            lastLeftPalm = rawLeftPalm
            rawLeftPalm
        } else {
            leftMissingSec += dt
            if (leftMissingSec <= Tuning.HAND_SINGLE_DROP_GRACE_SEC) lastLeftPalm else null
        }

        val effRightPalm = if (rawRightPalm != null) {
            rightMissingSec = 0f
            lastRightPalm = rawRightPalm
            rawRightPalm
        } else {
            rightMissingSec += dt
            if (rightMissingSec <= Tuning.HAND_SINGLE_DROP_GRACE_SEC) lastRightPalm else null
        }

        if (rawLeftWrist != null) lastLeftWrist = rawLeftWrist
        if (rawRightWrist != null) lastRightWrist = rawRightWrist

        val visibleCount = (if (rawLeftPalm != null) 1 else 0) + (if (rawRightPalm != null) 1 else 0)
        if (visibleCount == 0) {
            bothMissingSec += dt
        } else {
            bothMissingSec = 0f
        }

        softHint = if (bothMissingSec > Tuning.HAND_SOFT_HINT_DELAY_SEC) "把手抬到视野中" else null
        handsPausedSwimming = bothMissingSec > Tuning.HAND_PAUSE_SWIM_SEC

        // 更新淡蓝手部荧光虚影与指尖粒子
        visualsRoot.enabled = showHandsVisual
        if (showHandsVisual) {
            val fadeAlpha = if (bothMissingSec > Tuning.HAND_SOFT_HINT_DELAY_SEC) {
                (1f - ((bothMissingSec - Tuning.HAND_SOFT_HINT_DELAY_SEC) / 0.8f)).coerceIn(0.15f, 0.8f)
            } else {
                0.78f
            }
            handMaterials.forEach { it.setOpacity(fadeAlpha) }
            updateHandVisual(leftPose, effLeftPalm, leftPalmOrb, leftFingerTips)
            updateHandVisual(rightPose, effRightPalm, rightPalmOrb, rightFingerTips)
        }

        val leftPinch = data?.leftPinch
        val rightPinch = data?.rightPinch
        val leftAim = data?.leftAim
        val rightAim = data?.rightAim

        val aimTrigger = (leftAim?.isReady == true && leftAim.aimValue > 0.85f) ||
            (rightAim?.isReady == true && rightAim.aimValue > 0.85f)

        return SwimSample(
            leftPalm = effLeftPalm,
            rightPalm = effRightPalm,
            leftWrist = if (effLeftPalm != null) lastLeftWrist else null,
            rightWrist = if (effRightPalm != null) lastRightWrist else null,
            leftPalmForward = extractPalmForward(leftPose),
            rightPalmForward = extractPalmForward(rightPose),
            leftPalmUpDot = extractPalmUpDot(leftPose),
            rightPalmUpDot = extractPalmUpDot(rightPose),
            leftPinchValue = if (leftPinch?.isReady == true) leftPinch.pinchValue else 0f,
            rightPinchValue = if (rightPinch?.isReady == true) rightPinch.pinchValue else 0f,
            leftPinchReady = leftPinch?.isReady == true,
            rightPinchReady = rightPinch?.isReady == true,
            aimTriggerActive = aimTrigger,
            handsVisibleCount = visibleCount,
            timestampNanos = System.nanoTime(),
        )
    }

    private fun extractPalmPosition(pose: HandPose?): Vector3? {
        if (pose == null) return null
        val palm = runCatching { pose[HandJoint.Index.PALM] }.getOrNull()
        if (palm != null) {
            return sceneRoot.convertPositionFrom(palm.position, null)
        }
        // 兜底：WRIST 与 INDEX_PROXIMAL 中点
        val wrist = extractJointPosition(pose, HandJoint.Index.WRIST)
        val idxProx = extractJointPosition(pose, HandJoint.Index.INDEX_PROXIMAL)
        return if (wrist != null && idxProx != null) {
            MathExt.vecScale(MathExt.vecAdd(wrist, idxProx), 0.5f)
        } else {
            wrist ?: idxProx
        }
    }

    private fun extractJointPosition(pose: HandPose?, index: HandJoint.Index): Vector3? {
        if (pose == null) return null
        val joint = runCatching { pose[index] }.getOrNull() ?: return null
        return sceneRoot.convertPositionFrom(joint.position, null)
    }

    private fun extractPalmForward(pose: HandPose?): Vector3? {
        if (pose == null) return null
        val palm = runCatching { pose[HandJoint.Index.PALM] }.getOrNull() ?: return null
        val rot = sceneRoot.convertRotationFrom(palm.rotation, null)
        // OpenXR / PICO 手掌坐标系：-Y 为掌心法向，-Z 为指尖朝向
        return MathExt.vecNormalizeOr(MathExt.rotateByQuat(rot, Vector3(0f, -1f, 0f)), Vector3(0f, 0f, -1f))
    }

    private fun extractPalmUpDot(pose: HandPose?): Float {
        val palmNormal = extractPalmForward(pose) ?: return 0f
        return MathExt.vecDot(palmNormal, Vector3(0f, 1f, 0f))
    }

    private fun updateHandVisual(
        pose: HandPose?,
        palmPos: Vector3?,
        palmEntity: Entity,
        tipEntities: List<Entity>,
    ) {
        if (palmPos == null) {
            palmEntity.enabled = false
            tipEntities.forEach { it.enabled = false }
            return
        }
        palmEntity.enabled = true
        palmEntity.components[TransformComponent::class.java]?.setPosition(palmPos)
        tipJoints.forEachIndexed { idx, jointIdx ->
            val tipPos = extractJointPosition(pose, jointIdx)
            val entity = tipEntities[idx]
            if (tipPos != null) {
                entity.enabled = true
                entity.components[TransformComponent::class.java]?.setPosition(tipPos)
            } else {
                entity.enabled = false
            }
        }
    }
}
