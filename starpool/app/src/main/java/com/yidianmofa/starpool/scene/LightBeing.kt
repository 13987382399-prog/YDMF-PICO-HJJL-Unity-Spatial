package com.yidianmofa.starpool.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleEmissionLocation
import com.pico.spatial.core.ecs.particle.ParticleEmissionSpace
import com.pico.spatial.core.ecs.particle.ParticleEmitterShape
import com.pico.spatial.core.ecs.particle.ParticleEmitterShapeType
import com.pico.spatial.core.ecs.particle.ParticleFloatVaryingProperty
import com.pico.spatial.core.ecs.particle.ParticleMaterialType
import com.pico.spatial.core.ecs.particle.ParticleVaryingPropertyType
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Int3
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.ExperienceState
import kotlin.math.PI
import kotlin.math.sin

/**
 * 光之人形（直接使用从 Gloria 04-秘境相拥.png 提取的无五官暖金发光剪影 + 柔和径向光晕 + 原生微光花瓣粒子壳）：
 * - 高 1.8m，位于 22m 河道尽头前方 1.25m（抵达时刚好一臂可及）
 * - 拥抱中随五阶疗愈温柔呼吸靠近与渐亮；BLOOM 阶段化为漫天暖金光粒融合
 */
class LightBeing(private val worldRoot: Entity) {
    val root = Entity().apply { setName("LightBeingRoot") }
    private val silhouetteBillboard: Entity
    private val auraBillboard: Entity

    private val coreMat: UnlitMaterial
    private val auraMat: UnlitMaterial
    private val particleComp: ParticleComponent

    private var elapsedSec = 0f
    private var currentHugScale = 1f

    init {
        val beingTex = runCatching {
            TextureResource.load("textures/light_being_glow.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val glowTex = runCatching {
            TextureResource.load("textures/soft_glow.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val petalTex = runCatching {
            TextureResource.load("textures/glow_petal.png", LoadType.FROM_ASSETS)
        }.getOrNull()

        coreMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1.0f, 0.94f, 0.78f, 1f))
            if (beingTex != null) setBaseColorTexture(beingTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        auraMat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Tuning.COLOR_LIGHT_BEING)
            if (glowTex != null) setBaseColorTexture(glowTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }

        auraBillboard = ModelEntity(MeshResource.createPlane(2.15f, 2.25f), auraMat).apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.56f, -0.08f))
            components[LookAtComponent::class.java] = LookAtComponent()
            components[LookAtComponent::class.java]?.apply {
                setViewerAsTarget()
                alignLocalUpToWorldUp = true
            }
        }
        // Gloria 04 原画暖金无五官张臂剪影（完整头身与双臂优雅框于深碧洞口中上方，不遮挡下方疗愈字幕）
        silhouetteBillboard = ModelEntity(MeshResource.createPlane(1.40f, 1.46f), coreMat).apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.56f, 0f))
            components[LookAtComponent::class.java] = LookAtComponent()
            components[LookAtComponent::class.java]?.apply {
                setViewerAsTarget()
                alignLocalUpToWorldUp = true
            }
        }
        root.addChild(auraBillboard)
        root.addChild(silhouetteBillboard)

        // 原生暖金微光花瓣粒子壳
        particleComp = ParticleComponent().apply {
            isEmitting = false
            isLoop = true
            isMainSimulationEnabled = true
            emitterShape = ParticleEmitterShape(
                type = ParticleEmitterShapeType.SPHERE,
                size = Vector3(0.55f, 0.95f, 0.55f),
                emissionLocation = ParticleEmissionLocation.VOLUME,
                vertexCount = Int3(1, 1, 1),
                emissionSpace = ParticleEmissionSpace.WORLD,
                emissionDirection = Vector3(0f, 1f, 0f),
                radialSpan = 360f,
                torusInnerRadius = 0f,
            )
            birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 36f, 36f)
            mainSimulation.apply {
                startColor = ParticleColorVaryingProperty(
                    ParticleVaryingPropertyType.CONSTANT,
                    Color4(1.0f, 0.90f, 0.62f, 0.88f),
                )
                startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.032f, 0.068f)
                startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.05f, 0.14f)
                lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 1.6f, 2.8f)
                isMotionEnabled = true
                acceleration = Vector3(0f, 0.08f, 0.04f)
                material.apply {
                    materialType = ParticleMaterialType.DEFAULT_UNLIT
                    blendingMode = ParticleBlendingMode.ADDITIVE
                    if (petalTex != null) baseColorMap = petalTex
                }
            }
        }
        val particleNode = Entity().apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.64f, -0.06f))
            components[ParticleComponent::class.java] = particleComp
        }
        root.addChild(particleNode)

        root.components[TransformComponent::class.java]?.setPosition(
            Vector3(0f, 0.04f, -(Tuning.COURSE_LENGTH + 2.05f)),
        )
        worldRoot.addChild(root)
    }

    fun reset() {
        elapsedSec = 0f
        currentHugScale = 1f
        silhouetteBillboard.enabled = true
        auraBillboard.enabled = true
        silhouetteBillboard.components[TransformComponent::class.java]?.setScaleVector(Vector3.ONE)
        particleComp.isEmitting = false
    }

    fun tick(
        dt: Float,
        state: ExperienceState,
        worldFadeAlpha: Float,
        courseProgress: Float,
        healingStageIndex: Int,
        bloomIntensity: Float,
    ) {
        elapsedSec += dt

        val distanceReveal = MathExt.smoothstep((courseProgress - 0.62f) / 0.25f)
        val visible = worldFadeAlpha > 0.02f &&
            (distanceReveal > 0.02f || state in setOf(ExperienceState.ARRIVAL, ExperienceState.EMBRACING, ExperienceState.BLOOM))

        root.enabled = visible
        if (!visible) {
            particleComp.isEmitting = false
            return
        }

        val breath = 0.5f + 0.5f * sin(elapsedSec * (2f * PI.toFloat() / 3.0f))
        val dissolve = if (state == ExperienceState.BLOOM || state == ExperienceState.RETURNING) {
            MathExt.clamp01(bloomIntensity * 1.15f)
        } else {
            0f
        }
        val baseVis = worldFadeAlpha * maxOf(distanceReveal, if (state >= ExperienceState.ARRIVAL) 1f else 0f) * (1f - dissolve)

        silhouetteBillboard.enabled = baseVis > 0.01f
        auraBillboard.enabled = baseVis > 0.01f
        coreMat.setOpacity(baseVis * (0.85f + 0.15f * breath))
        auraMat.setOpacity(baseVis * (0.48f + 0.28f * breath + if (state == ExperienceState.EMBRACING) 0.20f else 0f))

        // 拥抱阶段温柔前倾包覆；BLOOM 阶段扩张融入光海
        val targetScale = when {
            state == ExperienceState.BLOOM -> 1.32f
            state == ExperienceState.EMBRACING && healingStageIndex >= 2 -> 1.07f
            else -> 1.0f
        }
        currentHugScale = MathExt.lerp(currentHugScale, targetScale, dt * 1.8f)
        val bobY = 1.56f + sin(elapsedSec * 1.3f) * 0.035f
        val zPull = if (state == ExperienceState.EMBRACING && healingStageIndex >= 2) 0.18f else 0f

        silhouetteBillboard.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, bobY, zPull))
            setScaleVector(Vector3(currentHugScale + dissolve * 0.30f))
        }
        auraBillboard.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, bobY, zPull - 0.08f))
            setScaleVector(Vector3(currentHugScale * (1.0f + breath * 0.10f + dissolve * 0.45f)))
        }

        particleComp.isEmitting = visible && state != ExperienceState.RETURNING
        val emitRate = when {
            state == ExperienceState.BLOOM -> 110f
            state == ExperienceState.EMBRACING -> 26f + healingStageIndex * 8f
            else -> 18f
        }
        particleComp.birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, emitRate, emitRate)
        particleComp.mainSimulation.acceleration = if (state == ExperienceState.EMBRACING || state == ExperienceState.BLOOM) {
            Vector3(0f, 0.09f, 0.08f)
        } else {
            Vector3(0f, 0.06f, 0.02f)
        }
    }
}
