package com.yidianmofa.starpool.underwater.v3

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Vector3
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A small pool of additive waves in the same coordinates as the jellyfish. */
internal class JellyRipples {
    private class Layer(val entity: Entity, val transform: TransformComponent, val material: UnlitMaterial)
    private val layers = mutableListOf<Layer>()
    private val clock = RippleClock()
    private var chapter: StarPoolChapter? = null
    val active get() = clock.active

    fun build(add: (Entity) -> Unit) {
        runCatching {
            val mesh = MeshResource.createPlane(1f, 0.60f)
            repeat(2) { index ->
                val texture = TextureResource.create(drawWave(index))
                val material = UnlitMaterial.create(BlendingMode.ADD).apply {
                    setBaseColorTexture(texture)
                    setDepthWrite(false)
                    setCullingMode(MaterialCullingMode.NONE)
                    setApplyToneMapping(false)
                    setOpacity(0f)
                }
                val wave = ModelEntity(mesh, material)
                wave.components[LookAtComponent::class.java] = LookAtComponent()
                wave.components[LookAtComponent::class.java]?.apply {
                    setViewerAsTarget()
                    alignLocalUpToWorldUp = true
                }
                wave.enabled = false
                add(wave)
                layers.add(Layer(wave, requireNotNull(wave.components.get<TransformComponent>()), material))
            }
        }.onFailure { Log.e("StarPool", "Ripple setup failed", it) }
    }

    fun trigger(inChapter: StarPoolChapter) {
        chapter = inChapter
        clock.start()
        Log.i("StarPool", "jelly ripple chapter=$chapter layers=${layers.size}")
    }

    fun clear() {
        clock.clear()
        layers.forEach { it.entity.enabled = false }
    }

    fun update(dt: Float, shown: StarPoolChapter, center: Vector3, swim: SwimStepV3, offset: Float, scale: Float) {
        if (!active) return
        clock.advance(dt)
        if (!active || chapter != shown) { clear(); return }
        layers.forEachIndexed { i, wave ->
            val alpha = clock.opacity(i)
            if (wave.entity.enabled != (alpha > 0f)) wave.entity.enabled = alpha > 0f
            if (alpha > 0f) {
                val width = clock.width(i) * scale
                wave.transform.setPosition(Vector3(center.x + swim.sceneX,
                    center.y + offset + (0.04f - i*0.063f)*scale, center.z + swim.z + 0.035f*scale))
                wave.transform.setScaleVector(Vector3(width,width,width))
                wave.material.setOpacity(alpha * if (i == 0) 1f else clock.sparkle())
            }
        }
    }

    // Bake light falloff, thin crests and scattered four-point stars once at scene load.
    private fun drawWave(index: Int): Bitmap {
        val image = Bitmap.createBitmap(768, 460, Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        c.drawColor(Color.BLACK)
        c.translate(384f,230f)
        val rng = Random(41 + index)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val crest = Path()
        fun radius(a: Float) = 1f + 0.016f*sin(5f*a+index) + 0.01f*sin(11f*a+2f*index)
        for (i in 0..360) {
            val a = i * 0.017453293f
            val x = 309f*cos(a)*radius(a)
            val y = 136f*sin(a)*radius(a)
            if (i == 0) crest.moveTo(x,y) else crest.lineTo(x,y)
        }
        crest.close()
        paint.style = Paint.Style.STROKE
        val color = if (index == 0) Color.rgb(88,235,255) else Color.rgb(255,206,105)
        for (w in listOf(55f,32f,17f,8f,3.6f)) {
            paint.strokeWidth = w
            paint.color = if (w < 4f) Color.WHITE else color
            paint.alpha = (880f/w).toInt().coerceAtMost(255)
            c.drawPath(crest,paint)
        }
        paint.style = Paint.Style.FILL
        repeat(100) { i ->
            val a = (i+rng.nextFloat())*0.06283185f
            val r = radius(a) + (rng.nextFloat()-0.5f)*0.24f
            val x = 309f*cos(a)*r
            val y = 136f*sin(a)*r
            val size = if (i%9==0) 12f+10f*rng.nextFloat() else 1.8f+rng.nextFloat()*3.8f
            paint.shader = RadialGradient(x,y,size*2.4f, color,Color.TRANSPARENT,Shader.TileMode.CLAMP)
            paint.alpha = 205
            c.drawCircle(x,y,size*2.4f,paint)
            paint.shader = null
            paint.color = Color.WHITE
            if (i%9==0) {
                val star = Path()
                star.moveTo(x, y-size*1.35f)
                star.quadTo(x+size*0.09f,y-size*0.1f,x+size,y)
                star.quadTo(x+size*0.09f,y+size*0.1f,x,y+size*1.35f)
                star.quadTo(x-size*0.09f,y+size*0.1f,x-size,y)
                star.quadTo(x-size*0.09f,y-size*0.1f,x,y-size*1.35f)
                c.drawPath(star,paint)
            } else c.drawCircle(x,y,size*0.7f,paint)
        }
        return image
    }
}
