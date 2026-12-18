package com.yidianmofa.starpool.underwater.v3

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import kotlin.math.sin

import kotlin.math.cos
import kotlin.math.sqrt

private fun distance(a: Vector3, b: Vector3): Float {
    val x = a.x-b.x
    val y = a.y-b.y
    val z = a.z-b.z
    return sqrt(x*x + y*y + z*z)
}

internal class PalmLights {
    private class Spark(val entity: Entity, val tr: TransformComponent)
    private val points = mutableListOf<Spark>()
    private val trail = arrayOfNulls<Vector3>(10)
    private var last = 0f
    private var contact = false
    private var cool = 0f
    private var held = false
    private var release = -1f
    private var origin = Vector3(0f, 1.32f, -0.85f)
    var palm: Vector3? = null
        private set
    var alarm = 0f
        private set

    fun build(add: (Entity) -> Unit) {
        runCatching {
            val tex = TextureResource.load("textures/soft_glow.png", LoadType.FROM_ASSETS)
            val mesh = MeshResource.createPlane(0.11f, 0.11f)
            val materials = listOf(Color4(0.5f,0.93f,1f,1f), Color4(1f,0.77f,0.32f,1f)).map {
                UnlitMaterial.create(BlendingMode.ADD).apply {
                    setBaseColor(it)
                    setBaseColorTexture(tex)
                    setCullingMode(MaterialCullingMode.NONE)
                    setDepthWrite(false)
                    setApplyToneMapping(false)
                    setOpacity(0.84f)
                }
            }
            repeat(19) { i ->
                val e = ModelEntity(mesh, materials[if (i < 10) 0 else 1])
                e.components[LookAtComponent::class.java] = LookAtComponent()
                e.components[LookAtComponent::class.java]?.setViewerAsTarget()
                e.enabled = false
                add(e)
                points.add(Spark(e, e.components.get<TransformComponent>()!!))
            }
        }.onFailure { Log.w("StarPool", "palm lights unavailable", it) }
    }

    fun scatter() { alarm = 1f }

    fun reset() {
        flash = 0f
        held = false
        release = -1f
        alarm = 0f
        trail.fill(null)
        contact = false
        palm = null
    }

    private fun show(i: Int, pos: Vector3?, size: Float) {
        val point = points.getOrNull(i) ?: return
        val visible = pos != null && size > 0.01f
        if (point.entity.enabled != visible) point.entity.enabled = visible
        if (visible && pos != null) {
            point.tr.setPosition(pos)
            point.tr.setScaleVector(Vector3(size,size,size))
        }
    }

    fun touches(jelly: Vector3, swim: SwimStepV3, t: Float): Boolean {
        val bell = Vector3(jelly.x + swim.x, jelly.y, jelly.z + swim.z)
        val near = listOfNotNull(trail[0], trail[5]).any { distance(it,bell) < 0.34f }
        val fired = near && !contact && t > cool
        if (fired) cool = t + 1.5f
        contact = near
        return fired
    }

    private var flash = 0f
    fun strokeFlash() { flash = 1f }

    fun update(l: Vector3?, r: Vector3?, story: SevenActs, dt: Float, t: Float, veil: Float): Boolean {
        val h = dt.coerceIn(0f, 0.1f)
        flash = (flash - h * 1.8f).coerceAtLeast(0f)
        alarm = (alarm - h * 0.6f).coerceAtLeast(0f)
        palm = r ?: l
        if (t-last >= 0.045f) {
            for (i in 0..1) {
                val now = if (i == 0) l else r
                val start = i*5
                val old = trail[start]
                if (now != null && old != null && distance(now,old) > (t-last)*0.85f) alarm = 1f
                for (j in start+4 downTo start+1) trail[j] = trail[j-1]
                trail[start] = now
            }
            last = t
        }
        for (i in trail.indices) {
            val a = trail[i]
            val age = i % 5
            val q = if (a == null) null else Vector3(a.x+0.018f*sin(t*3+i),a.y+0.017f*age,a.z-0.03f)
            show(i,q,(0.76f-age*0.13f)*(1f-veil)*(1f+.75f*flash))
        }
        if (veil > 0.01f) {
            for (i in 0..8) {
                val y = (t * 0.095f + i*0.618f) % 1f
                val x = 0.44f * sin(i*8.37f+0.16f*t)
                show(10+i, Vector3(x,1.27f+0.74f*y,-0.72f), veil*sin(3.14159f*y)*(0.16f+0.06f*(i%3)))
            }
            return false
        }
        var pulse = false
        if (story.gathering && release < 0f) {
            if (l != null && r != null) {
                val d = distance(l,r)
                if (d < 0.32f) held = true
                if (held && d < 0.48f) origin = Vector3((l.x+r.x)/2,(l.y+r.y)/2+0.07f,(l.z+r.z)/2-0.07f)
                if (held && d > 0.48f && story.time > 53f) release = 0f
            }
            if (!held) origin = Vector3(-0.25f,1.38f,-1.45f)
            if (story.time > 61f) release = 0f
            pulse = release == 0f
        }
        if (release >= 0f) release += h
        val u = (release / 5f).coerceIn(0f,1f)
        val amount = if (story.gathering) ((story.time-48f)/3f).coerceIn(0f,1f)*(1f-u*u) else 0f
        if (amount <= 0f) {
            for (i in 10..18) show(i, null, 0f)
            return pulse
        }
        for (i in 0..8) {
            val angle = i*0.7854f+t
            val radius = if (i == 8) 0f else 0.055f + (1f-amount)*0.13f
            val pos = Vector3(
                origin.x * (1f-u) + radius * cos(angle),
                origin.y * (1f-u) + EndingStageV3.STAR_Y * u + radius * sin(angle) + 0.13f * sin(3.14f*u),
                origin.z * (1f-u) - (EndingStageV3.DISTANCE - 0.06f) * u,
            )
            show(10+i,pos,amount * if (i==8) 2.6f else 0.8f)
        }
        return pulse
    }
}
