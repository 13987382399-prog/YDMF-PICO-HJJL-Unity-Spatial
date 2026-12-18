package com.yidianmofa.starpool.underwater.v3

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val ENDING_TAG = "StarPoolEnding"

/**
 * 结尾的画面与声音：捧星女神像与水下柔光、下沉 / 上浮的光罩、引路光球的光晕。
 * 只读 [EndingSequenceV3] 的状态，不含任何流程判断。
 */
internal class EndingStageV3 {
    /** 挂在深水场景下，随划水一起靠近 */
    val root = Entity().apply { setName("EndingLightBeing") }

    /** 可被轻触的实体；碰撞体不可用时为 null */
    var tapTarget: Entity? = null
        private set

    private val glints = mutableListOf<TransformComponent>()
    private var mist: UnlitMaterial? = null
    private var coreMat: UnlitMaterial? = null
    private var shaftsMat: UnlitMaterial? = null
    private var shaftsTr: TransformComponent? = null
    private var auraMat: UnlitMaterial? = null
    private var bloomMat: UnlitMaterial? = null
    private var auraTr: TransformComponent? = null
    private var bloomTr: TransformComponent? = null
    private var built = false
    private var shown = false

    suspend fun build(addToDeepWorld: (Entity) -> Unit): Boolean = try {
        val beingTex = withContext(Dispatchers.IO) {
            TextureResource.load("textures/tidal_spirit.png", LoadType.FROM_ASSETS)
        }
        val glowTex = TextureResource.load("textures/soft_glow.png", LoadType.FROM_ASSETS)

        val core = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(.87f, .99f, 1f, 1f))
            setBaseColorTexture(beingTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        val aura = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(.26f, .77f, 1f, 1f))
            setBaseColorTexture(glowTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        val bloom = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(1f, .79f, .38f, 1f))
            setBaseColorTexture(glowTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }

        fun billboard(w: Float, h: Float, mat: UnlitMaterial, z: Float, y: Float = 0f, x: Float = 0f): Entity =
            ModelEntity(MeshResource.createPlane(w, h), mat).apply {
                components[TransformComponent::class.java]?.setPosition(Vector3(x, y, z))
                components[LookAtComponent::class.java] = LookAtComponent()
                components[LookAtComponent::class.java]?.apply {
                    setViewerAsTarget()
                    alignLocalUpToWorldUp = true
                }
            }

        // One soft, edge-faded shaft layer, disabled with the rest of the vision.
        val beams = withContext(Dispatchers.IO) {
            TextureResource.load("textures/dawn_beams.png", LoadType.FROM_ASSETS)
        }
        val shafts = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(.30f, .78f, 1f, 1f))
            setBaseColorTexture(beams)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        val sunlight = billboard(5.2f, 3.9f, shafts, -.54f, 1.26f)
        shaftsMat = shafts
        shaftsTr = sunlight.components[TransformComponent::class.java]
        root.addChild(sunlight)
        val auraEntity = billboard(2.85f, 3.1f, aura, -0.16f, 0.24f)
        val coreEntity = billboard(HEIGHT * 2f/3f, HEIGHT, core, 0f, 0f, -STAR_SIDE)
        val bloomEntity = billboard(.72f, .72f, bloom, 0.04f, STAR_OFFSET)
        val dust = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(.94f, .92f, .54f, 1f))
            setBaseColorTexture(glowTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        mist = dust
        repeat(18) { index ->
            if (index % 4 == 0) delay(8L)
            val mote = billboard(.056f, .076f, dust, 0f)
            mote.components[TransformComponent::class.java]?.let { glints.add(it) }
            root.addChild(mote)
        }
        root.addChild(auraEntity)
        root.addChild(coreEntity)
        root.addChild(bloomEntity)
        root.components[TransformComponent::class.java]?.setPosition(
            Vector3(LOCAL_X, LOCAL_Y, LOCAL_Z),
        )
        root.enabled = false

        coreMat = core
        auraMat = aura
        bloomMat = bloom
        auraTr = auraEntity.components[TransformComponent::class.java]
        bloomTr = bloomEntity.components[TransformComponent::class.java]

        if (root.enableSpatialTap(0.85f, 0f, "light_being")) tapTarget = root
        addToDeepWorld(root)
        built = true
        Log.i(ENDING_TAG, "light being ready (tap=${tapTarget != null})")
        true
    } catch (t: Throwable) {
        Log.e(ENDING_TAG, "light being unavailable; ending falls back to text only", t)
        false
    }

    fun apply(seq: EndingSequenceV3, t: Float) {
        if (!built) return
        val presence = seq.presence
        val bloom = seq.bloom
        val visible = presence > 0.01f || bloom > 0.01f
        if (shown != visible) { shown = visible; root.enabled = visible }
        if (!visible) return

        // Glints move both behind and in front of the apparition for binocular depth.
        mist?.setOpacity(.98f * presence)
        glints.forEachIndexed { i, tr ->
            val phase = i * 2.4f + t * .23f
            val rise = (i * .618f + t * (.066f + .012f * (i%4))) % 1f
            val size = sin(rise * 3.14159f) * (.83f + .34f * sin(i + t * 2.3f))
            tr.setPosition(Vector3(.99f * sin(phase), (rise-.39f)*2.25f, .47f * sin(phase+1.57f)))
            tr.setScaleVector(Vector3(size,size,size))
        }
        val breath = 0.5f + 0.5f * sin(t * 0.85f)
        val radiance = (bloom / .28f).coerceIn(0f, 1f)
        val spread = 1f + .035f * sin(.39f*t) + .14f * radiance
        shaftsTr?.setScaleVector(Vector3(spread, 1f, 1f))
        shaftsMat?.setOpacity(presence * (.66f + .10f * breath + .22f * radiance))
        coreMat?.setOpacity((.75f + .045f * breath) * presence)
        auraMat?.setOpacity(presence * (.55f + .08f * breath + .20f * radiance))
        val a = 1f + 0.05f * breath + 0.25f * bloom
        auraTr?.setScaleVector(Vector3(a, a, a))
        bloomMat?.setOpacity(presence * (.51f + .13f * breath + .24f * radiance))
        val b = .73f + .19f * breath + .45f * radiance
        bloomTr?.setScaleVector(Vector3(b, b, b))
    }

    companion object {
        private const val HEIGHT = 1.54f
        private const val STAR_SIDE = HEIGHT * (589f-512f)/1536f
        private const val STAR_OFFSET = HEIGHT * (0.5f - 412f/1536f)
        val STAR_Y = DeepRoute.STAR_Y - DeepRoute.lift(DeepRoute.END)
        const val DISTANCE = -DeepRoute.STAR_Z - DeepRoute.END
        const val LOCAL_X = DeepRoute.STAR_X
        const val LOCAL_Y = DeepRoute.STAR_Y - STAR_OFFSET
        const val LOCAL_Z = DeepRoute.STAR_Z
    }
}

/**
 * 下沉 / 上浮用的光罩：一个罩住头部的球。下沉时是深海的暗色，上浮时是水面的亮色；
 * 什么时候多浓由 [DepthTransitionV3] 决定。
 */
internal class ChapterVeilV3 {
    private var mat: UnlitMaterial? = null
    private var entity: Entity? = null
    private var shown = false
    private var lastAlpha = -1f

    fun build(addToStage: (Entity) -> Unit): Boolean = try {
        val m = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(DARK)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        val e = ModelEntity(MeshResource.createSphere(RADIUS), m).apply {
            setName("ChapterVeil")
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.5f, 0f))
            enabled = false
        }
        addToStage(e)
        mat = m
        entity = e
        true
    } catch (t: Throwable) {
        Log.w(ENDING_TAG, "chapter veil unavailable; chapters switch without a fade", t)
        false
    }

    fun tint(direction: DepthTransitionV3.Direction) {
        mat?.setBaseColor(if (direction == DepthTransitionV3.Direction.SINK) DARK else LIGHT)
        lastAlpha = -1f
    }

    fun set(alpha: Float) {
        val a = alpha.coerceIn(0f, 1f)
        val visible = a > 0.004f
        if (shown != visible) {
            shown = visible
            entity?.enabled = visible
        }
        if (visible && (kotlin.math.abs(a - lastAlpha) > 0.004f || (a == 1f && lastAlpha != 1f))) {
            lastAlpha = a
            mat?.setOpacity(a)
        }
    }

    private companion object {
        const val RADIUS = 1.1f
        val DARK = Color4(0.014f, 0.105f, 0.19f, 1f)
        val LIGHT = Color4(0.20f, 0.50f, 0.53f, 1f)
    }
}

/** 浅滩里引路的光球：给原来的金线加一团看得见的暖光，离得越近越亮，让人明白可以穿过去。 */
internal class GuideGlowV3 {
    private var coreMat: UnlitMaterial? = null
    private var haloMat: UnlitMaterial? = null
    private var tr: TransformComponent? = null

    fun build(addToShallowWorld: (Entity) -> Unit): Boolean = try {
        val glowTex = TextureResource.load("textures/soft_glow.png", LoadType.FROM_ASSETS)
        fun glow(size: Float, color: Color4, z: Float): Pair<Entity, UnlitMaterial> {
            val m = UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(color)
                setBaseColorTexture(glowTex)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0f)
            }
            val e = ModelEntity(MeshResource.createPlane(size, size), m).apply {
                components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, z))
                components[LookAtComponent::class.java] = LookAtComponent()
                components[LookAtComponent::class.java]?.apply {
                    setViewerAsTarget()
                    alignLocalUpToWorldUp = true
                }
            }
            return e to m
        }
        val (halo, hm) = glow(1.5f, Color4(1.0f, 0.80f, 0.48f, 1f), -0.06f)
        val (core, cm) = glow(0.62f, Color4(1.0f, 0.95f, 0.80f, 1f), 0f)
        val root = Entity().apply { setName("GuideGlow") }
        root.addChild(halo)
        root.addChild(core)
        addToShallowWorld(root)
        coreMat = cm
        haloMat = hm
        tr = root.components[TransformComponent::class.java]
        true
    } catch (t: Throwable) {
        Log.w(ENDING_TAG, "guide glow unavailable; only the original wisp is shown", t)
        false
    }

    /** [near] 0..1：离光球多近 */
    fun update(x: Float, y: Float, z: Float, t: Float, near: Float, visibility: Float = 1f) {
        val breath = 0.5f + 0.5f * sin(t * 1.4f)
        tr?.apply {
            setPosition(Vector3(x, y, z))
            val s = 0.92f + 0.08f * breath + 0.12f * near
            setScaleVector(Vector3(s, s, s))
        }
        coreMat?.setOpacity(visibility * (0.60f + 0.12f * breath + 0.25f * near).coerceIn(0f, 1f))
        haloMat?.setOpacity(visibility * (0.34f + 0.10f * breath + 0.22f * near).coerceIn(0f, 1f))
    }
}

/** 结尾的三个提示音：共鸣（字幕开始）、每句升调、上浮。失败时保持静音，不影响流程。 */
internal class EndingAudioV3(context: Context) {
    private val pool: SoundPool? = runCatching {
        SoundPool.Builder()
            .setMaxStreams(3)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .build()
    }.getOrNull()
    private val ids = HashMap<String, Int>()

    init {
        val p = pool
        if (p != null) {
            for (name in listOf(RESONANCE, HEAL, BLOOM, SWIM, WHALE)) {
                runCatching {
                    context.assets.openFd("audio/$name").use { ids[name] = p.load(it, 1) }
                }.onFailure { Log.w(ENDING_TAG, "sfx $name unavailable: ${it.message}") }
            }
        }
    }

    fun onEvent(event: EndingEvent, lineIndex: Int, muted: Boolean) {
        if (muted) return
        when (event) {
            EndingEvent.HEALING_STARTED -> play(RESONANCE, 0.32f, 1f)
            EndingEvent.LINE_STARTED -> play(HEAL, 0.27f, 1f + 0.10f * lineIndex.coerceIn(0, 4))
            EndingEvent.RISE_STARTED -> play(BLOOM, 0.32f, 1f)
            else -> Unit
        }
    }

    fun playSwim(muted: Boolean) {
        if (!muted) play(SWIM, 0.55f, 1f)
    }

    private var song = 0
    private var songRemaining = 0f
    fun sing(muted: Boolean) {
        if (muted || songRemaining > 0f) return
        val id = ids[WHALE] ?: return
        song = pool?.play(id, 0f, 0f, 1, 0, 1f) ?: 0
        songRemaining = 8f
    }
    fun panSong(dt: Float, pan: Float, muted: Boolean) {
        if (songRemaining <= 0f) return
        songRemaining -= dt
        if (muted || songRemaining <= 0f) {
            pool?.stop(song)
            songRemaining = 0f
        } else {
            pool?.setVolume(song, 0.42f*(1f-pan), 0.42f*(1f+pan))
        }
    }

    private fun play(name: String, volume: Float, rate: Float) {
        val id = ids[name] ?: return
        runCatching { pool?.play(id, volume, volume, 1, 0, rate) }
    }

    fun release() {
        runCatching { pool?.release() }
    }

    private companion object {
        const val WHALE = "star_whale.wav"
        const val RESONANCE = "sfx_05_embrace_resonance.wav"
        const val HEAL = "sfx_06_heal_2.wav"
        const val BLOOM = "sfx_07_bloom.wav"
        const val SWIM = "sfx_02_swim_light.wav"
    }
}
