package com.yidianmofa.starpool.scene

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PrimitiveSphereTopology
import com.pico.spatial.core.ecs.resource.SphereOption
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import kotlin.math.sin

/**
 * 水彩视觉主世界（单 StageStyle.Mixed 架构，零裁切洞、零纯色几何球块）：
 * 1. 无缝 360° 水彩天空穹顶（2048x1024），完全入水切 OPAQUE + depthWrite 杜绝 HUD 穿透
 * 2. 岸边水彩拱门、水草、晶石均采用 BlendingMode.MASKED + depthWrite=true，绝不被 2D 悬浮 UI 矩形裁切挖空！
 * 3. 水下 22m 河道构图精简聚焦：单一宏大秘境石拱门框住光之人形 + 焦散沙底 + 丁达尔光柱 + 原画水草与柔彩晶石
 */
class WatercolorWorld(private val sceneRoot: Entity) {
    val worldRoot = Entity().apply { setName("WorldCourseRoot") }
    private val skyDomeEntity: Entity
    private val skyDomeMat: UnlitMaterial
    private val bloomVeilEntity: Entity
    private val bloomVeilMat: UnlitMaterial

    private val shoreRoot = Entity().apply { setName("ShoreCaveRoot") }
    private var shoreCaveBillboard: Entity? = null
    private val shoreCutoutProps = mutableListOf<Entity>()
    private val shoreTransparentMats = mutableListOf<UnlitMaterial>()
    private val shorePortalGlowMat: UnlitMaterial

    private val courseTransparentMats = mutableListOf<UnlitMaterial>()
    private val causticDiscs = mutableListOf<Entity>()
    private val sunbeamMaterials = mutableListOf<UnlitMaterial>()
    private val swayPlants = mutableListOf<Pair<Entity, Float>>()

    private var elapsedSec = 0f
    private var lastFloorY = Tuning.FALLBACK_FLOOR_Y
    private var lastTraveledMeters = 0f
    private var skyIsOpaque = false

    init {
        val skyTex = loadTex("textures/sky_underwater_seamless.jpg")
        val softGlowTex = loadTex("textures/soft_glow.png")

        // 1. 无缝 360° 水彩水下天空穹顶
        val skySphere = MeshResource.createSphere(
            SphereOption(18f).setTopology(PrimitiveSphereTopology.LATLON),
        )
        skyDomeMat = UnlitMaterial.create(BlendingMode.FADE).apply {
            setBaseColor(Tuning.TINT_SHALLOW)
            if (skyTex != null) setBaseColorTexture(skyTex)
            setCullingMode(MaterialCullingMode.FRONT)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        skyDomeEntity = ModelEntity(skySphere, skyDomeMat).apply {
            setName("SkyDome")
            enabled = false
        }
        sceneRoot.addChild(skyDomeEntity)

        // 温暖亮启柔光球壳
        val bloomSphere = MeshResource.createSphere(SphereOption(12f))
        bloomVeilMat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Tuning.TINT_BLOOM)
            setCullingMode(MaterialCullingMode.FRONT)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        bloomVeilEntity = ModelEntity(bloomSphere, bloomVeilMat).apply {
            setName("BloomVeil")
            enabled = false
        }
        sceneRoot.addChild(bloomVeilEntity)

        // 2. 岸边山洞与睡莲星潭
        shorePortalGlowMat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Color4(0.68f, 0.98f, 0.92f, 1f))
            if (softGlowTex != null) setBaseColorTexture(softGlowTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        buildShoreCave()
        sceneRoot.addChild(shoreRoot)

        // 3. 22米水下水彩河道
        buildUnderwaterCourse()
        worldRoot.enabled = false
        sceneRoot.addChild(worldRoot)
    }

    private fun loadTex(path: String): TextureResource? =
        runCatching { TextureResource.load(path, LoadType.FROM_ASSETS) }.getOrNull()

    /** MASKED 镂空不透明材质：写入深度、彻底杜绝被 AttachmentPanel 挖出矩形孔，边缘零白边 */
    private fun makeMaskedCutoutMat(tex: TextureResource, tint: Color4 = Color4(1f, 1f, 0.98f, 1f)): UnlitMaterial =
        UnlitMaterial.create(BlendingMode.MASKED).apply {
            setBaseColor(tint)
            setBaseColorTexture(tex)
            setOpacityThreshold(0.38f)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(true)
            setApplyToneMapping(false)
        }

    suspend fun tryAttachTripoCave(loader: AssetLoader) {
        val tripoCave = loader.tryLoadModel("cave_arch") ?: return
        shoreRoot.findEntity("ShoreCaveWatercolor")?.enabled = false
        tripoCave.components[TransformComponent::class.java]?.apply {
            setPosition(Vector3(0f, 0f, -2.65f))
            setScaleVector(Vector3(2.2f))
        }
        shoreRoot.addChild(tripoCave)
    }

    private fun buildShoreCave() {
        val caveTex = loadTex("textures/cave_arch_watercolor.png")
        val pondTex = loadTex("textures/pond_surface.png")
        val lilyTex = loadTex("textures/plant_lily.png")
        val seagrassTex = loadTex("textures/plant_seagrass.png")

        // 地面上的水彩睡莲星潭（正前方 1.7m，圆润柔边，贴合地板）
        val pondMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(0.96f, 1.0f, 0.99f, 1f))
            if (pondTex != null) setBaseColorTexture(pondTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
            shoreTransparentMats.add(this)
        }
        val pondPlane = ModelEntity(MeshResource.createPlane(2.45f, 2.45f), pondMat).apply {
            setName("ShorePondSurface")
            components[TransformComponent::class.java]?.apply {
                setPosition(Vector3(0f, 0.02f, -1.70f))
                eulerAngles = EulerAngles(-90f, 0f, 0f)
            }
        }
        shoreRoot.addChild(pondPlane)

        // Gloria 原画藤蔓日光石洞拱门（MASKED 硬镂空；当真 3DGS 山洞就绪时自动隐藏，作为无 3DGS 时的 2D 水彩保底）
        if (caveTex != null) {
            val caveMat = makeMaskedCutoutMat(caveTex)
            val caveBillboard = ModelEntity(MeshResource.createPlane(4.25f, 2.12f), caveMat).apply {
                setName("ShoreCaveWatercolor")
                components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0.90f, -2.85f))
            }
            shoreCaveBillboard = caveBillboard
            shoreRoot.addChild(caveBillboard)
        }

        // 洞口微弱水光呼应
        val portalGlow = ModelEntity(MeshResource.createPlane(2.0f, 1.25f), shorePortalGlowMat).apply {
            components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0.72f, -2.78f))
        }
        shoreCutoutProps.add(portalGlow)
        shoreRoot.addChild(portalGlow)

        // 岸边两侧水彩睡莲与水草（MASKED 零纸边，自然收拢于石洞左右脚边）
        if (lilyTex != null) {
            val mat = makeMaskedCutoutMat(lilyTex)
            listOf(Vector3(-1.55f, 0.34f, -2.25f), Vector3(1.58f, 0.32f, -2.18f)).forEachIndexed { i, p ->
                val e = ModelEntity(MeshResource.createPlane(0.72f, 0.72f), mat).apply {
                    components[TransformComponent::class.java]?.apply {
                        setPosition(p)
                        eulerAngles = EulerAngles(0f, if (i == 0) 20f else -20f, 0f)
                    }
                }
                shoreCutoutProps.add(e)
                shoreRoot.addChild(e)
            }
        }
        if (seagrassTex != null) {
            val mat = makeMaskedCutoutMat(seagrassTex)
            listOf(Vector3(-1.95f, 0.44f, -2.55f), Vector3(1.92f, 0.42f, -2.52f)).forEachIndexed { i, p ->
                val e = ModelEntity(MeshResource.createPlane(0.92f, 0.92f), mat).apply {
                    components[TransformComponent::class.java]?.apply {
                        setPosition(p)
                        eulerAngles = EulerAngles(0f, if (i == 0) 15f else -15f, 0f)
                    }
                }
                shoreCutoutProps.add(e)
                shoreRoot.addChild(e)
            }
        }

        shoreRoot.enabled = false
    }

    private fun buildUnderwaterCourse() {
        val floorTex = loadTex("textures/floor_caustics.png")
        val beamTex = loadTex("textures/sunbeam.png")
        val caveTex = loadTex("textures/cave_arch_watercolor.png")
        val seagrassTex = loadTex("textures/plant_seagrass.png")
        val lilyTex = loadTex("textures/plant_lily.png")
        val hyacinthTex = loadTex("textures/plant_hyacinth.png")
        val crystalTextures = listOfNotNull(
            loadTex("textures/crystal_quartz.png"),
            loadTex("textures/crystal_amethyst.png"),
            loadTex("textures/pebble_rose.png"),
            loadTex("textures/pebble_lapis.png"),
        )

        // 1. 温暖金色焦散沙底圆盘
        val floorMesh = MeshResource.createPlane(7.6f, 7.6f)
        val floorMat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
            setBaseColor(Color4(1f, 0.99f, 0.94f, 1f))
            if (floorTex != null) setBaseColorTexture(floorTex)
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
            courseTransparentMats.add(this)
        }
        for (seg in 0..5) {
            val z = -seg * 4.6f
            val disc = ModelEntity(floorMesh, floorMat).apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(0f, 0.02f, z))
                    eulerAngles = EulerAngles(-90f, seg * 37f, 0f)
                }
            }
            causticDiscs.add(disc)
            worldRoot.addChild(disc)
        }

        // 2. 终点秘境宏大石拱门（单一主角框景框住光之人形，取消中段重复小洞门）
        if (caveTex != null) {
            val sanctuaryArchMat = makeMaskedCutoutMat(caveTex, Color4(0.95f, 1.0f, 0.92f, 1f))
            val sanctuaryArch = ModelEntity(MeshResource.createPlane(8.0f, 4.15f), sanctuaryArchMat).apply {
                components[TransformComponent::class.java]?.setPosition(Vector3(0f, 1.88f, -25.8f))
            }
            worldRoot.addChild(sanctuaryArch)
        }

        // 3. Gloria 原画水彩水晶簇与卵石（MASKED 零纸边）
        if (crystalTextures.isNotEmpty()) {
            val crystalMats = crystalTextures.map { makeMaskedCutoutMat(it) }
            val crystalPlane = MeshResource.createPlane(0.54f, 0.54f)
            for (i in 0 until 14) {
                val side = if (i % 2 == 0) -1f else 1f
                val mat = crystalMats[i % crystalMats.size]
                val scale = 0.72f + (i % 3) * 0.24f
                val crystal = ModelEntity(crystalPlane, mat).apply {
                    components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(side * (1.42f + (i % 3) * 0.45f), 0.24f * scale, -1.8f - i * 1.62f))
                        setScaleVector(Vector3(scale))
                    }
                    components[LookAtComponent::class.java] = LookAtComponent()
                    components[LookAtComponent::class.java]?.apply {
                        setViewerAsTarget()
                        alignLocalUpToWorldUp = true
                    }
                }
                worldRoot.addChild(crystal)
            }
        }

        // 4. Gloria 原画水彩水草 / 睡莲 / 凤眼莲 十字交叉面片（MASKED 干净利落）
        val plantTextures = listOfNotNull(seagrassTex, lilyTex, hyacinthTex)
        val plantPlane = MeshResource.createPlane(1.12f, 1.12f)
        if (plantTextures.isNotEmpty()) {
            val plantMats = plantTextures.map { makeMaskedCutoutMat(it) }
            for (i in 0 until 20) {
                val side = if (i % 2 == 0) -1f else 1f
                val z = -1.5f - i * 1.14f
                val x = side * (1.38f + (i % 4) * 0.38f)
                val mat = plantMats[i % plantMats.size]
                val scale = 0.74f + (i % 3) * 0.28f

                val cluster = Entity().apply {
                    components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(x, 0.42f * scale, z))
                        setScaleVector(Vector3(scale))
                    }
                }
                val p1 = ModelEntity(plantPlane, mat)
                val p2 = ModelEntity(plantPlane, mat).apply {
                    components[TransformComponent::class.java]?.eulerAngles = EulerAngles(0f, 90f, 0f)
                }
                cluster.addChild(p1)
                cluster.addChild(p2)
                worldRoot.addChild(cluster)
                swayPlants.add(cluster to (i * 0.7f))
            }
        }

        // 5. 斜射丁达尔暖日光柱
        val beamMesh = MeshResource.createPlane(1.45f, 5.4f)
        val beamZPositions = listOf(-2.0f, -4.4f, -7.8f, -11.5f, -15.5f, -19.2f, -21.8f, -23.0f, -23.4f, -23.8f)
        beamZPositions.forEachIndexed { idx, z ->
            val mat = UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColor(Color4(1.0f, 0.96f, 0.80f, 1f))
                if (beamTex != null) setBaseColorTexture(beamTex)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0f)
                sunbeamMaterials.add(this)
            }
            val xOffset = if (idx >= 7) (idx - 8.0f) * 0.95f else ((idx % 3) - 1) * 1.45f
            val beam = ModelEntity(beamMesh, mat).apply {
                components[TransformComponent::class.java]?.apply {
                    setPosition(Vector3(xOffset, 2.55f, z))
                    eulerAngles = EulerAngles(0f, (idx * 25f) % 60f - 30f, -14f)
                }
            }
            worldRoot.addChild(beam)
        }
    }

    fun alignToFloor(floorY: Float) {
        lastFloorY = floorY
        shoreRoot.components[TransformComponent::class.java]?.setPosition(Vector3(0f, floorY, 0f))
        updateCoursePosition(lastTraveledMeters)
    }

    fun updateCoursePosition(traveledMeters: Float) {
        lastTraveledMeters = traveledMeters
        worldRoot.components[TransformComponent::class.java]?.setPosition(
            Vector3(0f, lastFloorY, traveledMeters),
        )
    }

    fun tick(
        dt: Float,
        worldFadeAlpha: Float,
        shoreFadeAlpha: Float,
        courseProgress: Float,
        bloomIntensity: Float,
        swimVelocity: Float,
        use3dgsShore: Boolean = false,
        use3dgsUnderwater: Boolean = false,
    ) {
        elapsedSec += dt

        // 1. 岸边显隐（启用一体化真 3DGS 山洞+水潭时，隐藏旧的平面贴片与分离水盘，让山洞与星潭浑然一体）
        val shoreVisible = shoreFadeAlpha > 0.12f
        shoreRoot.enabled = shoreVisible && !use3dgsShore
        if (shoreVisible && !use3dgsShore) {
            shoreCaveBillboard?.enabled = true
            shoreCutoutProps.forEach { it.enabled = true }
            shoreTransparentMats.forEach { it.setOpacity(shoreFadeAlpha * 0.94f) }
            val glowBreath = 0.20f + 0.14f * sin(elapsedSec * 1.6f)
            shorePortalGlowMat.setOpacity(shoreFadeAlpha * glowBreath)
        }

        // 2. 水下水彩穹顶：无缝融合 VST + 三段水域色调渐变；3DGS 激活时隐藏平面贴片河道避免穿插
        val domeVisible = worldFadeAlpha > 0.01f
        skyDomeEntity.enabled = domeVisible
        worldRoot.enabled = !use3dgsUnderwater && worldFadeAlpha > 0.15f
        if (domeVisible) {
            val zoneTint = computeZoneTint(courseProgress)
            val finalTint = MathExt.lerpColor(zoneTint, Tuning.TINT_BLOOM, bloomIntensity * 0.65f, 1f)
            skyDomeMat.setBaseColor(finalTint)
            val shouldBeOpaque = worldFadeAlpha >= 0.98f
            if (shouldBeOpaque != skyIsOpaque) {
                skyIsOpaque = shouldBeOpaque
                if (shouldBeOpaque) {
                    skyDomeMat.setBlendingMode(BlendingMode.OPAQUE)
                    skyDomeMat.setDepthWrite(true)
                } else {
                    skyDomeMat.setBlendingMode(BlendingMode.FADE)
                    skyDomeMat.setDepthWrite(false)
                }
            }
            skyDomeMat.setOpacity(worldFadeAlpha)

            skyDomeEntity.components[TransformComponent::class.java]?.eulerAngles =
                EulerAngles(0f, (elapsedSec * 0.35f) % 360f, 0f)

            courseTransparentMats.forEach { it.setOpacity(worldFadeAlpha * 0.92f) }

            causticDiscs.forEachIndexed { idx, disc ->
                val dir = if (idx % 2 == 0) 1f else -1f
                disc.components[TransformComponent::class.java]?.eulerAngles =
                    EulerAngles(-90f, idx * 37f + elapsedSec * 2.2f * dir, 0f)
            }

            val beamZoneFactor = when {
                courseProgress < 0.35f -> 0.85f
                courseProgress < 0.70f -> MathExt.lerp(0.85f, 0.28f, (courseProgress - 0.35f) / 0.35f)
                else -> MathExt.lerp(0.28f, 1.00f, (courseProgress - 0.70f) / 0.30f)
            }
            sunbeamMaterials.forEachIndexed { idx, mat ->
                val shimmer = 0.75f + 0.25f * sin(elapsedSec * 0.9f + idx)
                mat.setOpacity(worldFadeAlpha * beamZoneFactor * shimmer * (0.50f + bloomIntensity * 0.35f))
            }

            val swayAmp = 4.5f + swimVelocity * 9.0f
            swayPlants.forEach { (plant, phase) ->
                val roll = sin(elapsedSec * 1.4f + phase) * swayAmp
                plant.components[TransformComponent::class.java]?.eulerAngles = EulerAngles(0f, phase * 30f, roll)
            }
        }

        // 拥抱阶段暖光由 OPAQUE SkyDome + 丁达尔光柱晕染（杜绝 ADD 光罩球在 HUD 面板后留下矩形色差），仅在 BLOOM 高潮期展开全屏暖光罩
        val veilFactor = MathExt.clamp01((bloomIntensity - 0.48f) / 0.52f)
        val bloomVisible = veilFactor > 0.02f
        bloomVeilEntity.enabled = bloomVisible
        if (bloomVisible) {
            bloomVeilMat.setOpacity(veilFactor * 0.62f)
        }
    }

    private fun computeZoneTint(progress: Float): Color4 = when {
        progress < 0.35f -> Tuning.TINT_SHALLOW
        progress < 0.70f -> {
            val t = MathExt.smoothstep((progress - 0.35f) / 0.35f)
            MathExt.lerpColor(Tuning.TINT_SHALLOW, Tuning.TINT_DEEP, t, 1f)
        }
        else -> {
            val t = MathExt.smoothstep((progress - 0.70f) / 0.30f)
            MathExt.lerpColor(Tuning.TINT_DEEP, Tuning.TINT_SANCTUARY, t, 1f)
        }
    }
}
