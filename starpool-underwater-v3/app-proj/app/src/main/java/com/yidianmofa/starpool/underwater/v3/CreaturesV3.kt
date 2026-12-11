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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * TASK 05 & TASK 06 — Hero Midground Jellyfish System.
 * Keeps ONE unmistakable, visually magnetic hero jellyfish in midground sunlit negative space!
 */
class HeroJellyfishSystemV3 {
    private var heroEntity: Entity? = null
    private val basePos = Vector3(-0.98f, 1.54f, -3.12f)
    private val basePhase = 0.4f

    suspend fun spawnHero(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_JELLY).apply {
            setBlendingMode(BlendingMode.TRANSPARENT)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("phase", basePhase)
        }
        val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) }
        applyMaterialTreeV3(entity, mat)
        entity.components.get<TransformComponent>()?.apply {
            setPosition(basePos)
            setScaleVector(Vector3(1.12f, 1.12f, 1.12f))
            // Slight graceful tilt toward camera & upper-left sun so the 4-petal radial tissue inside the dome reads clearly!
            setQuaternion(EulerAngles(28f, 14f, -22f).toQuat())
        }
        addEntity(entity)
        heroEntity = entity
    }

    fun update(timeSec: Float) {
        val entity = heroEntity ?: return
        val cycle = timeSec * 1.65f + basePhase
        val thrustBob = 0.085f * sin(cycle - 0.65f) + 0.025f * max(0f, sin(cycle))
        val slowDriftY = 0.12f * sin(timeSec * 0.34f + basePhase)
        val flow = FlowFieldV3.sample(basePos, timeSec * 0.60f)

        val x = basePos.x + flow.x * 0.16f + 0.07f * cos(timeSec * 0.26f + basePhase)
        val y = basePos.y + slowDriftY + thrustBob
        val z = basePos.z + flow.z * 0.14f

        // Graceful pitch tilt so viewer sees the translucent 4-petal internal gonad ring & scalloped dome!
        val tiltX = 28.0f + 4.5f * sin(timeSec * 0.40f + basePhase)
        val tiltZ = -22.0f + 4.8f * cos(timeSec * 0.36f + basePhase)
        val yaw = 14.0f + 9.0f * sin(timeSec * 0.22f + basePhase)

        entity.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(x, y, z))
            setQuaternion(EulerAngles(tiltX, yaw, tiltZ).toQuat())
        }
    }
}

data class BoidFishV3(
    val entity: Entity,
    val material: ShaderGraphMaterial,
    val phase: Float,
    val scale: Float,
    var pos: Vector3,
    var vel: Vector3,
    var targetSpeed: Float,
    var currentSwimFreq: Float,
    var currentTurnBend: Float,
    var lastYawRad: Float,
    val homeCenter: Vector3,
    var stateTimer: Float,
    var burstMode: Boolean,
)

/**
 * TASK 05 & TASK 06 — Cohesive Orange-Gold / Silver-White Reef Fish School System.
 * Acts as warm golden visual accents gliding in the mid-right sunlit water column,
 * with independent animation phase per fish, Boids schooling, and live GPU swim-wave coupling.
 */
class FishSchoolSystemV3(private val rng: Random = Random(WorldSeedV3.SEED + 808L)) {
    val agents = mutableListOf<BoidFishV3>()

    private val rockObstacles = listOf(
        Vector3(-2.30f, -1.2f, -2.55f) to 1.05f,
        Vector3(-3.35f, -1.0f, -4.45f) to 1.35f,
        Vector3(2.25f, -1.2f, -2.42f) to 1.00f,
        Vector3(3.45f, -1.0f, -5.05f) to 1.30f,
    )

    suspend fun spawnSchool(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        count: Int = 10,
    ) {
        agents.clear()
        // Cohesive mid-right golden accent school (matching TASK 06 composition, leaving negative space open!)
        val schoolCenter = Vector3(1.42f, 1.32f, -3.95f)
        for (i in 0 until count) {
            val rowOffset = Vector3(
                (rng.nextFloat() - 0.5f) * 1.65f,
                (rng.nextFloat() - 0.5f) * 0.62f,
                (rng.nextFloat() - 0.5f) * 1.15f,
            )
            val startPos = Vector3(
                schoolCenter.x + rowOffset.x,
                schoolCenter.y + rowOffset.y,
                schoolCenter.z + rowOffset.z,
            )
            // Broadside orientation gently angling leftward/rightward so vibrant orange-gold & silver profiles read cleanly
            val initAng = PI + rng.nextDouble(-0.28, 0.28)
            val initSpeed = 0.24f + rng.nextFloat() * 0.14f
            val initVel = Vector3(
                (cos(initAng) * initSpeed).toFloat(),
                (rng.nextFloat() - 0.5f) * 0.025f,
                (sin(initAng) * initSpeed).toFloat(),
            )
            // Guaranteed distinct animation phase per individual fish!
            val phase = (i.toFloat() / count.toFloat()) * 6.283f + rng.nextFloat() * 0.45f
            val scale = if (i < 2) 1.24f else (0.86f + rng.nextFloat() * 0.34f)

            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("phase", phase)
                setParameter("swimFreq", 6.2f + rng.nextFloat() * 1.4f)
                setParameter("turnBend", 0.0f)
                setParameter("causticsEnabled", 1.0f)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_FISH_HERO) }
            applyMaterialTreeV3(entity, mat)
            entity.components.get<TransformComponent>()?.apply {
                setPosition(startPos)
                setScaleVector(Vector3(scale, scale, scale))
            }
            addEntity(entity)

            val yaw = atan2(-initVel.z, initVel.x)
            agents.add(
                BoidFishV3(
                    entity = entity,
                    material = mat,
                    phase = phase,
                    scale = scale,
                    pos = startPos,
                    vel = initVel,
                    targetSpeed = initSpeed,
                    currentSwimFreq = 6.5f,
                    currentTurnBend = 0f,
                    lastYawRad = yaw,
                    homeCenter = schoolCenter,
                    stateTimer = 1.6f + rng.nextFloat() * 3.0f,
                    burstMode = false,
                )
            )
        }
    }

    fun update(dtRaw: Float, timeSec: Float) {
        val dt = dtRaw.coerceIn(0.004f, 0.05f)
        val playerPos = Vector3(0f, 1.35f, 0f)
        val jellyAvoidPos = Vector3(-1.05f, 1.32f, -3.15f)

        for (i in agents.indices) {
            val a = agents[i]
            a.stateTimer -= dt
            if (a.stateTimer <= 0f) {
                a.burstMode = rng.nextFloat() < 0.16f
                a.stateTimer = if (a.burstMode) (0.7f + rng.nextFloat() * 0.7f) else (2.2f + rng.nextFloat() * 3.0f)
            }

            // Boids separation, alignment & cohesion
            var sepX = 0f; var sepY = 0f; var sepZ = 0f
            var aliX = 0f; var aliY = 0f; var aliZ = 0f
            var cohX = 0f; var cohY = 0f; var cohZ = 0f
            var neighbors = 0

            for (j in agents.indices) {
                if (i == j) continue
                val b = agents[j]
                val dx = a.pos.x - b.pos.x
                val dy = a.pos.y - b.pos.y
                val dz = a.pos.z - b.pos.z
                val dSq = dx * dx + dy * dy + dz * dz
                if (dSq < 4.2f && dSq > 0.0001f) {
                    val d = sqrt(dSq)
                    neighbors++
                    aliX += b.vel.x; aliY += b.vel.y; aliZ += b.vel.z
                    cohX += b.pos.x; cohY += b.pos.y; cohZ += b.pos.z
                    if (d < 0.56f) {
                        val push = (0.56f - d) / (d * 0.56f)
                        sepX += dx * push; sepY += dy * push; sepZ += dz * push
                    }
                }
            }

            var accX = 0f; var accY = 0f; var accZ = 0f
            if (neighbors > 0) {
                val invN = 1f / neighbors
                accX += sepX * 1.55f + (aliX * invN - a.vel.x) * 0.90f + ((cohX * invN) - a.pos.x) * 0.48f
                accY += sepY * 1.25f + (aliY * invN - a.vel.y) * 0.70f + ((cohY * invN) - a.pos.y) * 0.38f
                accZ += sepZ * 1.55f + (aliZ * invN - a.vel.z) * 0.90f + ((cohZ * invN) - a.pos.z) * 0.48f
            }

            // Gentle figure-8 / elliptical patrol in mid-right sunlit zone
            val patrolAngle = timeSec * 0.24f + a.phase * 0.18f
            val goalX = a.homeCenter.x + cos(patrolAngle) * 1.15f
            val goalY = a.homeCenter.y + sin(patrolAngle * 1.35f) * 0.28f
            val goalZ = a.homeCenter.z + sin(patrolAngle * 0.90f) * 0.95f
            accX += (goalX - a.pos.x) * 0.42f
            accY += (goalY - a.pos.y) * 0.48f
            accZ += (goalZ - a.pos.z) * 0.42f

            // Obstacle avoidance (rocks, hero jellyfish, seabed, water surface, player)
            for ((obsPos, obsR) in rockObstacles) {
                val dx = a.pos.x - obsPos.x
                val dy = a.pos.y - obsPos.y
                val dz = a.pos.z - obsPos.z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < obsR + 0.65f && d > 0.01f) {
                    val f = (obsR + 0.65f - d) * 2.2f
                    accX += (dx / d) * f; accY += (dy / d + 0.35f) * f; accZ += (dz / d) * f
                }
            }
            // Keep clear of hero jellyfish personal space so silhouettes never collide!
            run {
                val dx = a.pos.x - jellyAvoidPos.x
                val dy = a.pos.y - jellyAvoidPos.y
                val dz = a.pos.z - jellyAvoidPos.z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < 1.35f && d > 0.01f) {
                    val f = (1.35f - d) * 2.4f
                    accX += (dx / d) * f; accY += (dy / d) * f; accZ += (dz / d) * f
                }
            }
            val floorY = TerrainMathV3.heightAt(a.pos.x, a.pos.z) + 0.65f
            if (a.pos.y < floorY) accY += (floorY - a.pos.y) * 3.5f
            if (a.pos.y > 2.55f) accY -= (a.pos.y - 2.55f) * 2.8f

            val pdx = a.pos.x - playerPos.x
            val pdy = a.pos.y - playerPos.y
            val pdz = a.pos.z - playerPos.z
            val pd = sqrt(pdx * pdx + pdy * pdy + pdz * pdz)
            if (pd < 1.85f && pd > 0.01f) {
                val pf = (1.85f - pd) * 2.2f
                accX += (pdx / pd) * pf; accY += (pdy / pd) * pf; accZ += (pdz / pd) * pf
            }

            val flow = FlowFieldV3.sample(a.pos, timeSec)
            accX += flow.x * 0.12f
            accY += flow.y * 0.06f
            accZ += flow.z * 0.12f

            val desiredSpd = if (a.burstMode) 0.58f else 0.30f
            a.targetSpeed += (desiredSpd - a.targetSpeed) * min(1f, dt * 2.6f)

            var vx = a.vel.x + accX * dt
            var vy = (a.vel.y + accY * dt).coerceIn(-0.24f, 0.24f)
            var vz = a.vel.z + accZ * dt
            val spd = max(0.02f, sqrt(vx * vx + vy * vy + vz * vz))
            val clampedSpd = spd + (a.targetSpeed - spd) * min(1f, dt * 3.8f)
            vx = (vx / spd) * clampedSpd
            vy = (vy / spd) * clampedSpd
            vz = (vz / spd) * clampedSpd

            a.vel = Vector3(vx, vy, vz)
            a.pos = Vector3(a.pos.x + vx * dt, a.pos.y + vy * dt, a.pos.z + vz * dt)

            val yawRad = atan2(-vz, vx)
            var dYaw = yawRad - a.lastYawRad
            while (dYaw > PI) dYaw -= (2.0 * PI).toFloat()
            while (dYaw < -PI) dYaw += (2.0 * PI).toFloat()
            a.lastYawRad = yawRad

            val targetBend = (dYaw / dt).coerceIn(-1.4f, 1.4f) * 0.62f
            a.currentTurnBend += (targetBend - a.currentTurnBend) * min(1f, dt * 4.8f)

            val targetFreq = 4.6f + clampedSpd * 11.0f
            a.currentSwimFreq += (targetFreq - a.currentSwimFreq) * min(1f, dt * 3.2f)

            val horizSpd = max(0.01f, hypot(vx.toDouble(), vz.toDouble()).toFloat())
            val pitchDeg = (atan2(vy, horizSpd) * 180.0 / PI).toFloat().coerceIn(-16f, 16f)
            val yawDeg = (yawRad * 180.0 / PI).toFloat()
            val bankRollDeg = (-a.currentTurnBend * 13f).coerceIn(-15f, 15f)

            a.entity.components.get<TransformComponent>()?.apply {
                setPosition(a.pos)
                setQuaternion(EulerAngles(bankRollDeg, yawDeg, pitchDeg).toQuat())
            }
            a.material.setParameter("swimFreq", a.currentSwimFreq)
            a.material.setParameter("turnBend", a.currentTurnBend)
        }
    }
}
