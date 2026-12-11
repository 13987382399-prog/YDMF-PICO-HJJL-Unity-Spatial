package com.yidianmofa.starpool.underwater.v2

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ParticleComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.particle.ParticleBlendingMode
import com.pico.spatial.core.ecs.particle.ParticleColorGradient
import com.pico.spatial.core.ecs.particle.ParticleColorMode
import com.pico.spatial.core.ecs.particle.ParticleColorType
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

/**
 * Section 10: Restrained low-density suspended marine snow & delicate rising bubbles.
 * No dense white-dot spam or cheap bright glow!
 */
object MarineParticlesBuilder {
    fun build(addEntity: (Entity) -> Unit) {
        val bubbleTex = TextureResource.load("sprites/bubble.png")
        val moteTex = TextureResource.load("sprites/mote.png")

        // 1. Delicate sparse bubble trails rising in mid-water (matching reference image!)
        addEntity(
            createBubbleStream(
                pos = Vector3(0.42f, -0.65f, -4.6f),
                boxSize = Vector3(1.8f, 0.4f, 1.8f),
                birthRate = 2.8f,
                maxCount = 24,
                tex = bubbleTex,
            )
        )
        addEntity(
            createBubbleStream(
                pos = Vector3(-1.25f, -0.35f, -3.9f),
                boxSize = Vector3(1.4f, 0.3f, 1.4f),
                birthRate = 1.8f,
                maxCount = 18,
                tex = bubbleTex,
            )
        )

        // 2. Low-density suspended organic marine snow drifting gently with sea current
        addEntity(
            Entity().apply {
                components[TransformComponent::class.java] = TransformComponent().apply {
                    setPosition(Vector3(0f, 0.85f, -4.8f))
                }
                components[ParticleComponent::class.java] = ParticleComponent().apply {
                    isEmitting = true
                    isLoop = true
                    isMainSimulationEnabled = true
                    emitterShape = ParticleEmitterShape(
                        type = ParticleEmitterShapeType.BOX,
                        size = Vector3(10.0f, 4.5f, 10.0f),
                        emissionLocation = ParticleEmissionLocation.VOLUME,
                        vertexCount = Int3(1, 1, 1),
                        emissionSpace = ParticleEmissionSpace.WORLD,
                        emissionDirection = Vector3(0.85f, 0.12f, 0.25f),
                        radialSpan = 360f,
                        torusInnerRadius = 0f,
                    )
                    birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, 11f, 11f)
                    mainSimulation.apply {
                        maxParticleCount = 95
                        isVisible = true
                        startColor = ParticleColorVaryingProperty(
                            type = ParticleVaryingPropertyType.RANDOM,
                            value = Color4(0.55f, 0.84f, 0.86f, 0.28f),
                            range = Color4(0.75f, 0.90f, 0.82f, 0.42f),
                        )
                        startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.010f, 0.026f)
                        startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.05f, 0.14f)
                        lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 5.5f, 9.5f)
                        emitSpreadingAngle = 32f
                        isMotionEnabled = true
                        acceleration = Vector3(0.015f, -0.005f, 0.005f)
                        isColorGradientEnabled = true
                        colorGradient = ParticleColorGradient(
                            colorType = ParticleColorType.LINEAR,
                            startColor = Color4(0.85f, 0.96f, 0.95f, 0.48f),
                            endColor = Color4(0.55f, 0.85f, 0.88f, 0f),
                        )
                        material.apply {
                            materialType = ParticleMaterialType.DEFAULT_UNLIT
                            blendingMode = ParticleBlendingMode.ADDITIVE
                            colorMode = ParticleColorMode.MULTIPLY
                            baseColorMap = moteTex
                        }
                    }
                }
            }
        )
    }

    private fun createBubbleStream(
        pos: Vector3,
        boxSize: Vector3,
        birthRate: Float,
        maxCount: Int,
        tex: TextureResource,
    ): Entity = Entity().apply {
        components[TransformComponent::class.java] = TransformComponent().apply {
            setPosition(pos)
        }
        components[ParticleComponent::class.java] = ParticleComponent().apply {
            isEmitting = true
            isLoop = true
            isMainSimulationEnabled = true
            emitterShape = ParticleEmitterShape(
                type = ParticleEmitterShapeType.BOX,
                size = boxSize,
                emissionLocation = ParticleEmissionLocation.VOLUME,
                vertexCount = Int3(1, 1, 1),
                emissionSpace = ParticleEmissionSpace.WORLD,
                emissionDirection = Vector3(0.16f, 1.0f, 0.05f),
                radialSpan = 360f,
                torusInnerRadius = 0f,
            )
            birthRateFull = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.CONSTANT, birthRate, birthRate)
            mainSimulation.apply {
                maxParticleCount = maxCount
                isVisible = true
                startColor = ParticleColorVaryingProperty(
                    type = ParticleVaryingPropertyType.CONSTANT,
                    value = Color4(0.75f, 0.94f, 0.96f, 0.55f),
                )
                startSize = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.018f, 0.048f)
                startSpeed = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 0.24f, 0.44f)
                lifetime = ParticleFloatVaryingProperty(ParticleVaryingPropertyType.RANDOM, 5.5f, 8.5f)
                emitSpreadingAngle = 10f
                isMotionEnabled = true
                acceleration = Vector3(0.04f, 0.06f, 0.01f)
                isColorGradientEnabled = true
                colorGradient = ParticleColorGradient(
                    colorType = ParticleColorType.LINEAR,
                    startColor = Color4(0.90f, 0.98f, 1.0f, 0.65f),
                    endColor = Color4(0.75f, 0.95f, 0.98f, 0f),
                )
                material.apply {
                    materialType = ParticleMaterialType.DEFAULT_UNLIT
                    blendingMode = ParticleBlendingMode.ADDITIVE
                    colorMode = ParticleColorMode.MULTIPLY
                    baseColorMap = tex
                }
            }
        }
    }
}
