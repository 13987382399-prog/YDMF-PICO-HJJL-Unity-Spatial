package com.yidianmofa.starpool.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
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
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Int3
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.state.ExperienceState
import com.yidianmofa.starpool.state.SwimIntensity

/**
 * 原生水下粒子特效系统（使用 Gloria 09-气泡.png & 10-微光粒子.png 透明水彩贴图）：
 * 1. 环境漂浮微光花瓣（秘境阶段加密；回归现实后在真实房间里残留 20% 暖金花瓣 2 秒）
 * 2. 划水气泡发射器（挂于活跃手掌位置，按轻/中/猛三档瞬间调节发射量与尺寸）
 * 3. 入水瞬间气泡涌动
 */
class WaterFx(private val sceneRoot: Entity) {
    private val ambientEntity: Entity
    private val ambientComp: ParticleComponent

    private val bubbleEntity: Entity
    private val bubbleComp: ParticleComponent
    private var bubbleBurstSec = 0f

    init {
        val bubbleTex = runCatching {
            TextureResource.load("textures/bubble.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val petalTex = runCatching {
            TextureResource.load("textures/glow_petal.png", LoadType.FROM_ASSETS)
        }.getOrNull()

        ambientComp = ParticleComponent().apply {
            isEmitting = false
            isLoop = true
            isMainSimulationEnabled = true
            emitterShape = ParticleEmitterShape(
                type = ParticleEmitterShapeType.BOX,
                size = Vector3(4.5f, 2.6f, 4.5f),
                emissionLocation = ParticleEmissionLocation.VOLUME,
                vertexCount = Int3(1, 1, 1),
                emissionSpace = ParticleEmissionSpace.WORLD,
                emissionDirection = Vector3(0f, 1f, 0f),
                radialSpan = 360f,
                torusInnerRadius = 0f,
            )
            birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 24f, 24f)
            mainSimulation.apply {
                startColor = ParticleColorVaryingProperty(
                    ParticleVaryingPropertyType.CONSTANT,
                    Color4(0.96f, 1.0f, 0.88f, 0.72f),
                )
                startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.055f, 0.115f)
                startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.03f, 0.10f)
                lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 2.8f, 4.8f)
                isMotionEnabled = true
                acceleration = Vector3(0f, 0.03f, 0f)
                material.apply {
                    materialType = ParticleMaterialType.DEFAULT_UNLIT
                    blendingMode = ParticleBlendingMode.ADDITIVE
                    if (petalTex != null) baseColorMap = petalTex
                }
            }
        }
        ambientEntity = Entity().apply {
            setName("AmbientGlowPetals")
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, -1.2f))
            components[ParticleComponent::class.java] = ambientComp
        }
        sceneRoot.addChild(ambientEntity)

        bubbleComp = ParticleComponent().apply {
            isEmitting = false
            isLoop = true
            isMainSimulationEnabled = true
            emitterShape = ParticleEmitterShape(
                type = ParticleEmitterShapeType.BOX,
                size = Vector3(2.2f, 0.7f, 1.6f),
                emissionLocation = ParticleEmissionLocation.VOLUME,
                vertexCount = Int3(1, 1, 1),
                emissionSpace = ParticleEmissionSpace.WORLD,
                emissionDirection = Vector3(0f, 1f, 0f),
                radialSpan = 360f,
                torusInnerRadius = 0f,
            )
            birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 18f, 18f)
            mainSimulation.apply {
                startColor = ParticleColorVaryingProperty(
                    ParticleVaryingPropertyType.CONSTANT,
                    Color4(0.88f, 0.96f, 1.0f, 0.78f),
                )
                startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.024f, 0.058f)
                startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.14f, 0.35f)
                lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.9f, 1.8f)
                isMotionEnabled = true
                acceleration = Vector3(0f, 0.32f, 0f)
                material.apply {
                    materialType = ParticleMaterialType.DEFAULT_UNLIT
                    blendingMode = ParticleBlendingMode.ALPHA
                    if (bubbleTex != null) baseColorMap = bubbleTex
                }
            }
        }
        bubbleEntity = Entity().apply {
            setName("SwimBubbles")
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, -0.2f, -0.6f))
            components[ParticleComponent::class.java] = bubbleComp
        }
        sceneRoot.addChild(bubbleEntity)
    }

    fun triggerDiveSplash(hmdPos: Vector3) {
        bubbleEntity.components[TransformComponent::class.java]?.setPosition(
            Vector3(hmdPos.x, hmdPos.y - 0.55f, hmdPos.z - 1.1f),
        )
        bubbleComp.birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 34f, 34f)
        bubbleComp.isEmitting = true
        bubbleBurstSec = 1.2f
    }

    fun spawnSwimBubbles(intensity: SwimIntensity, handPos: Vector3?) {
        if (intensity == SwimIntensity.NONE) return
        if (handPos != null) {
            bubbleEntity.components[TransformComponent::class.java]?.setPosition(handPos)
        }
        val (rate, dur) = when (intensity) {
            SwimIntensity.LIGHT -> 18f to 0.25f
            SwimIntensity.MEDIUM -> 42f to 0.38f
            SwimIntensity.STRONG -> 80f to 0.55f
            SwimIntensity.NONE -> 0f to 0f
        }
        bubbleComp.birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, rate, rate)
        bubbleComp.isEmitting = true
        bubbleBurstSec = maxOf(bubbleBurstSec, dur)
    }

    fun tick(
        dt: Float,
        state: ExperienceState,
        worldFadeAlpha: Float,
        courseProgress: Float,
        residualParticleAlpha: Float,
        preCueFlowForward: Boolean,
    ) {
        if (bubbleBurstSec > 0f) {
            bubbleBurstSec -= dt
            if (bubbleBurstSec <= 0f) {
                bubbleComp.isEmitting = false
            }
        }

        val showAmbient = worldFadeAlpha > 0.1f || residualParticleAlpha > 0.02f
        ambientComp.isEmitting = showAmbient
        if (!showAmbient) return

        val rate = when {
            residualParticleAlpha > 0.02f -> 14f
            state == ExperienceState.BLOOM -> 90f
            state == ExperienceState.EMBRACING -> 60f
            courseProgress > 0.70f -> 48f
            else -> 24f
        }
        ambientComp.birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, rate, rate)

        // 回归阶段在真实房间里留下 20% 暖金花瓣；预兆期粒流朝前方引导
        val alpha = if (worldFadeAlpha > 0.1f) worldFadeAlpha * 0.72f else residualParticleAlpha
        val tint = if (state in setOf(ExperienceState.EMBRACING, ExperienceState.BLOOM, ExperienceState.RETURNING, ExperienceState.ENDED)) {
            Color4(1.0f, 0.88f, 0.62f, alpha)
        } else {
            Color4(0.92f, 1.0f, 0.94f, alpha)
        }
        ambientComp.mainSimulation.startColor = ParticleColorVaryingProperty(ParticleVaryingPropertyType.CONSTANT, tint)
        ambientComp.mainSimulation.acceleration = if (preCueFlowForward) {
            Vector3(0f, 0.02f, -0.35f)
        } else {
            Vector3(0f, 0.03f, 0f)
        }
    }
}
