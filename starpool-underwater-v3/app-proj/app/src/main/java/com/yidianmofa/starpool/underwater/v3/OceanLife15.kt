package com.yidianmofa.starpool.underwater.v3

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/**
 * High-speed async + clone ECS binder for Sea03 Living Ocean:
 *  - FloraLayout15   : shared prototype cloning for 28 coral/fan clusters
 *  - FluidBoids15    : 32 interactive Reynolds boids (catch/orbit/drag/scatter) via cloned mesh
 *  - OceanDirector15 : wildlife director + native 12-bone skeletal humpback whale animation
 */
internal class OceanLife15 {
    private class EntityRig(val tr: TransformComponent, val mat: ShaderGraphMaterial)
    private class JellyRig(val tr: TransformComponent, val mat: ShaderGraphMaterial, var lastPhase: Float = -1f)

    private var boids = FluidBoids15()
    private val cadence = ShoalCadence(boids.boids.size)
    private var lastPart = Float.NaN
    private var lastBend = Float.NaN
    private var director = OceanDirector15()

    private val boidRigs = ArrayList<EntityRig>(32)
    private val interactiveBoidList = ArrayList<Pair<Int, Entity>>(12)
    private val streams = ArrayList<EntityRig>(10)
    private lateinit var turtleRig: EntityRig
    private lateinit var mantaRig: EntityRig
    private lateinit var sharkRig: EntityRig
    private var whaleTr: TransformComponent? = null
    private var whaleAnimCtrl: AnimationPlaybackController? = null
    private val jellyRigs = ArrayList<JellyRig>(2)
    private val plumeTransforms = ArrayList<TransformComponent>(8)
    private var lastT = 0f
    private var lastEcoPulse = 0f

    var heroJellyEntity: Entity? = null
        private set
    var heroTurtleEntity: Entity? = null
        private set
    var heroMantaEntity: Entity? = null
        private set
    var heroWhaleEntity: Entity? = null
        private set

    val boidEntities: List<Pair<Int, Entity>>
        get() = interactiveBoidList

    suspend fun spawn(add: (Entity) -> Unit, bundle: AssetBundle, addReef: (Entity) -> Unit) = coroutineScope {
        boids = FluidBoids15()
        director = OceanDirector15()
        boidRigs.clear()
        interactiveBoidList.clear()
        streams.clear()
        lastPart = Float.NaN
        lastBend = Float.NaN
        jellyRigs.clear()
        plumeTransforms.clear()
        heroJellyEntity = null
        heroTurtleEntity = null
        heroMantaEntity = null
        heroWhaleEntity = null
        whaleAnimCtrl = null
        lastT = 0f
        lastEcoPulse = 0f

        val uniqueClusterMeshes = FloraLayout15.clusteredSpecs.map { it.mesh }.distinct()

        // Launch all unique asset decodes concurrently across IO workers
        val bedDefs = FloraLayout15.worldBedMeshes.map { bed ->
            bed to async(Dispatchers.IO) { Entity.load("asset://models/$bed.glb") }
        }
        val clusterProtoDefs = uniqueClusterMeshes.associateWith { meshName ->
            async(Dispatchers.IO) { Entity.load("asset://models/$meshName.glb") }
        }
        val streamDefs = (0..9).map { sid ->
            sid to async(Dispatchers.IO) { Entity.load("asset://models/s03_stream_$sid.glb") }
        }
        val boidProtoDef = async(Dispatchers.IO) { Entity.load("asset://models/v3_reef_silver.glb") }
        val turtleDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_turtle.glb") }
        val mantaDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_manta.glb") }
        val sharkDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_shark.glb") }
        val whaleDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_whale_rigged.glb") }
        val jellyDefs = listOf(
            async(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) },
            async(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) },
        )
        val gasProtoDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_gas.glb") }

        val floraMat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled", 1f)
        }
        for ((_, def) in bedDefs) {
            val e = def.await()
            applyMaterialTreeV3(e, floraMat)
            e.components.get<TransformComponent>()?.apply {
                setPosition(Vector3(0f, 0f, 0f))
                setScaleVector(Vector3(1f, 1f, 1f))
                setQuaternion(EulerAngles(0f, 0f, 0f).toQuat())
            }
            addReef(e)
        }

        val clusterProtos = HashMap<String, Entity>(uniqueClusterMeshes.size)
        for ((meshName, def) in clusterProtoDefs) {
            clusterProtos[meshName] = def.await()
        }
        val clusterCloneOpts = Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = true)
        val usedProto = HashSet<String>(uniqueClusterMeshes.size)
        for ((index, spec) in FloraLayout15.clusteredSpecs.withIndex()) {
            if (index % 6 == 0) delay(8L)
            val proto = clusterProtos.getValue(spec.mesh)
            val e = if (usedProto.add(spec.mesh)) {
                proto
            } else {
                proto.clone(clusterCloneOpts) ?: withContext(Dispatchers.IO) { Entity.load("asset://models/${spec.mesh}.glb") }
            }
            applyMaterialTreeV3(e, floraMat)
            e.components.get<TransformComponent>()?.apply {
                setPosition(Vector3(spec.x, spec.y, spec.z))
                setScaleVector(Vector3(spec.scale, spec.scale, spec.scale))
                setQuaternion(EulerAngles(spec.pitchX, spec.yawDeg, spec.rollZ).toQuat())
            }
            addReef(e)
        }

        fun bindLoadedFish(e: Entity, sx: Float, sy: Float = sx, sz: Float = sx): EntityRig {
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("causticsEnabled", 1f)
            }
            applyMaterialTreeV3(e, mat)
            val tr = checkNotNull(e.components.get<TransformComponent>())
            tr.setScaleVector(Vector3(sx, sy, sz))
            add(e)
            return EntityRig(tr, mat)
        }

        val protoBoid = boidProtoDef.await()
        val boidCloneOpts = Entity.CloneOptions(recursive = true, shouldShareMaterialInstance = false)
        for ((idx, b) in boids.boids.withIndex()) {
            if (idx % 6 == 0) delay(8L)
            val k = b.scale
            val e = if (idx == 0) {
                protoBoid
            } else {
                protoBoid.clone(boidCloneOpts) ?: withContext(Dispatchers.IO) { Entity.load("asset://models/v3_reef_silver.glb") }
            }
            if (idx < 12) {
                if (e.enableSpatialTap(0.28f, 0f, "boid_$idx")) {
                    interactiveBoidList.add(b.id to e)
                }
            }
            boidRigs.add(bindLoadedFish(e, k * 1.12f, k * 0.68f, k * 0.78f))
        }

        for ((_, def) in streamDefs) {
            streams.add(bindLoadedFish(def.await(), 1f))
        }

        val turtleEnt = turtleDef.await()
        if (turtleEnt.enableSpatialTap(0.58f, 0f, "turtle")) heroTurtleEntity = turtleEnt
        turtleRig = bindLoadedFish(turtleEnt, 0.94f)

        val mantaEnt = mantaDef.await()
        if (mantaEnt.enableSpatialTap(1.05f, 0f, "manta")) heroMantaEntity = mantaEnt
        mantaRig = bindLoadedFish(mantaEnt, 2.40f)

        sharkRig = bindLoadedFish(sharkDef.await(), 1.50f)

        // Native 12-bone skeletal humpback whale: preserve glTF PBR + skeletal skinning
        val whaleEnt = whaleDef.await()
        whaleEnt.components.get<TransformComponent>()?.setScaleVector(Vector3(14f, 14f, 14f))
        if (whaleEnt.enableSpatialTap(2.6f, 0f, "whale")) heroWhaleEntity = whaleEnt
        add(whaleEnt)
        whaleTr = whaleEnt.components.get<TransformComponent>()
        val skelRoot = whaleEnt.findSkeletonRootEntity().firstOrNull()
            ?: whaleEnt.findSkinnedMeshEntity().firstOrNull()
            ?: whaleEnt
        val anims = skelRoot.getAnimationResources()
        val firstAnim = anims.firstOrNull()
        if (firstAnim != null) {
            whaleAnimCtrl = skelRoot.playAnimation(firstAnim)
        }
        Log.i(
            "Sea03",
            "Whale skeletal rig ready: anims=${anims.size} duration=${whaleAnimCtrl?.getDuration() ?: 0f} valid=${whaleAnimCtrl?.valid ?: false}",
        )

        val jellyEnts = jellyDefs.awaitAll()
        for ((idx, j) in director.jellies.withIndex()) {
            val isHero = idx == 0
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_JELLY).apply {
                setBlendingMode(BlendingMode.TRANSPARENT)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("phase", if (isHero) 0f else 0.55f)
                setParameter("reactionEnabled", if (isHero) 1f else 0f)
            }
            val e = jellyEnts[idx]
            applyMaterialTreeV3(e, mat)
            val tr = checkNotNull(e.components.get<TransformComponent>())
            tr.setScaleVector(Vector3(j.scale, j.scale, j.scale))
            if (isHero && e.enableJellyBellTap()) heroJellyEntity = e
            add(e)
            jellyRigs.add(JellyRig(tr, mat))
        }

        val gasMat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
            setBlendingMode(BlendingMode.ADD)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }
        val protoGas = gasProtoDef.await()
        repeat(director.plumes.size) { idx ->
            val e = if (idx == 0) {
                protoGas
            } else {
                protoGas.clone(clusterCloneOpts) ?: withContext(Dispatchers.IO) { Entity.load("asset://models/s03_gas.glb") }
            }
            applyMaterialTreeV3(e, gasMat)
            val tr = checkNotNull(e.components.get<TransformComponent>())
            tr.setScaleVector(Vector3(0.00001f, 0.00001f, 0.00001f))
            add(e)
            plumeTransforms.add(tr)
        }

        update(0f, 0f, 0f, 0f)
        Log.i(
            "Sea03",
            "ECO15 ready: floraBeds=${FloraLayout15.worldBedMeshes.size}, " +
                "floraClusters=${FloraLayout15.clusteredSpecs.size}, boids=32(2 flocks)+streams=10(820 sculpted fish), " +
                "turtle=1, manta=1, shark=1, whale=1(skeletal), jellies=2, bubbles=8, interactiveBoids=${interactiveBoidList.size}",
        )
    }

    fun update(t: Float, swimX: Float, swimZ: Float, jellyTapResponse: Float, ecoPulse: Float = 0f) {
        if (!t.isFinite()) return
        val dt = (t - lastT).coerceAtLeast(0f)
        lastT = t
        val pulse = if (ecoPulse.isFinite()) ecoPulse.coerceIn(0f, 1f) else 0f
        if (pulse > 0.35f && lastEcoPulse <= 0.35f) {
            director.triggerTurtleCuriosity()
        }
        lastEcoPulse = pulse
        if (dt > 0f) {
            boids.advance(dt, swimX, swimZ, pulse)
            director.advance(dt, swimX, swimZ, maxOf(jellyTapResponse, pulse))
        }

        for (i in boidRigs.indices) {
            val b = boids.boids[i]
            if (!cadence.due(i, t, b.x + swimX, b.z + swimZ, b.id == boids.caughtBoidId)) continue
            val rig = boidRigs[i]
            rig.tr.setPosition(Vector3(b.x, b.y, b.z))
            rig.tr.setQuaternion(EulerAngles(b.bank, b.yaw * 57.29578f, b.pitch * 57.29578f).toQuat())
            rig.mat.setParameter("phase", -1f - b.beat)
            rig.mat.setParameter("turnBend", b.turnBend)
            rig.mat.setParameter("swimFreq", b.swimFreq)
        }

        val part = DeepRoute.ease((swimZ-2f)/5f)
        if (part != lastPart) {
            lastPart = part
            val offset = Vector3(part*3.8f, .38f*part, -1.2f*part)
            for (stream in streams) stream.tr.setPosition(offset)
        }
        if (!lastBend.isFinite() || kotlin.math.abs(lastBend - boids.streamParting) >= .002f) {
            lastBend = boids.streamParting
            for (stream in streams) stream.mat.setParameter("turnBend", lastBend)
        }

        applySwimmer(turtleRig, director.turtle)
        applySwimmer(mantaRig, director.manta)
        applySwimmer(sharkRig, director.shark)

        val w = director.whale
        whaleTr?.apply {
            setPosition(Vector3(w.x, w.y, w.z))
            setQuaternion(EulerAngles(w.bank, w.yaw * 57.29578f, w.pitch * 57.29578f).toQuat())
        }
        whaleAnimCtrl?.setSpeed(director.whalePlaybackSpeed)

        for (i in jellyRigs.indices) {
            val rig = jellyRigs[i]
            val j = director.jellies[i]
            rig.tr.setPosition(Vector3(j.x, j.y, j.z))
            rig.tr.setQuaternion(EulerAngles(j.tiltX, j.yaw, j.tiltZ).toQuat())
            if (i == 0 && j.phaseParam != rig.lastPhase) {
                rig.mat.setParameter("phase", j.phaseParam)
                rig.lastPhase = j.phaseParam
            }
        }

        for (i in plumeTransforms.indices) {
            val p = director.plumes[i]
            val r = p.radius.coerceAtLeast(0.00001f)
            plumeTransforms[i].setPosition(Vector3(p.x, p.y, p.z))
            plumeTransforms[i].setScaleVector(Vector3(r, r * 1.05f, r))
        }
    }

    fun interactBoid(boidId: Int, camX: Float, camY: Float, camZ: Float): String {
        val result = boids.interactBoid(boidId, camX + 0.25f, camY + 0.35f, camZ - 3.8f)
        Log.i("StarPoolInteract", "fish=$boidId action=$result")
        return result
    }

    fun interactNearestBoid(camX: Float, camY: Float, camZ: Float): String {
        val result = boids.interactNearest(camX, camY + 0.35f, camZ - 5.0f, camX + 0.25f, camY + 0.35f, camZ - 3.8f)
        Log.i("StarPoolInteract", "nearestFish action=$result caughtId=${boids.caughtBoidId}")
        return result
    }

    fun dragCaught(dx: Float, dy: Float, dz: Float) {
        boids.dragCaughtBoid(dx, dy, dz)
    }

    fun isFishCaught(): Boolean = boids.caughtBoid() != null

    fun triggerTurtleCuriosity() {
        director.triggerTurtleCuriosity()
        Log.i("StarPoolInteract", "turtle action=curious")
    }

    fun triggerMantaSwoop() {
        director.triggerMantaSwoop()
        Log.i("StarPoolInteract", "manta action=swoop")
    }

    val jellyCenter get() = director.jellies.first().let { Vector3(it.x, it.y, it.z) }
    val whaleX get() = director.whale.x
    val whaleZ get() = director.whale.z
    fun cueWhalePass() {
        director.cueWhalePass()
        whaleAnimCtrl?.setTime(0f)
    }

    fun triggerWhaleSong() {
        director.triggerWhaleSong()
        Log.i("StarPoolInteract", "whale action=song")
    }

    private fun applySwimmer(rig: EntityRig, s: OceanDirector15.Swimmer) {
        rig.tr.setPosition(Vector3(s.x, s.y, s.z))
        rig.tr.setQuaternion(EulerAngles(s.bank, s.yaw * 57.29578f, s.pitch * 57.29578f).toQuat())
        rig.mat.setParameter("phase", -1f - s.beat)
        rig.mat.setParameter("turnBend", s.bend)
        rig.mat.setParameter("swimFreq", s.hz)
    }
}