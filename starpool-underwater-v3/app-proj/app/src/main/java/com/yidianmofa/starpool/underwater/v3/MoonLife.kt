package com.yidianmofa.starpool.underwater.v3

import android.util.Log
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.animation.AnimationPlaybackController
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

/** Travelling encounters along the thread. All poses are local to the deep reef. */
internal class MoonLife {
    private class Creature(val entity: Entity, val tr: TransformComponent, val clip: AnimationPlaybackController?,
        val halo: Entity, val light: UnlitMaterial, val haloPose: TransformComponent)
    private val creatures = mutableListOf<Creature>()
    val targets = mutableListOf<Pair<Entity,Boolean>>()
    private var fishTime = 10f
    private var rayTime = 10f
    private var fishShown = false
    private var rayShown = false
    private var clock = 0f
    val focus: Boolean? get() = when {
        rayShown -> true
        fishShown -> false
        else -> null
    }
    val hint: String? get() = when {
        fishShown && fishTime > 7f -> "轻触星砂鱼，邀它们同行"
        rayShown && rayTime > 7f -> "轻触月光鳐，看它展翼"
        else -> null
    }

    suspend fun spawn(add: (Entity) -> Unit) {
        val texture = TextureResource.load("textures/soft_glow.png", LoadType.FROM_ASSETS)
        repeat(6) { i ->
            val ray = i == 0
            val file = if (ray) "moon_ray" else "star_minnow"
            val e = withContext(Dispatchers.IO) { Entity.load("asset://models/$file.glb") }
            if (e.enableSpatialTap(if (ray) .59f else .65f, 0f, file)) targets.add(e to ray)
            e.enabled = false
            add(e)
            val skel = e.findSkeletonRootEntity().firstOrNull() ?: e.findSkinnedMeshEntity().firstOrNull() ?: e
            val clip = skel.getAnimationResources().firstOrNull()?.let { skel.playAnimation(it) }
            // Keep the glow independent of the animated skeleton and its tap target.
            val light = UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(if (ray) Color4(.16f,.73f,1f,1f) else Color4(1f,.71f,.29f,1f))
                setBaseColorTexture(texture)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0f)
            }
            val halo = ModelEntity(MeshResource.createPlane(1f,1f),light).apply {
                components[LookAtComponent::class.java] = LookAtComponent()
                components[LookAtComponent::class.java]?.setViewerAsTarget()
                enabled = false
            }
            add(halo)
            creatures.add(Creature(e,checkNotNull(e.components.get<TransformComponent>()),clip,
                halo,light,checkNotNull(halo.components.get<TransformComponent>())))
        }
        Log.i("StarPool","moonlife targets=${targets.size} clips=${creatures.count { it.clip != null }}")
    }

    fun touch(ray: Boolean): Boolean {
        if (ray) {
            if (!rayShown || rayTime < 1f) return false
            rayTime = 0f
        } else {
            if (!fishShown || fishTime < 1f) return false
            fishTime = 0f
        }
        Log.i("StarPool",if (ray) "moon ray wing pass" else "minnows gather")
        return true
    }

    fun reset() {
        fishTime = 10f
        rayTime = 10f
        fishShown = false
        rayShown = false
        creatures.forEach { it.entity.enabled = false; it.halo.enabled = false }
    }

    fun update(swim: SwimStepV3, dt: Float) {
        val h = dt.coerceIn(0f,.1f)
        clock += h
        fishTime += h
        rayTime += h
        val z = swim.z
        val fish = DeepRoute.ease((z-.3f)/1.55f) * DeepRoute.ease((6.55f-z)/1.6f)
        val ray = DeepRoute.ease((z-4.85f)/1.65f) * DeepRoute.ease((10.65f-z)/1.75f)
        fishShown = fish > .5f
        rayShown = ray > .5f
        for ((i, rig) in creatures.withIndex()) {
            val k = if (i==0) ray else fish
            val live = k > .005f
            if (rig.entity.selfEnabled != live) rig.entity.enabled = live
            if (rig.halo.selfEnabled != live) rig.halo.enabled = live
            if (!live) continue
            val x: Float
            val y: Float
            val d: Float
            val yaw: Float
            val bank: Float
            val pitch: Float
            val scale: Float
            val speed: Float
            if (i == 0) {
                // Face the viewer, bank, then glide overhead and arc back.
                val a = clock*.43f
                val arc = sin(PI.toFloat()*(rayTime/5.8f).coerceIn(0f,1f))
                val wave = sin(a)
                x = .67f*wave + 2.8f*(1f-k)
                y = 1.44f + .09f*cos(a) + .24f*arc
                d = 2.85f + .23f*cos(a) - .41f*arc + 1.6f*(1f-k)
                yaw = -90f + 36f*cos(a) + 22f*arc
                bank = 21f*wave + 17f*arc
                pitch = -20f + 4f*sin(2f*a) + 7f*arc
                scale = (.70f+.16f*arc)*sqrt(k)
                speed = .75f + .72f*arc
            } else {
                val group = DeepRoute.ease(fishTime/1.3f) * DeepRoute.ease((6.6f-fishTime)/1.9f)
                val a = clock*.68f + i*.86f
                val trail = clock*.92f - i*.69f
                x = (.93f*sin(a) + .19f*cos(a*2f))*(1f-group)+.59f*sin(trail)*group - 2.5f*(1f-k)
                y = 1.51f + (.18f*cos(a*1.4f)+.034f*i)*(1f-group) + (.19f*sin(trail)+.02f)*group
                d = 1.86f+.15f*i+.29f*cos(a)-group*.38f+1.5f*(1f-k)
                yaw = 87f-79f*cos(a)*(1f-group)-62f*cos(trail)*group
                bank = 12f*sin(a)
                pitch = 10f*cos(a*1.4f)
                scale = (.19f+.011f*i)*sqrt(k)
                speed = .85f+.06f*i+.55f*group
            }
            val px = DeepRoute.side(z)+x
            val py = y-swim.sceneY
            val pulse = EncounterLight.pulse(if (i == 0) rayTime else fishTime, i)
            val width = scale * (if (i == 0) 3.1f else 2.45f) * (1f + .38f*pulse)
            val peak = if (i == 0) .65f else .36f
            rig.light.setOpacity(k * (.10f + .025f*sin(clock*2f+i) + peak*pulse))
            rig.haloPose.setPosition(Vector3(px,py,-z-d-.06f))
            rig.haloPose.setScaleVector(Vector3(width,width,width))
            rig.tr.apply {
                setPosition(Vector3(px,py,-z-d))
                setScaleVector(Vector3(scale,scale,scale))
                setQuaternion(EulerAngles(bank,yaw,pitch).toQuat())
            }
            rig.clip?.setSpeed(speed)
        }
    }
}
