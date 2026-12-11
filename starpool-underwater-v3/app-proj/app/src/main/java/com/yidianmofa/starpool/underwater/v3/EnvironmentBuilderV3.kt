package com.yidianmofa.starpool.underwater.v3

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
 * Modular, low-coupling V3 Underwater Environment Builder.
 * Each subsystem (Sky, WaterSurface, Seabed, Rocks, Seagrass, GodRays) can be enabled,
 * replaced, or toggled with decoupled `causticsEnabled` independently for LookDev QA!
 */
object EnvironmentBuilderV3 {
    suspend fun buildBaseLightingAndSky(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
    ) {
        val mainScene = withContext(Dispatchers.IO) {
            bundle.loadModelSuspend(WorldSeedV3.MAIN_SCENE_KEY)
        }
        addEntity(mainScene)

        // Unified directional sun matching uwSunDir() = normalize(-0.52, 0.80, -0.30)
        val sunLight = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.95f, 0.96f, 0.88f, 1f), 2000f, false))
            components.get<TransformComponent>()?.setQuaternion(EulerAngles(-52f, -32f, 0f).toQuat())
        }
        val bounceLight = Entity().apply {
            components.set(DirectionalLightComponent(Color4(0.14f, 0.52f, 0.62f, 1f), 620f, false))
            components.get<TransformComponent>()?.setQuaternion(EulerAngles(45f, 145f, 0f).toQuat())
        }
        addEntity(sunLight)
        addEntity(bounceLight)

        val matSky = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SKY).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val skyDome = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SKY) }
        applyMaterialTreeV3(skyDome, matSky)
        addEntity(skyDome)
    }

    suspend fun addWaterSurface(addEntity: (Entity) -> Unit, bundle: AssetBundle): Entity {
        val matOcean = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_SURFACE).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val oceanSurface = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_OCEAN_SURFACE) }
        applyMaterialTreeV3(oceanSurface, matOcean)
        addEntity(oceanSurface)
        return oceanSurface
    }

    suspend fun addSeabed(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
    ): Entity {
        val matSand = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEABED_SAND).apply {
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val seabed = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SEABED) }
        applyMaterialTreeV3(seabed, matSand)
        addEntity(seabed)
        return seabed
    }

    suspend fun addRocks(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
    ): Entity {
        val matRock = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_ROCK).apply {
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val rocks = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_ROCKS) }
        applyMaterialTreeV3(rocks, matRock)
        addEntity(rocks)
        return rocks
    }

    suspend fun addSeagrassForest(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
    ): Entity {
        val matSeagrass = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val seagrass = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SEAGRASS_FOREST) }
        applyMaterialTreeV3(seagrass, matSeagrass)
        addEntity(seagrass)
        return seagrass
    }

    suspend fun addGodRays(addEntity: (Entity) -> Unit, bundle: AssetBundle): Entity {
        val matGodRays = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
            setBlendingMode(BlendingMode.ADD)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }
        val godRays = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_GODRAYS) }
        applyMaterialTreeV3(godRays, matGodRays)
        addEntity(godRays)
        return godRays
    }
}
