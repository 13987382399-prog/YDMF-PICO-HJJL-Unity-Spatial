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

/** One moon jelly, with independent drift and a shader-driven swim stroke. */
class HeroJellyfishSystemV3 {
    private var heroEntity: Entity? = null
    private var heroMaterial: ShaderGraphMaterial? = null
    private var lastResponse = 0f
    private val basePos = Vector3(-1.29f, 1.56f, -3.12f)
    private val basePhase = 0.4f

    // World-space attachment point. The small axial swim stroke is a mesh deformation.
    var position: Vector3 = basePos
        private set

    suspend fun spawnHero(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_JELLY).apply {
            setBlendingMode(BlendingMode.TRANSPARENT)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("phase", 0f)
            setParameter("reactionEnabled", 1f)
        }
        val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) }
        applyMaterialTreeV3(entity, mat)
        entity.components.get<TransformComponent>()?.apply {
            setPosition(basePos)
            setScaleVector(Vector3(0.91f, 0.91f, 0.91f))
            // Slight graceful tilt toward camera & upper-left sun so the 4-petal radial tissue inside the dome reads clearly!
            setQuaternion(EulerAngles(-6f, 14f, 4f).toQuat())
        }
        addEntity(entity)
        heroEntity = entity
        heroMaterial = mat
        position = basePos
        lastResponse = 0f
    }

    // The caller supplies a smooth 0..1 envelope; the idle path never writes a material
    // uniform. Both propulsion and the trailing wake share the GPU clock, not this clock.
    fun update(timeSec: Float, response: Float = 0f, near: Float = 0f, breath: Float = 0f, swimZ: Float = 0f) {
        val entity = heroEntity ?: return
        val attention = if (response.isFinite()) max(response.coerceIn(0f, 1f), breath * 0.68f) else 0f
        if (attention != lastResponse) {
            // In Mat_JellyProcedural the existing phase input advances the stroke by up
            // to 0.40 rad and provides the matching tissue highlight. LookDev keeps 0.
            heroMaterial?.setParameter("phase", attention)
            lastResponse = attention
        }
        val flow = FlowFieldV3.sample(basePos, timeSec * 0.60f)
        val slowDriftY = 0.105f * sin(timeSec * 0.34f + basePhase)
        val x = basePos.x + flow.x * 0.16f + 0.07f * cos(timeSec * 0.26f + basePhase)
        val y = basePos.y + slowDriftY + attention * 0.085f
        val z = basePos.z + flow.z * 0.14f + attention * 0.095f
        position = Vector3(x*(1f-near)-0.145f*near, y*(1f-near)+(1.65f+0.045f*breath)*near,
            z*(1f-near)-(.90f+swimZ)*near)

        // The bell turns toward the viewer; the camera remains untouched.
        val tiltX = -6f + 4.5f * sin(timeSec * 0.40f + basePhase) + 6f * attention
        val tiltZ = 4f + 4.8f * cos(timeSec * 0.36f + basePhase) + 4f * attention
        val yaw = 14f + 9f * sin(timeSec * 0.22f + basePhase)
        entity.components.get<TransformComponent>()?.apply {
            setPosition(this@HeroJellyfishSystemV3.position)
            val size = 0.91f + (0.35f + 0.11f * breath - 0.91f) * near
            setScaleVector(Vector3(size, size, size))
            setQuaternion(EulerAngles(tiltX, yaw, tiltZ).toQuat())
        }
    }
}

/** The supporting silhouettes do not register a touch target or share the hero response. */
internal class BackgroundJelliesV3 {
    private data class Spec(val x: Float, val y: Float, val z: Float,
                            val scale: Float, val phase: Float, val tilt: Float)
    private val specs = listOf(
        Spec(-1.06f, 1.12f, -6.60f, 0.59f, 0.84f, -15f),
        // 原在正中 (0.08, 2.05)，会和引路光球叠在一起，挪到右侧让出视线
        Spec( 1.45f, 2.50f, -7.90f, 0.91f, 1.73f,   9f),
        Spec( 2.51f, 1.87f, -6.92f, 0.93f, 2.48f, -11f),
    )
    private val transforms = mutableListOf<Pair<Spec, TransformComponent>>()
    suspend fun spawn(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        for (spec in specs) {
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_JELLY).apply {
                setBlendingMode(BlendingMode.TRANSPARENT)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
                // Existing GPU phase control advances each stroke without a per-frame uniform update.
                setParameter("phase", spec.phase / 2.9f)
                setParameter("reactionEnabled", 0f)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_JELLY_HERO) }
            val transform = checkNotNull(entity.components.get<TransformComponent>())
            applyMaterialTreeV3(entity, mat)
            transform.setScaleVector(Vector3(spec.scale, spec.scale, spec.scale))
            applyPose(spec, transform, 0f)
            transforms += spec to transform
            addEntity(entity)
        }
    }
    private fun applyPose(s: Spec, t: TransformComponent, sec: Float) {
        val w = sec * (0.26f + 0.11f * s.phase) + s.phase
        t.setPosition(Vector3(s.x + .13f*cos(w*.67f), s.y + .10f*sin(w), s.z + .11f*sin(w*.43f)))
        t.setQuaternion(EulerAngles(20f + 4f*sin(w), 8f*cos(w*.75f), s.tilt + 4f*sin(w*.81f)).toQuat())
    }
    fun update(timeSec: Float) {
        for ((s, t) in transforms) applyPose(s, t, timeSec)
    }
}

/**
 * A small CPU simulation, free of SDK objects so that replay tests exercise the
 * production integrator. +X is the GLB nose; positive yaw points toward -Z.
 */
internal class ReefFishV3(
    val id: Int, val scale: Float, val seed: Float, val delay: Float,
    var x: Float, var y: Float, var z: Float, var yaw: Float,
    var speed: Float, var countdown: Float,
) {
    var vx = cos(yaw) * speed
    var vy = 0f
    var vz = -sin(yaw) * speed
    var pitch = 0f
    var yawRate = 0f
    var bend = 0f
    var beat = seed
    var frequency = 5f
    var burst = 0f
    var duration = 0.5f
    var impulse = 0f
    var bias = 0f
    var rise = 0f
    var targetYawRate = 0f
    var targetPitch = 0f
    var targetSpeed = speed
    var targetFrequency = frequency
}

internal class ReefMotionV3(count: Int, private val rng: Random = Random(WorldSeedV3.SEED + 808L)) {
    private val step = 1f / 120f
    private var fraction = 0.0
    private var ticks = 0L
    val fish = ArrayList<ReefFishV3>(count)
    private val tau = (2 * PI).toFloat()

    init {
        repeat(count) { i ->
            // Rejection sampling avoids the overlapped pair that used to
            // blow apart on the first frame. Do not spawn in regular rows.
            var x: Float; var y: Float; var z: Float
            var tries = 0
            do {
                x = 0.58f + 2.35f * rng.nextFloat()
                y = 0.97f + 0.82f * rng.nextFloat()
                z = -4.73f + 1.48f * rng.nextFloat()
            } while (++tries < 64 && fish.any {
                val dx = x - it.x; val dy = y - it.y; val dz = z - it.z
                dx*dx + dy*dy + dz*dz < 0.40f*0.40f
            })
            val scale = if (i < 2) 1.24f else 0.86f + 0.34f * rng.nextFloat()
            val delay = 2.05f * (i + 0.5f * rng.nextFloat()) / max(1, count - 1)
            fish += ReefFishV3(
                i, scale, rng.nextFloat() * tau, delay, x, y, z,
                PI.toFloat() + rng.nextFloat() * 0.96f - 0.48f,
                0.20f + 0.21f * rng.nextFloat(), 0.25f + 2.9f * rng.nextFloat(),
            )
        }
    }

    fun advance(dt: Float) {
        if (dt <= 0f || !dt.isFinite()) return
        // Never replay an app suspension. Short dt is accumulated, not
        // rounded up; all neighbours see the same previous-frame pose.
        fraction += min(0.10, dt.toDouble()) * 120.0
        while (fraction >= 1.0) {
            fraction -= 1.0
            val t = (++ticks / 120.0).toFloat()
            for (a in fish) steer(a, t)
            for (a in fish) swim(a)
        }
    }

    private fun steer(a: ReefFishV3, t: Float) {
        a.countdown -= step
        if (a.countdown <= 0f) {
            a.duration = 0.34f + 0.44f * rng.nextFloat()
            a.burst = a.duration
            a.countdown = a.duration + 1.14f + 2.35f * rng.nextFloat()
            a.impulse = 0.38f + 0.21f * rng.nextFloat()
            a.bias = 0.44f * (2f * rng.nextFloat() - 1f)
            a.rise = 0.33f * (2f * rng.nextFloat() - 1f)
        }
        a.burst = max(0f, a.burst - step)
        val kick = sin(PI.toFloat() * a.burst / a.duration).coerceAtLeast(0f)
        val own = a.seed + t * (0.71f + 0.045f * a.id)
        // A disturbance travels across the shoal. Individuals respond at
        // different times and forage in between, rather than orbiting slots.
        val delayed = t - a.delay
        val route = 0.43f * delayed + 0.37f * sin(0.32f * delayed + 0.7f)
        val swell = max(0f, sin(route - 0.75f))
        val cue = swell * swell * swell * swell
        val gx = 1.76f - 1.27f * sin(route) + 0.29f * sin(own * 0.83f)
        val gz = -4.03f + 0.72f * cos(route + 0.43f) + 0.37f * cos(own)
        val gy = 1.37f + 0.20f * sin(route * 1.64f) + 0.35f * cos(own * 0.87f)
        var ax = (gx - a.x) * 0.62f - 0.30f * cos(route) + a.vx * 0.48f
        var az = (gz - a.z) * 0.63f - 0.27f * sin(route + 0.43f) + a.vz * 0.48f
        var ay = (gy - a.y) * 0.65f + 0.18f * sin(own) + a.rise * kick
        ax += 0.10f * sin(0.88f * t + a.x * 0.52f + a.z * 0.36f)
        az += 0.085f * cos(0.62f * t - a.x * 0.30f + a.z * 0.58f) + a.bias * kick
        var brake = 0f
        for (b in fish) {
            if (a === b) continue
            val dx = a.x - b.x; val dy = a.y - b.y; val dz = a.z - b.z
            val d2 = dx*dx + dy*dy + dz*dz
            if (d2 >= 2.56f) continue
            val w = (1f - d2 / 2.56f) * 0.057f
            ax += w * (b.vx - 0.45f * dx)
            ay += w * (b.vy - 0.39f * dy)
            az += w * (b.vz - 0.45f * dz)
            // Bias steering before paths intersect. Slow down when another
            // fish is ahead; never push positions apart in a single frame.
            val px = dx + 0.30f * (a.vx - b.vx)
            val py = dy + 0.30f * (a.vy - b.vy)
            val pz = dz + 0.30f * (a.vz - b.vz)
            val d = sqrt(px*px + py*py + pz*pz)
            val limit = 0.49f + 0.066f * (a.scale + b.scale)
            if (d < limit) {
                val push = (limit - d) * 3.4f / max(d, 0.025f)
                ax += px * push + dx * 0.66f
                ay += py * push + dy * 0.66f
                az += pz * push + dz * 0.66f
                if (dx*a.vx + dy*a.vy + dz*a.vz < 0f) brake = max(brake, 1f - d / limit)
            }
        }
        // A soft corridor above the reefs leaves the hero and camera clear.
        ax += 3.2f * (a.x.coerceIn(0.23f, 3.36f) - a.x)
        ay += 2.5f * (a.y.coerceIn(0.79f, 2.14f) - a.y)
        az += 3.2f * (a.z.coerceIn(-5.27f, -2.90f) - a.z)
        val heading = atan2(-az, ax)
        val delta = atan2(sin(heading - a.yaw), cos(heading - a.yaw))
        val turn = 1.32f + 0.53f * kick + 0.30f * cue + 0.22f * sin(a.seed)
        a.targetYawRate = (delta * 2.70f).coerceIn(-turn, turn)
        a.targetPitch = atan2(ay, max(0.62f, sqrt(ax*ax + az*az))).coerceIn(-0.47f, 0.47f)
        val cruise = 0.218f + 0.047f * sin(own * 1.7f) + 0.035f * cos(a.seed)
        val effort = max(kick * a.impulse, cue * 0.31f)
        a.targetSpeed = ((cruise + effort) * (1f - 0.72f * brake)).coerceIn(0.12f, 0.84f)
        a.targetFrequency = 3.1f + 1.12f * cos(own) + 22f * effort + 1.6f * kotlin.math.abs(a.yawRate)
    }

    private fun swim(a: ReefFishV3) {
        a.yawRate += (a.targetYawRate - a.yawRate) * step * 6.8f
        a.yaw += a.yawRate * step
        if (a.yaw > PI) a.yaw -= tau
        if (a.yaw < -PI) a.yaw += tau
        a.pitch += (a.targetPitch - a.pitch).coerceIn(-0.19f, 0.19f) * step * 5.8f
        a.bend += (a.yawRate * 0.54f - a.bend) * step * 8f
        // Short powered acceleration, long passive glide. Tail phase is
        // the integral of frequency, never wall time times changing frequency.
        val response = if (a.targetSpeed > a.speed) 9.5f else 2.8f
        a.speed += (a.targetSpeed - a.speed) * response * step
        a.frequency += (a.targetFrequency - a.frequency) * step * 13f
        a.beat = (a.beat + a.frequency * step) % tau
        val horizontal = a.speed * cos(a.pitch)
        a.vx = horizontal * cos(a.yaw)
        a.vy = a.speed * sin(a.pitch)
        a.vz = -horizontal * sin(a.yaw)
        a.x += a.vx * step
        a.y += a.vy * step
        a.z += a.vz * step
    }
}


private class FishRigV3(val entity: Entity, val material: ShaderGraphMaterial)

class FishSchoolSystemV3(private val rng: Random = Random(WorldSeedV3.SEED + 808L)) {
    private val rigs = mutableListOf<FishRigV3>()
    internal val leadFish get() = rigs.firstOrNull()?.entity
    private var motion = ReefMotionV3(0)
    private val deg = (180.0 / PI).toFloat()

    suspend fun spawnSchool(addEntity: (Entity) -> Unit, bundle: AssetBundle, count: Int = 10) {
        rigs.clear()
        motion = ReefMotionV3(count, rng)
        for (fish in motion.fish) {
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("causticsEnabled", 1.0f)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_FISH_HERO) }
            applyMaterialTreeV3(entity, mat)
            entity.components.get<TransformComponent>()?.setScaleVector(Vector3(fish.scale, fish.scale, fish.scale))
            val rig = FishRigV3(entity, mat)
            rigs += rig
            pose(rig, fish)
            addEntity(entity)
        }
    }

    private val escorts = arrayOfNulls<Vector3>(5)
    private val headings = FloatArray(5) { PI.toFloat() }
    private var influence = 0f

    internal fun guide(story: SevenActs, lights: PalmLights, swim: SwimStepV3, dt: Float, t: Float) {
        val returning = story.act == Act.RETURN
        val following = story.act == Act.FISH || story.act == Act.DESCENT || returning || story.act == Act.FREE
        val h = dt.coerceIn(0f,0.1f)
        influence = (influence + h * if (following) 0.32f else -0.22f).coerceIn(0f,1f)
        if (influence == 0f) {
            if (escorts[0] != null) {
                for (i in escorts.indices) {
                    val s = motion.fish.getOrNull(i)?.scale ?: continue
                    rigs.getOrNull(i)?.entity?.components?.get<TransformComponent>()?.setScaleVector(Vector3(s,s,s))
                }
                escorts.fill(null)
            }
            return
        }
        val hand = lights.palm
        val wait = (story.act == Act.FISH && story.time < 34f) || story.act == Act.FREE
        val fear = lights.alarm
        for (i in escorts.indices) {
            val fish = motion.fish.getOrNull(i) ?: continue
            val old = escorts[i] ?: Vector3(fish.x,fish.y,fish.z)
            val phase = t * 0.68f + i*1.4f
            val side = if (i%2 == 0) 1f else -1f
            val close = i == 0 && hand != null && wait
            val x = if (close) hand!!.x.coerceIn(-0.65f,0.65f) else 0.27f*sin(phase) + side*(0.14f+i*0.17f)
            val y = if (close) (hand!!.y+0.13f).coerceIn(1.16f,1.86f) else 1.59f + 0.12f*cos(phase) + 0.04f*i
            val z = if (close) (hand!!.z-0.16f).coerceIn(-1.2f,-0.57f) else -1.28f-i*0.22f+0.12f*cos(phase)
            val dx = x + side*fear*0.8f - swim.x - old.x
            val dy = y - old.y
            val dz = z - fear - swim.z - old.z
            val k = min(h*(1.6f+fear*2f),h*(0.54f+fear)/max(0.001f,sqrt(dx*dx+dy*dy+dz*dz)))
            escorts[i] = Vector3(old.x+dx*k,old.y+dy*k,old.z+dz*k)
            if (hypot(dx,dz)>0.05f) {
                val diff = atan2(-dz,dx)-headings[i]
                headings[i] += atan2(sin(diff),cos(diff)).coerceIn(-h*2.4f,h*2.4f)
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun update(dtRaw: Float, timeSec: Float) {
        motion.advance(dtRaw)
        for (i in rigs.indices) {
            val fish = motion.fish[i]
            pose(rigs[i], fish)
            val p = escorts.getOrNull(i) ?: continue
            rigs[i].entity.components.get<TransformComponent>()?.apply {
                val f = influence
                setPosition(Vector3(fish.x+(p.x-fish.x)*f, fish.y+(p.y-fish.y)*f, fish.z+(p.z-fish.z)*f))
                val d = headings[i]-fish.yaw
                setQuaternion(EulerAngles(0f, (fish.yaw+atan2(sin(d),cos(d))*f)*deg, fish.pitch*deg).toQuat())
                val s = fish.scale*(1f-f) + f*(if (i==0) 0.76f else 0.52f)
                setScaleVector(Vector3(s,s,s))
            }
        }
    }

    private fun pose(rig: FishRigV3, fish: ReefFishV3) {
        rig.entity.components.get<TransformComponent>()?.apply {
            setPosition(Vector3(fish.x, fish.y, fish.z))
            setQuaternion(EulerAngles(-fish.bend * 18f, fish.yaw * deg, fish.pitch * deg).toQuat())
        }
        // A negative phase encodes an integrated beat. Positive phases are
        // reserved for the original constant-frequency LookDev material.
        rig.material.setParameter("phase", -1f - fish.beat)
        rig.material.setParameter("swimFreq", fish.frequency)
        rig.material.setParameter("turnBend", fish.bend)
    }
}
