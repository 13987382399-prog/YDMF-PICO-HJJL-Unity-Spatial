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

/** Suspended marine snow; the intermittent air pockets live in ReefBubbles. */
object MarineParticlesBuilder {
    fun build(addEntity: (Entity) -> Unit) {
        val moteTex = TextureResource.load("sprites/mote.png")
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
}
