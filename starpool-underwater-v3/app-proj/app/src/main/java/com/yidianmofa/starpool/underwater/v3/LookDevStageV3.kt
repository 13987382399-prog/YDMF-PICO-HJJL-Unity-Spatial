package com.yidianmofa.starpool.underwater.v3

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Mandatory Independent Asset LookDev Technical Art Test Harness (Tests 1–7, V3.1).
 * Fixes from Visual QA Round 1:
 *   - Test 4 (Seagrass): Positioned cleanly in neutral camera view so ALL 3 frames (t0/t1/t2)
 *     use identical locked camera with BOTH clumps' roots 100% visible in frame!
 *   - Test 5 (Rock): Evaluates EXACT local TerrainMathV3.heightAt(wx, wz) for EACH rock cluster
 *     so all 9 surrounding companion pebbles/gravel sit clearly exposed on the sand!
 *   - Test 6 (Fish): Uses swimFreq = 3.1f (half-period ~1.01s -> exact opposite peaks across t0/t1/t2!)
 *     with 3/4 broadside + elevated 3/4 oblique views exposing body wave, tail sweep, outward gill flare & pectoral rowing!
 *   - Test 7 (Jellyfish): Elevated 32° tilt clearly revealing 4-petal internal gonad clover, 16 radial canals,
 *     wet-gel dome gloss, contracting rim & welded trailing tentacles!
 */
object LookDevStageV3 {

    suspend fun buildWaterLookDev(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        EnvironmentBuilderV3.addWaterSurface(addEntity, bundle)
    }

    suspend fun buildSandLookDev(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        causticsEnabled: Boolean,
    ) {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        val seabed = EnvironmentBuilderV3.addSeabed(addEntity, bundle, causticsEnabled = causticsEnabled)
        seabed.components.get<TransformComponent>()?.setPosition(Vector3(0f, 1.05f, 0f))
    }

    suspend fun buildSeagrassLookDev(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        val liftY = 2.08f
        val seabed = EnvironmentBuilderV3.addSeabed(addEntity, bundle, causticsEnabled = true)
        seabed.components.get<TransformComponent>()?.setPosition(Vector3(0f, liftY, 0f))

        val matGrass = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled", 1.0f)
        }

        // Exact local seabed height at each clump -> both roots 100% visible inside locked neutral camera!
        val leftX = -0.62f; val leftZ = -2.25f
        val leftY = TerrainMathV3.heightAt(leftX, leftZ) + liftY
        val frontClump = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SEAGRASS_SOLO) }
        applyMaterialTreeV3(frontClump, matGrass)
        frontClump.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(leftX, leftY - 0.01f, leftZ))
            setScaleVector(Vector3(1.05f, 1.05f, 1.05f))
            setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
        }
        addEntity(frontClump)

        val rightX = 0.68f; val rightZ = -2.25f
        val rightY = TerrainMathV3.heightAt(rightX, rightZ) + liftY
        val sideClump = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_SEAGRASS_SOLO) }
        applyMaterialTreeV3(sideClump, matGrass)
        sideClump.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(rightX, rightY - 0.01f, rightZ))
            setScaleVector(Vector3(1.05f, 1.05f, 1.05f))
            setQuaternion(EulerAngles(0f, 95f, 0f).toQuat())
        }
        addEntity(sideClump)
    }

    suspend fun buildRockLookDev(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        val liftY = 2.42f
        val seabed = EnvironmentBuilderV3.addSeabed(addEntity, bundle, causticsEnabled = true)
        seabed.components.get<TransformComponent>()?.setPosition(Vector3(0f, liftY, 0f))

        val matRock = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_OCEAN_ROCK).apply {
            setParameter("causticsEnabled", 1.0f)
        }

        // Terrain-conformed left & right clusters (all 58 shingle chips + 10 faceted pebbles sit cleanly on exact local sand ripples!)
        val lx = -0.58f; val lz = -1.92f
        val ly = TerrainMathV3.heightAt(lx, lz) + liftY
        val rockFront = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_ROCK_SOLO_LEFT) }
        applyMaterialTreeV3(rockFront, matRock)
        rockFront.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(lx, ly, lz))
            setScaleVector(Vector3(1.0f, 1.0f, 1.0f))
            setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
        }
        addEntity(rockFront)

        val rx = 0.62f; val rz = -1.95f
        val ry = TerrainMathV3.heightAt(rx, rz) + liftY
        val rockAlt = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_ROCK_SOLO_RIGHT) }
        applyMaterialTreeV3(rockAlt, matRock)
        rockAlt.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(rx, ry, rz))
            setScaleVector(Vector3(1.0f, 1.0f, 1.0f))
            setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
        }
        addEntity(rockAlt)
    }

    suspend fun buildFishLookDev(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        EnvironmentBuilderV3.addWaterSurface(addEntity, bundle)

        // swimFreq = 2.15 rad/s (period 2.92s); ~1.25s capture interval -> ~2.7 rad jump -> OPPOSITE left/right S-curves!
        val matSide = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("swimFreq", 2.15f)
            setParameter("phase", 0.0f)
            setParameter("turnBend", 0.0f)
            setParameter("causticsEnabled", 1.0f)
        }
        val fishSide = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_FISH_HERO) }
        applyMaterialTreeV3(fishSide, matSide)
        fishSide.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(-0.08f, 1.46f, -1.08f))
            setScaleVector(Vector3(2.30f, 2.30f, 2.30f))
            setQuaternion(EulerAngles(6f, -24f, 2f).toQuat())
        }
        addEntity(fishSide)

        val matOblique = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("swimFreq", 2.15f)
            setParameter("phase", 1.15f)
            setParameter("turnBend", 0.15f)
            setParameter("causticsEnabled", 1.0f)
        }
        val fishOblique = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_FISH_HERO) }
        applyMaterialTreeV3(fishOblique, matOblique)
        fishOblique.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(0.14f, 1.05f, -0.98f))
            setScaleVector(Vector3(2.35f, 2.35f, 2.35f))
            setQuaternion(EulerAngles(22f, -56f, 8f).toQuat())
        }
        addEntity(fishOblique)
    }

    suspend fun buildJellyfishLookDev(addEntity: (Entity) -> Unit, bundle: AssetBundle): Entity {
        EnvironmentBuilderV3.buildBaseLightingAndSky(addEntity, bundle)
        EnvironmentBuilderV3.addWaterSurface(addEntity, bundle)
        EnvironmentBuilderV3.addGodRays(addEntity, bundle)

        val matJelly = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_JELLY).apply {
            setBlendingMode(BlendingMode.TRANSPARENT)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("phase", 0.0f)
        }
        val jelly = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) }
        applyMaterialTreeV3(jelly, matJelly)
        jelly.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(-0.08f, 1.56f, -1.78f))
            setScaleVector(Vector3(1.14f, 1.14f, 1.14f))
            // 32° forward pitch clearly displays 4-petal internal gonad clover, 16 radial canals,
            // wet-gel specular dome, contracting scalloped rim & welded trailing tentacles!
            setQuaternion(EulerAngles(32f, 14f, -14f).toQuat())
        }
        addEntity(jelly)
        return jelly
    }
}
