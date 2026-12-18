package com.yidianmofa.starpool.underwater.v3

import com.pico.spatial.core.ecs.DirectionalLightComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * Dual-scene V3 Underwater Environment Builder:
 *  - sea03 = false : sealed Astra R28 Shallow Reef assets & authentic shaders
 *  - sea03 = true  : Sea03 Living Ocean abyssal canyon & Voronoï optics
 */
object EnvironmentBuilderV3 {
    private const val USE_INLET_LAYOUT = true

    suspend fun buildBaseLightingAndSky(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
    ) {
        val mainScene = withContext(Dispatchers.IO) {
            bundle.loadModelSuspend(WorldSeedV3.MAIN_SCENE_KEY)
        }
        addEntity(mainScene)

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
        sea03: Boolean = false,
    ): Entity {
        val matSand = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEABED_SAND).apply {
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val uri = if (sea03) "asset://models/s03_sand.glb" else WorldSeedV3.MODEL_SEABED
        val seabed = withContext(Dispatchers.IO) { Entity.load(uri) }
        applyMaterialTreeV3(seabed, matSand)
        addEntity(seabed)
        return seabed
    }

    suspend fun addRocks(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
        sea03: Boolean = false,
    ): Entity {
        val matRock = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_ROCK).apply {
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val rockUri = when {
            sea03 -> "asset://models/s03_schist.glb"
            USE_INLET_LAYOUT -> "asset://models/v3_inlet_reef.glb"
            else -> WorldSeedV3.MODEL_ROCKS
        }
        val rocks = withContext(Dispatchers.IO) { Entity.load(rockUri) }
        applyMaterialTreeV3(rocks, matRock)
        addEntity(rocks)
        return rocks
    }

    suspend fun addSeagrassForest(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
        depthBanksEnabled: Boolean = true,
        sea03: Boolean = false,
    ): Entity {
        val matSeagrass = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled", if (causticsEnabled) 1.0f else 0.0f)
        }
        val grassUri = when {
            sea03 -> "asset://models/s03_eelgrass.glb"
            USE_INLET_LAYOUT -> "asset://models/v3_inlet_ribbons.glb"
            else -> WorldSeedV3.MODEL_SEAGRASS_FOREST
        }
        val seagrass = withContext(Dispatchers.IO) { Entity.load(grassUri) }
        applyMaterialTreeV3(seagrass, matSeagrass)
        addEntity(seagrass)
        if (depthBanksEnabled) {
            val banksUri = if (USE_INLET_LAYOUT) "asset://models/v3_inlet_distant.glb" else "asset://models/v3_depth_banks.glb"
            val banks = withContext(Dispatchers.IO) { Entity.load(banksUri) }
            applyMaterialTreeV3(banks, matSeagrass)
            addEntity(banks)
        }
        return seagrass
    }

    suspend fun addGodRays(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        sea03: Boolean = false,
    ): Entity {
        val matGodRays = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
            setBlendingMode(BlendingMode.ADD)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }
        val uri = if (sea03) "asset://models/s03_spark.glb" else WorldSeedV3.MODEL_GODRAYS
        val godRays = withContext(Dispatchers.IO) { Entity.load(uri) }
        applyMaterialTreeV3(godRays, matGodRays)
        addEntity(godRays)
        return godRays
    }

    /** Loads all static environment layers concurrently on IO threads and attaches in deterministic order. */
    suspend fun buildEnvironmentFast(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean = true,
        depthBanksEnabled: Boolean = true,
        sea03: Boolean = false,
    ) = coroutineScope {
        val mainDef = async(Dispatchers.IO) { bundle.loadModelSuspend(WorldSeedV3.MAIN_SCENE_KEY) }
        val skyDef = async(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SKY) }
        val oceanDef = async(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_OCEAN_SURFACE) }
        val sandDef = async(Dispatchers.IO) {
            Entity.load(if (sea03) "asset://models/s03_sand.glb" else WorldSeedV3.MODEL_SEABED)
        }
        val rockDef = async(Dispatchers.IO) {
            val uri = when {
                sea03 -> "asset://models/s03_schist.glb"
                USE_INLET_LAYOUT -> "asset://models/v3_inlet_reef.glb"
                else -> WorldSeedV3.MODEL_ROCKS
            }
            Entity.load(uri)
        }
        val grassDef = async(Dispatchers.IO) {
            val uri = when {
                sea03 -> "asset://models/s03_eelgrass.glb"
                USE_INLET_LAYOUT -> "asset://models/v3_inlet_ribbons.glb"
                else -> WorldSeedV3.MODEL_SEAGRASS_FOREST
            }
            Entity.load(uri)
        }
        val banksDef = if (depthBanksEnabled) {
            async(Dispatchers.IO) {
                Entity.load(if (USE_INLET_LAYOUT) "asset://models/v3_inlet_distant.glb" else "asset://models/v3_depth_banks.glb")
            }
        } else {
            null
        }
        val raysDef = async(Dispatchers.IO) {
            Entity.load(if (sea03) "asset://models/s03_spark.glb" else WorldSeedV3.MODEL_GODRAYS)
        }

        val matSky = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SKY).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val matOcean = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_SURFACE).apply {
            setCullingMode(MaterialCullingMode.NONE)
        }
        val cVal = if (causticsEnabled) 1.0f else 0.0f
        val matSand = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEABED_SAND).apply {
            setParameter("causticsEnabled", cVal)
        }
        val matRock = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_ROCK).apply {
            setParameter("causticsEnabled", cVal)
        }
        val matSeagrass = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled", cVal)
        }
        val matGodRays = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
            setBlendingMode(BlendingMode.ADD)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }

        addEntity(mainDef.await())
        addEntity(
            Entity().apply {
                components.set(DirectionalLightComponent(Color4(0.95f, 0.96f, 0.88f, 1f), 2000f, false))
                components.get<TransformComponent>()?.setQuaternion(EulerAngles(-52f, -32f, 0f).toQuat())
            },
        )
        addEntity(
            Entity().apply {
                components.set(DirectionalLightComponent(Color4(0.14f, 0.52f, 0.62f, 1f), 620f, false))
                components.get<TransformComponent>()?.setQuaternion(EulerAngles(45f, 145f, 0f).toQuat())
            },
        )
        val skyDome = skyDef.await()
        val oceanSurface = oceanDef.await()
        if (sea03) {
            // The shallow dome (26 m) and surface (4.35 m) intersect the deep whale path.
            val scale = OceanDirector15.DOME_RADIUS / 26f
            skyDome.components.get<TransformComponent>()?.setScaleVector(Vector3(scale,scale,scale))
            oceanSurface.components.get<TransformComponent>()?.apply {
                setPosition(Vector3(0f, OceanDirector15.SURFACE_HEIGHT - 4.35f, 0f))
                setScaleVector(Vector3(scale, 1f, scale))
            }
        }
        applyMaterialTreeV3(skyDome, matSky)
        addEntity(skyDome)
        applyMaterialTreeV3(oceanSurface, matOcean)
        addEntity(oceanSurface)
        val seabed = sandDef.await(); applyMaterialTreeV3(seabed, matSand); addEntity(seabed)
        val rocks = rockDef.await(); applyMaterialTreeV3(rocks, matRock); addEntity(rocks)
        val seagrass = grassDef.await(); applyMaterialTreeV3(seagrass, matSeagrass); addEntity(seagrass)
        if (banksDef != null) {
            val banks = banksDef.await(); applyMaterialTreeV3(banks, matSeagrass); addEntity(banks)
        }
        val rays = raysDef.await(); applyMaterialTreeV3(rays, matGodRays); addEntity(rays)
    }
}
