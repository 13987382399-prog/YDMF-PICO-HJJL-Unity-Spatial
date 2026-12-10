package com.yidianmofa.starpool.interaction

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.ExperienceState
import kotlin.math.PI
import kotlin.math.sin

/**
 * 引导光球（直接使用 Gloria 08-引导光球.png 透明水彩精灵 + 8 颗渐隐拖尾光粒）：
 * - 固定在用户正前方 3.5m 处悬停领路，不划不动，无追赶焦虑
 * - 呼吸周期 1.25s；每次有效划水弹性放大 1.0 -> 1.25 -> 1.0 (0.3s)
 * - 抵达 100% 时优雅汇入前方光之人形胸口
 */
class OrbGuide(private val sceneRoot: Entity) {
    private val orbRoot = Entity().apply { setName("OrbGuideRoot") }
    private val coreBillboard: Entity
    private val haloBillboard: Entity
    private val coreMat: UnlitMaterial
    private val haloMat: UnlitMaterial
    private val trailEntities = mutableListOf<Entity>()
    private val trailMaterials = mutableListOf<UnlitMaterial>()

    private var elapsedSec = 0f
    private var pulseTimer = 0f
    private var currentPos = Vector3(0f, 0.12f, -Tuning.ORB_FORWARD_DISTANCE)
    private val trailHistory = ArrayDeque<Vector3>()

    init {
        val orbTex = runCatching {
            TextureResource.load("textures/orb_guide.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val petalTex = runCatching {
            TextureResource.load("textures/glow_petal.png", LoadType.FROM_ASSETS)
        }.getOrNull()

        coreMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 0.96f, 0.85f, 1f))
            if (orbTex != null) setBaseColorTexture(orbTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        haloMat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Tuning.COLOR_WARM_ORB)
            if (orbTex != null) setBaseColorTexture(orbTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }

        val corePlane = MeshResource.createPlane(0.36f, 0.36f)
        val haloPlane = MeshResource.createPlane(0.62f, 0.62f)
        coreBillboard = ModelEntity(corePlane, coreMat).apply {
            components[LookAtComponent::class.java] = LookAtComponent()
            components[LookAtComponent::class.java]?.apply {
                setViewerAsTarget()
                alignLocalUpToWorldUp = true
            }
        }
        haloBillboard = ModelEntity(haloPlane, haloMat).apply {
            components[LookAtComponent::class.java] = LookAtComponent()
            components[LookAtComponent::class.java]?.apply {
                setViewerAsTarget()
                alignLocalUpToWorldUp = true
            }
        }

        orbRoot.addChild(haloBillboard)
        orbRoot.addChild(coreBillboard)

        // 8 个渐隐拖尾精灵
        val trailPlane = MeshResource.createPlane(0.11f, 0.11f)
        repeat(8) { i ->
            val mat = UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(Tuning.COLOR_WARM_ORB)
                if (petalTex != null) setBaseColorTexture(petalTex)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0f)
            }
            val e = ModelEntity(trailPlane, mat).apply {
                components[LookAtComponent::class.java] = LookAtComponent()
                components[LookAtComponent::class.java]?.setViewerAsTarget()
            }
            trailMaterials.add(mat)
            trailEntities.add(e)
            sceneRoot.addChild(e)
        }

        orbRoot.enabled = false
        sceneRoot.addChild(orbRoot)
    }

    fun triggerSwimPulse() {
        pulseTimer = 0.30f
    }

    fun reset() {
        elapsedSec = 0f
        pulseTimer = 0f
        trailHistory.clear()
        currentPos = Vector3(0f, 0.12f, -Tuning.ORB_FORWARD_DISTANCE)
        orbRoot.enabled = false
        trailEntities.forEach { it.enabled = false }
    }

    fun tick(
        dt: Float,
        state: ExperienceState,
        preCueActive: Boolean,
        courseProgress: Float,
        floorY: Float,
    ) {
        elapsedSec += dt
        if (pulseTimer > 0f) pulseTimer = (pulseTimer - dt).coerceAtLeast(0f)

        val visible = state == ExperienceState.GUIDED ||
            (state == ExperienceState.FLOATING && preCueActive)

        orbRoot.enabled = visible
        trailEntities.forEach { it.enabled = visible }
        if (!visible) return

        // 预兆期在更远处微弱闪动；GUIDED 阶段稳定在前方 3.5m，最后 10% 缓慢汇入人形胸口
        val targetPos = if (state == ExperienceState.FLOATING) {
            Vector3(
                sin(elapsedSec * 0.9f) * 0.25f,
                floorY + Tuning.SWIM_DEPTH + 0.15f,
                -5.6f,
            )
        } else {
            val mergeT = MathExt.smoothstep((courseProgress - 0.88f) / 0.12f)
            val dist = MathExt.lerp(Tuning.ORB_FORWARD_DISTANCE, Tuning.LIGHT_BEING_DISTANCE, mergeT)
            val swayX = sin(elapsedSec * 0.7f) * 0.28f * (1f - mergeT)
            val bobY = floorY + Tuning.SWIM_DEPTH + 0.05f + sin(elapsedSec * 1.4f) * 0.14f
            Vector3(swayX, bobY, -dist)
        }

        currentPos = Vector3(
            MathExt.lerp(currentPos.x, targetPos.x, dt * 3.0f),
            MathExt.lerp(currentPos.y, targetPos.y, dt * 3.0f),
            MathExt.lerp(currentPos.z, targetPos.z, dt * 3.0f),
        )

        // 呼吸周期 1.25s + 划水弹性缩放 1.0 -> 1.25 -> 1.0
        val breath = 0.5f + 0.5f * sin(elapsedSec * (2f * PI.toFloat() / 1.25f))
        val pulseBounce = if (pulseTimer > 0f) {
            sin((pulseTimer / 0.30f) * PI.toFloat()) * 0.25f
        } else {
            0f
        }
        val scale = (if (state == ExperienceState.FLOATING) 0.55f else 1.0f) * (1f + breath * 0.08f + pulseBounce)

        orbRoot.components[TransformComponent::class.java]?.apply {
            setPosition(currentPos)
            setScaleVector(Vector3(scale))
        }

        val baseAlpha = if (state == ExperienceState.FLOATING) 0.35f + breath * 0.25f else 0.92f
        coreMat.setOpacity(baseAlpha)
        haloMat.setOpacity(baseAlpha * (0.45f + breath * 0.35f + pulseBounce))

        // 更新拖尾历史位置
        trailHistory.addFirst(currentPos)
        while (trailHistory.size > 32) trailHistory.removeLast()

        trailEntities.forEachIndexed { idx, entity ->
            val histIdx = (idx + 1) * 3
            val p = trailHistory.getOrNull(histIdx) ?: currentPos
            val frac = 1f - (idx.toFloat() / trailEntities.size)
            entity.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(p.x, p.y - idx * 0.015f, p.z + idx * 0.06f))
                setScaleVector(Vector3(0.45f + frac * 0.75f))
            }
            trailMaterials[idx].setOpacity(baseAlpha * frac * 0.55f)
        }
    }
}
