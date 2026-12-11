package com.yidianmofa.starpool.underwater.v2

import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Modular OceanSystem + SeabedAndRocks builder for Stage 1..5.
 */
object OceanEnvironmentBuilder {
    suspend fun buildStage1Environment(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        includeRocks: Boolean = true,
        includeGodRays: Boolean = true,
    ) {
        // 1. Stage IBL from Main scene
        val mainScene = withContext(Dispatchers.IO) {
            bundle.loadModelSuspend(WorldSeed.MAIN_SCENE_KEY)
        }
        addEntity(mainScene)

        // 2. Unified directional sun (upper-left) & cool seabed bounce light for any PBR elements
        val sunLight = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.86f, 0.96f, 0.94f, 1f), 2000f, false))
            components.get<TransformComponent>()?.setQuaternion(EulerAngles(-48f, -38f, 0f).toQuat())
        }
        val bounceLight = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.18f, 0.56f, 0.64f, 1f), 650f, false))
            components.get<TransformComponent>()?.setQuaternion(EulerAngles(45f, 140f, 0f).toQuat())
        }
        addEntity(sunLight)
        addEntity(bounceLight)

        // 3. Seamless 360 Underwater Sky Dome (exact WaterScatterColor matching exp(-sigma*d))
        val matSky = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_SKY).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val skyDome = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_sky_dome.glb") }
        applyMaterialTree(skyDome, matSky)
        addEntity(skyDome)

        // 4. 3-Layer Gerstner Ocean Surface Underside (Snell's window + TIR)
        val matOcean = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_OCEAN_SURFACE).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val oceanSurface = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_ocean_surface.glb") }
        applyMaterialTree(oceanSurface, matOcean)
        addEntity(oceanSurface)

        // 5. 4-Layer Procedural Sand Seabed (macro dunes + geometric & normal ripples + micro grains + caustics)
        val matSand = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_SEABED_SAND)
        val seabed = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_seabed.glb") }
        applyMaterialTree(seabed, matSand)
        addEntity(seabed)

        // 6. Eroded Triplanar Ocean Rocks (embedded 18%-35% in exact seabed heightfield)
        if (includeRocks) {
            val matRock = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_OCEAN_ROCK)
            val rocks = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_rocks.glb") }
            applyMaterialTree(rocks, matRock)
            addEntity(rocks)
        }

        // 7. Volumetric Diagonal God Rays from upper-left
        if (includeGodRays) {
            val matGodRays = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_GOD_RAYS).apply {
                setBlendingMode(BlendingMode.ADD)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
            }
            val godRays = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_godrays.glb") }
            applyMaterialTree(godRays, matGodRays)
            addEntity(godRays)
        }
    }
}
