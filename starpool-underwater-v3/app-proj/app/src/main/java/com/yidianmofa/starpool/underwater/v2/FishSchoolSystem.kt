package com.yidianmofa.starpool.underwater.v2

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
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

enum class FishBehaviorState {
    IDLE,
    CRUISE,
    ACCELERATE,
    TURN,
    EXPLORE,
    AVOID,
    SCHOOLING,
}

data class BoidFishAgent(
    val entity: Entity,
    val material: ShaderGraphMaterial,
    val phase: Float,
    val scale: Float,
    var pos: Vector3,
    var vel: Vector3,
    var state: FishBehaviorState,
    var stateTimer: Float,
    var targetSpeed: Float,
    var currentSwimFreq: Float,
    var currentTurnBend: Float,
    var lastYawRad: Float,
    val homeCenter: Vector3,
)

/**
 * Sections 07 & 08: Full Boids Schooling System + 7-State Behavior Machine + Live Shader Parameter Coupling.
 */
class FishSchoolSystem(private val rng: Random = Random(WorldSeed.SEED + 707L)) {
    val agents = mutableListOf<BoidFishAgent>()

    // Obstacle spheres (major foreground/midground rocks so fish steer smoothly around them)
    private val rockObstacles = listOf(
        Vector3(-2.15f, -1.2f, -2.95f) to 0.95f,
        Vector3(-2.85f, -1.0f, -4.15f) to 1.25f,
        Vector3(1.95f, -1.2f, -2.55f) to 0.90f,
        Vector3(2.75f, -1.2f, -3.50f) to 0.85f,
        Vector3(-3.55f, -1.0f, -6.20f) to 1.35f,
        Vector3(3.45f, -1.0f, -6.40f) to 1.30f,
    )

    suspend fun spawnSchool(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        count: Int = 14,
    ) {
        agents.clear()
        // Main golden school positioned right-center mid-ground (matching reference image!)
        for (i in 0 until count) {
            val isMainSchool = i < 10
            val home = if (isMainSchool) {
                Vector3(1.25f, 1.15f, -4.35f)
            } else {
                Vector3(-0.25f, 1.32f, -6.50f)
            }
            val startPos = Vector3(
                home.x + (rng.nextFloat() - 0.5f) * 2.1f,
                home.y + (rng.nextFloat() - 0.5f) * 0.65f,
                home.z + (rng.nextFloat() - 0.5f) * 1.5f,
            )
            // Initial broadside heading (+X / slightly angled) so fish profiles read crisply!
            val initAng = if (isMainSchool) (rng.nextDouble(-0.22, 0.22)) else (PI + rng.nextDouble(-0.35, 0.35))
            val initSpeed = 0.28f + rng.nextFloat() * 0.16f
            val initVel = Vector3(
                (cos(initAng) * initSpeed).toFloat(),
                (rng.nextFloat() - 0.5f) * 0.03f,
                (sin(initAng) * initSpeed).toFloat(),
            )
            val phase = rng.nextFloat() * 6.283f
            val scale = if (i < 2) 1.32f else (0.85f + rng.nextFloat() * 0.40f)

            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_FISH).apply {
                setParameter("phase", phase)
                setParameter("swimFreq", 6.5f)
                setParameter("turnBend", 0.0f)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_fish_hero.glb") }
            applyMaterialTree(entity, mat)
            entity.components.get<TransformComponent>()?.apply {
                setPosition(startPos)
                setScaleVector(Vector3(scale, scale, scale))
            }
            addEntity(entity)

            val yaw = atan2(-initVel.z, initVel.x)
            agents.add(
                BoidFishAgent(
                    entity = entity,
                    material = mat,
                    phase = phase,
                    scale = scale,
                    pos = startPos,
                    vel = initVel,
                    state = if (isMainSchool) FishBehaviorState.SCHOOLING else FishBehaviorState.CRUISE,
                    stateTimer = 1.5f + rng.nextFloat() * 3.5f,
                    targetSpeed = initSpeed,
                    currentSwimFreq = 6.5f,
                    currentTurnBend = 0f,
                    lastYawRad = yaw,
                    homeCenter = home,
                )
            )
        }
    }

    fun update(dtRaw: Float, timeSec: Float) {
        val dt = dtRaw.coerceIn(0.004f, 0.05f)
        val playerPos = Vector3(0f, 1.35f, 0f)

        for (i in agents.indices) {
            val a = agents[i]

            // 1. State Machine transition timer
            a.stateTimer -= dt
            if (a.stateTimer <= 0f) {
                val r = rng.nextFloat()
                a.state = when {
                    r < 0.08f -> FishBehaviorState.IDLE
                    r < 0.48f -> FishBehaviorState.SCHOOLING
                    r < 0.72f -> FishBehaviorState.CRUISE
                    r < 0.84f -> FishBehaviorState.EXPLORE
                    r < 0.93f -> FishBehaviorState.TURN
                    else -> FishBehaviorState.ACCELERATE
                }
                a.stateTimer = when (a.state) {
                    FishBehaviorState.IDLE -> 1.2f + rng.nextFloat() * 1.4f
                    FishBehaviorState.ACCELERATE -> 0.8f + rng.nextFloat() * 0.9f
                    FishBehaviorState.TURN -> 1.0f + rng.nextFloat() * 1.2f
                    else -> 2.4f + rng.nextFloat() * 3.2f
                }
            }

            // 2. Boids neighborhood accumulation (Separation, Alignment, Cohesion)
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
                if (dSq < 4.8f && dSq > 0.0001f) {
                    val d = sqrt(dSq)
                    neighbors++
                    aliX += b.vel.x; aliY += b.vel.y; aliZ += b.vel.z
                    cohX += b.pos.x; cohY += b.pos.y; cohZ += b.pos.z
                    if (d < 0.65f) {
                        val push = (0.65f - d) / (d * 0.65f)
                        sepX += dx * push; sepY += dy * push; sepZ += dz * push
                    }
                }
            }

            var accX = 0f; var accY = 0f; var accZ = 0f
            val schoolWeight = when (a.state) {
                FishBehaviorState.SCHOOLING -> 1.0f
                FishBehaviorState.EXPLORE -> 0.25f
                FishBehaviorState.IDLE -> 0.15f
                else -> 0.60f
            }

            if (neighbors > 0) {
                val invN = 1f / neighbors
                accX += sepX * 1.65f + (aliX * invN - a.vel.x) * 0.85f * schoolWeight + ((cohX * invN) - a.pos.x) * 0.42f * schoolWeight
                accY += sepY * 1.25f + (aliY * invN - a.vel.y) * 0.65f * schoolWeight + ((cohY * invN) - a.pos.y) * 0.35f * schoolWeight
                accZ += sepZ * 1.65f + (aliZ * invN - a.vel.z) * 0.85f * schoolWeight + ((cohZ * invN) - a.pos.z) * 0.42f * schoolWeight
            }

            // 3. Soft wandering patrol around home sanctuary clearing (keeps fish naturally framed in sight!)
            val patrolAngle = timeSec * 0.22f + a.phase * 0.3f
            val goalX = a.homeCenter.x + cos(patrolAngle) * 1.65f
            val goalY = a.homeCenter.y + sin(patrolAngle * 1.3f) * 0.32f
            val goalZ = a.homeCenter.z + sin(patrolAngle * 0.85f) * 1.35f
            val homePull = if (a.state == FishBehaviorState.EXPLORE) 0.14f else 0.34f
            accX += (goalX - a.pos.x) * homePull
            accY += (goalY - a.pos.y) * (homePull * 1.1f)
            accZ += (goalZ - a.pos.z) * homePull

            // 4. Obstacle Avoidance (rocks, seabed clearance, water surface ceiling)
            var avoiding = false
            for ((obsPos, obsR) in rockObstacles) {
                val dx = a.pos.x - obsPos.x
                val dy = a.pos.y - obsPos.y
                val dz = a.pos.z - obsPos.z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < obsR + 0.65f && d > 0.01f) {
                    val f = (obsR + 0.65f - d) * 2.2f
                    accX += (dx / d) * f; accY += (dy / d + 0.4f) * f; accZ += (dz / d) * f
                    avoiding = true
                }
            }
            val floorY = TerrainMath.heightAt(a.pos.x, a.pos.z) + 0.55f
            if (a.pos.y < floorY) accY += (floorY - a.pos.y) * 3.5f
            if (a.pos.y > 2.65f) accY -= (a.pos.y - 2.65f) * 2.8f

            // 5. Player Avoidance (gentle shy deflection if fish swims within 1.9m of viewer)
            val pdx = a.pos.x - playerPos.x
            val pdy = a.pos.y - playerPos.y
            val pdz = a.pos.z - playerPos.z
            val pd = sqrt(pdx * pdx + pdy * pdy + pdz * pdz)
            if (pd < 2.0f && pd > 0.01f) {
                val pf = (2.0f - pd) * 2.4f
                accX += (pdx / pd) * pf; accY += (pdy / pd) * pf; accZ += (pdz / pd) * pf
                avoiding = true
            }
            if (avoiding) a.state = FishBehaviorState.AVOID

            // 6. Sea Current FlowField influence
            val flow = FlowField.sample(a.pos, timeSec)
            accX += flow.x * 0.14f
            accY += flow.y * 0.08f
            accZ += flow.z * 0.14f

            // Turn state lateral impulse
            if (a.state == FishBehaviorState.TURN) {
                accX += -a.vel.z * 1.4f
                accZ += a.vel.x * 1.4f
            }

            // 7. Desired speed per behavior state (smoothly interpolated!)
            val desiredSpd = when (a.state) {
                FishBehaviorState.IDLE -> 0.07f
                FishBehaviorState.CRUISE -> 0.34f
                FishBehaviorState.SCHOOLING -> 0.38f
                FishBehaviorState.EXPLORE -> 0.44f
                FishBehaviorState.TURN -> 0.30f
                FishBehaviorState.ACCELERATE -> 0.72f
                FishBehaviorState.AVOID -> 0.80f
            }
            a.targetSpeed += (desiredSpd - a.targetSpeed) * min(1f, dt * 2.8f)

            var vx = a.vel.x + accX * dt
            var vy = (a.vel.y + accY * dt).coerceIn(-0.28f, 0.28f)
            var vz = a.vel.z + accZ * dt
            val spd = max(0.02f, sqrt(vx * vx + vy * vy + vz * vz))
            val clampedSpd = spd + (a.targetSpeed - spd) * min(1f, dt * 4.0f)
            vx = (vx / spd) * clampedSpd
            vy = (vy / spd) * clampedSpd
            vz = (vz / spd) * clampedSpd

            a.vel = Vector3(vx, vy, vz)
            a.pos = Vector3(a.pos.x + vx * dt, a.pos.y + vy * dt, a.pos.z + vz * dt)

            // 8. Smooth orientation + live angular turn rate -> shader body bend & swim frequency!
            val yawRad = atan2(-vz, vx)
            var dYaw = yawRad - a.lastYawRad
            while (dYaw > PI) dYaw -= (2.0 * PI).toFloat()
            while (dYaw < -PI) dYaw += (2.0 * PI).toFloat()
            a.lastYawRad = yawRad

            val targetBend = (dYaw / dt).coerceIn(-1.5f, 1.5f) * 0.65f
            a.currentTurnBend += (targetBend - a.currentTurnBend) * min(1f, dt * 5.0f)

            val targetFreq = 4.2f + clampedSpd * 11.5f
            a.currentSwimFreq += (targetFreq - a.currentSwimFreq) * min(1f, dt * 3.5f)

            val horizSpd = max(0.01f, hypot(vx.toDouble(), vz.toDouble()).toFloat())
            val pitchDeg = (atan2(vy, horizSpd) * 180.0 / PI).toFloat().coerceIn(-18f, 18f)
            val yawDeg = (yawRad * 180.0 / PI).toFloat()
            val bankRollDeg = (-a.currentTurnBend * 14f).coerceIn(-16f, 16f)

            a.entity.components.get<TransformComponent>()?.apply {
                setPosition(a.pos)
                setQuaternion(EulerAngles(bankRollDeg, yawDeg, pitchDeg).toQuat())
            }
            // Update GPU procedural animation uniforms (body wave speed + live turning bend)
            a.material.setParameter("swimFreq", a.currentSwimFreq)
            a.material.setParameter("turnBend", a.currentTurnBend)
        }
    }
}
