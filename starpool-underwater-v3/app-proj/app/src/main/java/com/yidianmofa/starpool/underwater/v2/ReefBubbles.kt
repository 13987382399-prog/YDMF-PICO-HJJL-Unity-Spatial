package com.yidianmofa.starpool.underwater.v2

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.underwater.v3.applyMaterialTreeV3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Two small pockets, never a continuous particle fountain. Dimensions in metres. */
internal object BubbleTide {
    private data class Pocket(val x: Float, val z: Float, val start: Float, val period: Float)
    private data class Drop(val pocket: Pocket, val delay: Float, val diameter: Float,
                            val lift: Float, val seed: Float)
    data class Pose(val x: Float, val y: Float, val z: Float, val size: Float, val squash: Float)
    private val channel = Pocket(0.18f, -2.74f, 5.28f, 11.71f)
    private val lee = Pocket(1.66f, -3.14f, 0.67f, 13.09f)
    private val drops = listOf(
        Drop(channel, 0f,    0.046f, 0.551f, 0.8f),
        Drop(channel, 0.49f, 0.066f, 0.558f, 3.2f),
        Drop(channel, 0.73f, 0.030f, 0.517f, 4.9f),
        Drop(channel, 1.21f, 0.041f, 0.537f, 2.1f),
        Drop(lee, 0f,    0.033f, 0.584f, 5.3f),
        Drop(lee, 0.31f, 0.051f, 0.554f, 1.5f),
        Drop(lee, 0.92f, 0.026f, 0.541f, 3.4f),
    )
    val count get() = drops.size

    private fun ease(t: Float): Float {
        val v = t.coerceIn(0f, 1f)
        return v*v*(3f-2f*v)
    }

    fun sample(index: Int, sec: Float): Pose? {
        if (!sec.isFinite() || sec < 0f) return null
        val d = drops[index]
        val p = d.pocket
        val age = (sec + p.start - d.delay) % p.period
        if (age < 0f) return null
        val y = -0.85f + age * (d.lift + age * 0.0055f) + 0.014f * sin(age * 2.7f + d.seed)
        // Taper off before the wave trough. Never wrap a visible particle.
        val edge = min(ease(age / 0.36f), ease((4.02f - y) / 0.46f))
        if (edge <= 0.005f) return null
        val wobble = sin(4.1f * age + d.seed)
        val x = p.x + 0.029f * age + 0.086f * sin(0.81f * sec + p.start) +
            0.058f * cos(1.56f * age + d.seed) + 0.018f * wobble
        val z = p.z + 0.091f * cos(0.72f * sec + d.seed) + 0.026f * sin(2.7f * age)
        val size = d.diameter * edge * (0.95f + 0.014f * age)
        return Pose(x, y, z, size, 0.969f + 0.052f * wobble)
    }
}

/**
 * One shared transparent material on closed shells. The texture bakes a skylight
 * crescent and a sand reflection, not a screen-space refraction pass. No colliders.
 */
internal class ReefBubbles {
    private class Rig(val entity: Entity, val transform: TransformComponent, var live: Boolean = true)
    private val rigs = ArrayList<Rig>()

    suspend fun spawn(addEntity: (Entity) -> Unit) {
        val base = withContext(Dispatchers.IO) { Entity.load("asset://models/v3_reef_bubble.glb") }
        val film = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 1f, 1f, 1f))
            setBaseColorTexture(TextureResource.load("textures/v3_reef_bubble_film.png"))
            setDepthTest(true)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.BACK)
        }
        applyMaterialTreeV3(base, film)
        rigs.clear()
        for (index in 0 until BubbleTide.count) {
            val entity = if (index == 0) base else base.clone(Entity.CloneOptions(true, true)) ?: break
            rigs += Rig(entity, checkNotNull(entity.components.get<TransformComponent>()))
        }
        update(0f)
        for (r in rigs) addEntity(r.entity)
    }

    fun update(sec: Float) {
        for (i in rigs.indices) {
            val rig = rigs[i]
            val pose = BubbleTide.sample(i, sec)
            if (rig.live != (pose != null)) {
                rig.live = pose != null
                rig.entity.enabled = rig.live
            }
            if (pose == null) continue
            val s = pose.size
            // Align the baked reflection to the opening viewpoint, never to
            // head movement. Preserve volume during the gentle oval wobble.
            val pitch = atan2(pose.y - 1.34f, -pose.z) * 57.29578f
            val yaw = atan2(0.16f - pose.x, -pose.z) * 57.29578f
            rig.transform.setPosition(Vector3(pose.x, pose.y, pose.z))
            rig.transform.setScaleVector(Vector3(s / pose.squash, s * pose.squash, s))
            rig.transform.setQuaternion(EulerAngles(pitch, yaw, 0f).toQuat())
        }
    }
}
