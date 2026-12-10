package com.yidianmofa.starpool.scene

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
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.SwimSample
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class JellyState { IDLE, FLEE, RETURN, CURIOUS }

private class JellyfishAgent(
    val entity: Entity,
    val material: UnlitMaterial,
    val homeLocalPos: Vector3,
    val baseScale: Float,
    val phaseOffset: Float,
) {
    var localPos: Vector3 = homeLocalPos
    var state: JellyState = JellyState.IDLE
    var fleeDir: Vector3 = Vector3(0f, 1f, 0f)
    var fleeTimer: Float = 0f
}

private class FishSchool(
    val centerHome: Vector3,
    val orbitRadiusX: Float,
    val orbitRadiusZ: Float,
    val fishEntities: List<Entity>,
    val offsets: List<Vector3>,
    val phase: Float,
) {
    var fleeOffset: Vector3 = Vector3.ZERO
    var fleeTimer: Float = 0f
    var fleeDir: Vector3 = Vector3(1f, 0f, 0f)
}

/**
 * 水下生物生态（总 Entity = 14 水母 + 36 银鱼 = 50 ≤ 60 预算）：
 * - 14 只海月水母（浅潭 4 / 深潭 7 / 秘境 3），使用 Gloria 原画水彩水母贴图（支持 models/jellyfish.glb 热替换）
 * - 水母状态机：IDLE -> FLEE (0.35m 感知，0.9m/s 持续 1.2s) -> RETURN
 * - 彩蛋：掌心朝上静止 3s，最近一只水母缓慢飘至掌心上方转圈并留下荧光环
 * - 3 群 × 12 条自然银鱼：椭圆巡游，手掌进入 0.6m 整群避让，0.8s 回归
 */
class Creatures(private val worldRoot: Entity, private val sceneRoot: Entity) {
    private val jellies = mutableListOf<JellyfishAgent>()
    private val schools = mutableListOf<FishSchool>()
    private val fishMaterials = mutableListOf<UnlitMaterial>()

    // 彩蛋荧光环
    private val ringEntity: Entity
    private val ringMat: UnlitMaterial
    private var ringAlpha = 0f

    private var elapsedSec = 0f
    private var palmStillSec = 0f
    private var lastStillPalmPos: Vector3? = null
    private var curiousJelly: JellyfishAgent? = null

    init {
        val jellyTex = runCatching {
            TextureResource.load("textures/jellyfish_watercolor.png", LoadType.FROM_ASSETS)
        }.getOrNull()
        val fishTex = runCatching {
            TextureResource.load("textures/fish_watercolor.png", LoadType.FROM_ASSETS)
        }.getOrNull()

        val rng = Random(20261210)
        val jellyPlane = MeshResource.createPlane(0.42f, 0.42f)

        // 14 只水母分布：浅潭 4 (z -1.5..-7.5), 深潭 7 (z -8..-15.5), 秘境 3 (z -16.5..-21.5)
        val zRanges = listOf(
            -2.0f..-7.2f to 4,
            -8.0f..-15.5f to 7,
            -16.5f..-21.2f to 3,
        )
        var jIdx = 0
        for ((range, count) in zRanges) {
            repeat(count) { k ->
                val frac = (k + 0.5f) / count
                val z = range.start + (range.endInclusive - range.start) * frac
                val side = if (jIdx % 2 == 0) -1f else 1f
                val x = side * (0.65f + rng.nextFloat() * 1.45f)
                val y = 1.05f + rng.nextFloat() * 1.15f
                val umbrellaScale = 0.45f + rng.nextFloat() * 0.95f // 约 0.08–0.30m 伞径视觉比例

                val mat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                    setBaseColor(Color4(1.0f, 0.94f, 0.99f, 1f))
                    if (jellyTex != null) setBaseColorTexture(jellyTex)
                    setCullingMode(MaterialCullingMode.NONE)
                    setDepthWrite(false)
                    setApplyToneMapping(false)
                    setOpacity(0f)
                }
                val entity = ModelEntity(jellyPlane, mat).apply {
                    setName("Jellyfish_$jIdx")
                    components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(x, y, z))
                        setScaleVector(Vector3(umbrellaScale))
                    }
                    components[LookAtComponent::class.java] = LookAtComponent()
                    components[LookAtComponent::class.java]?.apply {
                        setViewerAsTarget()
                        alignLocalUpToWorldUp = true
                    }
                }
                worldRoot.addChild(entity)
                jellies.add(JellyfishAgent(entity, mat, Vector3(x, y, z), umbrellaScale, rng.nextFloat() * 6.28f))
                jIdx++
            }
        }

        // 3 群银色小鱼 × 12 条
        val fishPlane = MeshResource.createPlane(0.14f, 0.08f)
        val schoolCenters = listOf(
            Vector3(0.4f, 1.35f, -4.8f),
            Vector3(-0.3f, 1.45f, -11.8f),
            Vector3(0.2f, 1.55f, -18.2f),
        )
        schoolCenters.forEachIndexed { sIdx, center ->
            val mat = UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColor(Color4(0.92f, 0.98f, 1.0f, 1f))
                if (fishTex != null) setBaseColorTexture(fishTex)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
                setApplyToneMapping(false)
                setOpacity(0f)
                fishMaterials.add(this)
            }
            val list = mutableListOf<Entity>()
            val offs = mutableListOf<Vector3>()
            repeat(Tuning.FISH_PER_SCHOOL) { fIdx ->
                val off = Vector3(
                    (rng.nextFloat() - 0.5f) * 0.75f,
                    (rng.nextFloat() - 0.5f) * 0.42f,
                    (rng.nextFloat() - 0.5f) * 0.75f,
                )
                val fish = ModelEntity(fishPlane, mat).apply {
                    setName("Fish_${sIdx}_$fIdx")
                }
                worldRoot.addChild(fish)
                list.add(fish)
                offs.add(off)
            }
            schools.add(
                FishSchool(
                    centerHome = center,
                    orbitRadiusX = 1.4f + sIdx * 0.25f,
                    orbitRadiusZ = 1.6f + sIdx * 0.2f,
                    fishEntities = list,
                    offsets = offs,
                    phase = sIdx * 2.1f,
                ),
            )
        }

        // 水母彩蛋荧光环
        ringMat = UnlitMaterial.create(BlendingMode.ADD).apply {
            setBaseColor(Tuning.COLOR_WARM_ORB)
            setDepthWrite(false)
            setApplyToneMapping(false)
            setOpacity(0f)
        }
        ringEntity = ModelEntity(MeshResource.createTorus(0.14f, 0.012f), ringMat).apply {
            enabled = false
        }
        sceneRoot.addChild(ringEntity)
    }

    fun reset() {
        elapsedSec = 0f
        palmStillSec = 0f
        lastStillPalmPos = null
        curiousJelly = null
        ringAlpha = 0f
        ringEntity.enabled = false
        jellies.forEach {
            it.localPos = it.homeLocalPos
            it.state = JellyState.IDLE
            it.fleeTimer = 0f
        }
        schools.forEach {
            it.fleeOffset = Vector3.ZERO
            it.fleeTimer = 0f
        }
    }

    fun tick(
        dt: Float,
        worldFadeAlpha: Float,
        worldOffsetZ: Float,
        floorY: Float,
        sample: SwimSample,
        preCueTurnForward: Boolean,
    ) {
        if (worldFadeAlpha <= 0.01f) return
        elapsedSec += dt

        val handsWorld = listOfNotNull(sample.leftPalm, sample.rightPalm)
        // 把手部坐标转成 worldRoot 局部坐标（worldRoot 位于 (0, floorY, worldOffsetZ)）
        val handsLocal = handsWorld.map { Vector3(it.x, it.y - floorY, it.z - worldOffsetZ) }

        // 1. 掌心朝上静止 3s 水母彩蛋检测
        updatePalmCuriosityEasterEgg(dt, sample, floorY, worldOffsetZ)

        // 2. 更新 14 只水母
        val rng = Random((elapsedSec * 100).toInt())
        for (jelly in jellies) {
            val distToViewerZ = kotlin.math.abs(jelly.localPos.z + worldOffsetZ)
            if (distToViewerZ > Tuning.CREATURE_CULL_DISTANCE && jelly != curiousJelly) {
                jelly.material.setOpacity(worldFadeAlpha * 0.5f)
                continue
            }

            if (jelly == curiousJelly && lastStillPalmPos != null) {
                val palmLocal = Vector3(
                    lastStillPalmPos!!.x,
                    lastStillPalmPos!!.y - floorY + 0.24f,
                    lastStillPalmPos!!.z - worldOffsetZ,
                )
                val orbit = Vector3(
                    cos(elapsedSec * 1.8f) * 0.14f,
                    sin(elapsedSec * 2.2f) * 0.04f,
                    sin(elapsedSec * 1.8f) * 0.14f,
                )
                val target = MathExt.vecAdd(palmLocal, orbit)
                jelly.localPos = Vector3(
                    MathExt.lerp(jelly.localPos.x, target.x, dt * 1.8f),
                    MathExt.lerp(jelly.localPos.y, target.y, dt * 1.8f),
                    MathExt.lerp(jelly.localPos.z, target.z, dt * 1.8f),
                )
            } else {
                // 检查手掌感知球 0.35m
                val threat = handsLocal.firstOrNull { MathExt.vecDistance(it, jelly.localPos) < Tuning.JELLY_SENSE_RADIUS }
                if (threat != null && jelly.state != JellyState.FLEE) {
                    jelly.state = JellyState.FLEE
                    jelly.fleeTimer = Tuning.JELLY_FLEE_DURATION_SEC
                    val rawDir = MathExt.vecSub(jelly.localPos, threat)
                    val jitter = Vector3(
                        (rng.nextFloat() - 0.5f) * 0.35f,
                        0.2f + rng.nextFloat() * 0.25f,
                        (rng.nextFloat() - 0.5f) * 0.35f,
                    )
                    jelly.fleeDir = MathExt.vecNormalizeOr(MathExt.vecAdd(rawDir, jitter), Vector3(0f, 1f, -0.5f))
                }

                when (jelly.state) {
                    JellyState.FLEE -> {
                        jelly.fleeTimer -= dt
                        val speed = Tuning.JELLY_FLEE_SPEED * (0.4f + 0.6f * MathExt.clamp01(jelly.fleeTimer / Tuning.JELLY_FLEE_DURATION_SEC))
                        jelly.localPos = MathExt.vecAdd(jelly.localPos, MathExt.vecScale(jelly.fleeDir, speed * dt))
                        if (jelly.fleeTimer <= 0f) {
                            jelly.state = JellyState.RETURN
                        }
                    }
                    JellyState.RETURN -> {
                        val toHome = MathExt.vecSub(jelly.homeLocalPos, jelly.localPos)
                        if (MathExt.vecLength(toHome) < 0.08f) {
                            jelly.state = JellyState.IDLE
                        } else {
                            val dir = MathExt.vecNormalizeOr(toHome, Vector3.ZERO)
                            jelly.localPos = MathExt.vecAdd(jelly.localPos, MathExt.vecScale(dir, 0.32f * dt))
                        }
                    }
                    JellyState.IDLE, JellyState.CURIOUS -> {
                        val driftZ = if (preCueTurnForward) -0.18f else 0f
                        val bobY = sin(elapsedSec * (2f * PI.toFloat() / 4.0f) + jelly.phaseOffset) * 0.08f
                        val swayX = cos(elapsedSec * 0.6f + jelly.phaseOffset) * 0.06f
                        jelly.localPos = Vector3(
                            jelly.homeLocalPos.x + swayX,
                            jelly.homeLocalPos.y + bobY,
                            jelly.homeLocalPos.z + driftZ,
                        )
                    }
                }
            }

            // 呼吸发光 0.6–1.0（周期 2.2s）+ 伞面柔弹
            val breath = 0.6f + 0.4f * (0.5f + 0.5f * sin(elapsedSec * (2f * PI.toFloat() / 2.2f) + jelly.phaseOffset))
            jelly.material.setOpacity(worldFadeAlpha * breath * 0.92f)
            val pulseScale = jelly.baseScale * (0.94f + 0.10f * breath)
            jelly.entity.components[TransformComponent::class.java]?.apply {
                setPosition(jelly.localPos)
                setScaleVector(Vector3(pulseScale, pulseScale * (1.06f - 0.08f * breath), pulseScale))
            }
        }

        // 3. 更新 3 群银色小鱼
        fishMaterials.forEach { it.setOpacity(worldFadeAlpha * 0.92f) }
        for (school in schools) {
            val worldZDist = kotlin.math.abs(school.centerHome.z + worldOffsetZ)
            if (worldZDist > Tuning.CREATURE_CULL_DISTANCE) continue

            val angle = elapsedSec * (Tuning.FISH_CRUISE_SPEED / school.orbitRadiusX) + school.phase
            val basePos = Vector3(
                school.centerHome.x + cos(angle) * school.orbitRadiusX,
                school.centerHome.y + sin(angle * 0.8f) * 0.18f,
                school.centerHome.z + sin(angle) * school.orbitRadiusZ,
            )
            val currentCenter = MathExt.vecAdd(basePos, school.fleeOffset)

            val threat = handsLocal.firstOrNull { MathExt.vecDistance(it, currentCenter) < Tuning.FISH_SENSE_RADIUS }
            if (threat != null && school.fleeTimer <= 0f) {
                school.fleeTimer = Tuning.FISH_FLEE_DURATION_SEC
                school.fleeDir = MathExt.vecNormalizeOr(MathExt.vecSub(currentCenter, threat), Vector3(1f, 0.2f, -0.5f))
            }

            if (school.fleeTimer > 0f) {
                school.fleeTimer -= dt
                school.fleeOffset = MathExt.vecAdd(school.fleeOffset, MathExt.vecScale(school.fleeDir, 1.15f * dt))
            } else {
                school.fleeOffset = MathExt.vecScale(school.fleeOffset, MathExt.clamp01(1f - dt * 1.8f))
            }

            val tangent = Vector3(-sin(angle) * school.orbitRadiusX, 0f, cos(angle) * school.orbitRadiusZ)
            val yawDeg = (atan2(tangent.x.toDouble(), tangent.z.toDouble()) * 180.0 / PI).toFloat()

            school.fishEntities.forEachIndexed { idx, fish ->
                val off = school.offsets[idx]
                val wiggle = sin(elapsedSec * 7.0f + idx) * 0.025f
                val pos = Vector3(
                    currentCenter.x + off.x + wiggle,
                    currentCenter.y + off.y + sin(elapsedSec * 2.1f + idx) * 0.03f,
                    currentCenter.z + off.z,
                )
                fish.components[TransformComponent::class.java]?.apply {
                    setPosition(pos)
                    eulerAngles = EulerAngles(0f, yawDeg + sin(elapsedSec * 6.5f + idx) * 10f, 0f)
                }
            }
        }

        // 4. 更新荧光环淡出
        if (ringAlpha > 0.01f) {
            ringAlpha = (ringAlpha - dt * 0.35f).coerceAtLeast(0f)
            ringEntity.enabled = ringAlpha > 0.01f
            ringMat.setOpacity(ringAlpha)
            ringEntity.components[TransformComponent::class.java]?.setScaleVector(
                Vector3(1f + (1f - ringAlpha) * 1.2f),
            )
        }
    }

    private fun updatePalmCuriosityEasterEgg(dt: Float, sample: SwimSample, floorY: Float, worldOffsetZ: Float) {
        val candidatePalm = when {
            sample.rightPalm != null && sample.rightPalmUpDot > 0.55f -> sample.rightPalm
            sample.leftPalm != null && sample.leftPalmUpDot > 0.55f -> sample.leftPalm
            else -> null
        }

        if (candidatePalm != null) {
            val prev = lastStillPalmPos
            if (prev == null || MathExt.vecDistance(prev, candidatePalm) < 0.05f) {
                palmStillSec += dt
                lastStillPalmPos = candidatePalm
                if (palmStillSec >= Tuning.JELLY_PALM_STILL_SEC && curiousJelly == null) {
                    val palmLocal = Vector3(candidatePalm.x, candidatePalm.y - floorY, candidatePalm.z - worldOffsetZ)
                    curiousJelly = jellies.minByOrNull { MathExt.vecDistance(it.localPos, palmLocal) }
                    curiousJelly?.state = JellyState.CURIOUS
                    // 留下温暖荧光环
                    ringAlpha = 0.85f
                    ringEntity.enabled = true
                    ringEntity.components[TransformComponent::class.java]?.apply {
                        setPosition(Vector3(candidatePalm.x, candidatePalm.y + 0.06f, candidatePalm.z))
                        eulerAngles = EulerAngles(90f, 0f, 0f)
                    }
                }
            } else {
                palmStillSec = 0f
                lastStillPalmPos = candidatePalm
                releaseCuriousJelly()
            }
        } else {
            palmStillSec = 0f
            lastStillPalmPos = null
            releaseCuriousJelly()
        }
    }

    private fun releaseCuriousJelly() {
        curiousJelly?.let { it.state = JellyState.RETURN }
        curiousJelly = null
    }
}
