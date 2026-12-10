package com.yidianmofa.starpool.scene

import android.content.Context
import android.util.Log
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.GaussianSplattingComponent
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.ModelFormat
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.GaussianSplattingResource
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.state.ExperienceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

private const val TAG = "STARP_3DGS"

/**
 * 原生 PICO Spatial SDK 3D Gaussian Splatting 世界管理器：
 * - 基于 Apple SHARP 从 Gloria 平面水彩原画重建的 4 幕真 3DGS (.ply, RUB 坐标系, 11.5万-13万高斯点/幕)
 * - 使用 PICO 官方 Entity.load(afd, ModelFormat.PLY) mmap 零堆拷贝异步加载（~110ms/幕）
 * - 自动对齐用户初始位置与朝向 (anchorOrigin + anchorYaw)，无论朝向房间哪一侧，3DGS 都稳稳立于正前方
 * - 同一时刻仅驻留 1 份活跃 3DGS 实体，切幕时释放旧显存资源
 */
class GaussianSplatWorld(
    private val appContext: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var spatialContent: SpatialViewContent? = null
    private var activeSplatEntity: Entity? = null

    private val availableAssets: Set<String>
    private var requestedAsset: String? = null
    private var loadedAsset: String? = null
    private var loadJob: Job? = null

    var is3dgsEnabled: Boolean = true
        private set
    var isCurrentSplatReady: Boolean = false
        private set

    private var elapsedSec = 0f
    private var smoothedScale = 1f
    private var smoothedZPush = 0f
    private var anchorOrigin: Vector3? = null
    private var anchorForward: Vector3 = Vector3(0f, 0f, -1f)
    private var anchorYawDeg: Float = 0f

    init {
        availableAssets = runCatching {
            appContext.assets.list("splats")?.toSet() ?: emptySet()
        }.getOrDefault(emptySet())
        Log.i(TAG, "Available 3DGS PLY assets: $availableAssets")
    }

    fun attachToContent(content: SpatialViewContent) {
        spatialContent = content
        activeSplatEntity?.let { ent ->
            if (ent.valid) content.addEntity(ent)
        }
    }

    val hasAny3dgsAssets: Boolean
        get() = availableAssets.isNotEmpty()

    fun isUnderwater3dgsActive(): Boolean =
        is3dgsEnabled && isCurrentSplatReady && loadedAsset in setOf(
            "act2_shallow.ply",
            "act2_deep.ply",
            "act3_sanctuary.ply",
        )

    fun isShore3dgsActive(): Boolean =
        is3dgsEnabled && isCurrentSplatReady && loadedAsset == "act1_shore_unified.ply"

    fun isSanctuary3dgsActive(): Boolean =
        is3dgsEnabled && isCurrentSplatReady && loadedAsset == "act3_sanctuary.ply"

    fun toggle3dgsMode(): Boolean {
        is3dgsEnabled = !is3dgsEnabled
        activeSplatEntity?.enabled = is3dgsEnabled
        Log.i(TAG, "3DGS mode toggled -> $is3dgsEnabled")
        return is3dgsEnabled
    }

    fun captureAnchor(hmdPos: Vector3, hmdForward: Vector3) {
        anchorOrigin = hmdPos
        val fwd = MathExt.vecNormalizeOr(Vector3(hmdForward.x, 0f, hmdForward.z), Vector3(0f, 0f, -1f))
        anchorForward = fwd
        // 本地前向为 -Z，计算绕 Y 轴偏航角使 -Z 对齐 fwd
        val yawRad = atan2(-fwd.x, -fwd.z)
        anchorYawDeg = Math.toDegrees(yawRad.toDouble()).toFloat()
    }

    private fun selectAssetForState(state: ExperienceState, courseProgress: Float): String? = when (state) {
        ExperienceState.BOOT, ExperienceState.SCANNING,
        ExperienceState.HAND_CALIBRATION, ExperienceState.SHORE -> {
            if ("act1_shore_unified.ply" in availableAssets) "act1_shore_unified.ply" else null
        }
        ExperienceState.DIVING, ExperienceState.FLOATING -> {
            if ("act2_shallow.ply" in availableAssets) "act2_shallow.ply" else null
        }
        ExperienceState.GUIDED -> {
            if (courseProgress < 0.48f) {
                if ("act2_shallow.ply" in availableAssets) "act2_shallow.ply" else null
            } else {
                if ("act2_deep.ply" in availableAssets) "act2_deep.ply" else null
            }
        }
        ExperienceState.ARRIVAL, ExperienceState.EMBRACING, ExperienceState.BLOOM -> {
            if ("act3_sanctuary.ply" in availableAssets) "act3_sanctuary.ply" else null
        }
        ExperienceState.RETURNING, ExperienceState.ENDED -> null
    }

    private fun destroyEntity(ent: Entity?) {
        if (ent == null) return
        runCatching {
            ent.components[GaussianSplattingComponent::class.java]?.gaussianSplattingResource?.close()
            ent.destroy(true)
        }
    }

    private fun requestLoadAsset(fileName: String) {
        if (requestedAsset == fileName) return
        requestedAsset = fileName
        loadJob?.cancel()
        val assetPath = "splats/$fileName"
        val format = if (fileName.endsWith(".ply", ignoreCase = true)) ModelFormat.PLY else ModelFormat.SPZ
        Log.i(TAG, "Loading 3DGS async ($format): $assetPath")

        loadJob = scope.launch {
            val loadedPair = withContext(Dispatchers.IO) {
                val viaAfd = runCatching {
                    appContext.assets.openFd(assetPath).use { afd ->
                        Entity.load(afd, format)
                    }
                }.onFailure {
                    Log.w(TAG, "Entity.load(afd, $format) failed for $assetPath: ${it.message}")
                }.getOrNull()

                if (viaAfd != null) {
                    viaAfd to null
                } else {
                    val res = runCatching {
                        GaussianSplattingResource(assetPath, LoadType.FROM_ASSETS)
                    }.onFailure {
                        Log.e(TAG, "GaussianSplattingResource failed for $assetPath: ${it.message}", it)
                    }.getOrNull()
                    null to res
                }
            }

            if (requestedAsset != fileName) {
                loadedPair.first?.destroy(true)
                loadedPair.second?.close()
                return@launch
            }

            val newEntity: Entity? = when {
                loadedPair.first != null -> loadedPair.first
                loadedPair.second != null -> {
                    val gsComp = GaussianSplattingComponent().apply {
                        gaussianSplattingResource = loadedPair.second
                        enablePerformanceMode = true
                    }
                    Entity().apply {
                        setName("Splat_$fileName")
                        components[GaussianSplattingComponent::class.java] = gsComp
                    }
                }
                else -> null
            }
            if (newEntity == null) return@launch

            val prev = activeSplatEntity
            activeSplatEntity = newEntity
            spatialContent?.addEntity(newEntity)
            newEntity.enabled = true
            destroyEntity(prev)

            loadedAsset = fileName
            isCurrentSplatReady = true
            Log.i(TAG, "3DGS ready & mounted: $assetPath (valid=${newEntity.valid})")
        }
    }

    fun tick(
        dt: Float,
        state: ExperienceState,
        courseProgress: Float,
        shoreFadeAlpha: Float,
        worldFadeAlpha: Float,
        healingStageIndex: Int,
        bloomIntensity: Float,
        hmdPos: Vector3,
        hmdForward: Vector3,
    ) {
        elapsedSec += dt
        if (anchorOrigin == null) {
            captureAnchor(hmdPos, hmdForward)
        }
        val origin = anchorOrigin ?: hmdPos

        val ent = activeSplatEntity
        if (!is3dgsEnabled || !hasAny3dgsAssets) {
            ent?.enabled = false
            return
        }

        val desired = selectAssetForState(state, courseProgress)
        if (desired != null) {
            requestLoadAsset(desired)
        }

        val shouldShow = when (state) {
            ExperienceState.SHORE, ExperienceState.HAND_CALIBRATION -> shoreFadeAlpha > 0.25f && isShore3dgsActive()
            ExperienceState.DIVING -> worldFadeAlpha > 0.35f && isUnderwater3dgsActive()
            ExperienceState.FLOATING, ExperienceState.GUIDED -> worldFadeAlpha > 0.15f && isUnderwater3dgsActive()
            ExperienceState.ARRIVAL, ExperienceState.EMBRACING -> worldFadeAlpha > 0.15f && isSanctuary3dgsActive()
            ExperienceState.BLOOM -> bloomIntensity < 0.85f && isSanctuary3dgsActive()
            else -> false
        }
        if (ent == null || !ent.valid) return
        ent.enabled = shouldShow
        if (!shouldShow) return

        val breath = sin(elapsedSec * (2f * PI.toFloat() / 4.2f))
        val swaySide = sin(elapsedSec * 0.45f) * 0.03f

        // (yOffset, zPushTowardViewer, scale, extraYawDeg) — 严格对齐 SHARP 原始光学平视中心 yOff ≈ 0，杜绝俯仰透视畸变
        val (yOff, zPush, targetScale, extraYaw) = when (loadedAsset) {
            "act1_shore_unified.ply" -> {
                // 一体化山洞与碧蓝星潭 3DGS：光学中心平视对齐，石拱、垂藤白花、粉绣球与清澈水潭锐利浑然一体
                Quad(0.02f + breath * 0.008f, 0.12f, 1.42f, 0f)
            }
            "act2_shallow.ply" -> {
                // 浅潭水彩 3DGS：完整水母伞盖与金色焦散沙底平视铺满视野，划水时立体滑近
                val localT = (courseProgress / 0.48f).coerceIn(0f, 1f)
                Quad(0.04f + breath * 0.018f, 0.16f + localT * 0.55f, 1.48f, sin(elapsedSec * 0.25f) * 1.0f)
            }
            "act2_deep.ply" -> {
                // 深水溯游 3DGS：深蓝立体石阶峡谷与银鱼群平视铺满视野，随划水推进
                val localT = ((courseProgress - 0.48f) / 0.52f).coerceIn(0f, 1f)
                Quad(0.04f + breath * 0.018f, 0.14f + localT * 0.65f, 1.46f, sin(elapsedSec * 0.22f) * 0.9f)
            }
            "act3_sanctuary.ply" -> {
                // 秘境相拥 3DGS：光之人形居中亭立，垂藤石顶与暖金沙底平视完整入画
                val hugAdvance = if (state == ExperienceState.EMBRACING) 0.18f + healingStageIndex * 0.06f else 0.10f
                val s = 1.48f + hugAdvance * 0.06f + bloomIntensity * 0.12f + breath * 0.010f
                Quad(0.02f + breath * 0.012f, hugAdvance, s, 0f)
            }
            else -> Quad(0f, 0f, 1f, 0f)
        }

        smoothedScale = MathExt.lerp(smoothedScale, targetScale, dt * 4.0f)
        smoothedZPush = MathExt.lerp(smoothedZPush, zPush, dt * 3.5f)

        // 沿初始朝向的右向量与前向量定位（使 zPush>0 把远景拉近用户）
        val yawRad = Math.toRadians(anchorYawDeg.toDouble()).toFloat()
        val rightX = cos(yawRad)
        val rightZ = -sin(yawRad)
        val worldPos = Vector3(
            origin.x - anchorForward.x * smoothedZPush + rightX * swaySide,
            origin.y + yOff,
            origin.z - anchorForward.z * smoothedZPush + rightZ * swaySide,
        )

        ent.components[TransformComponent::class.java]?.apply {
            setPosition(worldPos)
            setScaleVector(Vector3(smoothedScale))
            eulerAngles = EulerAngles(0f, anchorYawDeg + extraYaw, 0f)
        }
    }

    fun reset(hmdPos: Vector3? = null, hmdForward: Vector3? = null) {
        elapsedSec = 0f
        smoothedScale = 1f
        smoothedZPush = 0f
        if (hmdPos != null && hmdForward != null) {
            captureAnchor(hmdPos, hmdForward)
        }
    }

    fun release() {
        loadJob?.cancel()
        scope.cancel()
        destroyEntity(activeSplatEntity)
        activeSplatEntity = null
    }

    private data class Quad(val yOff: Float, val zPush: Float, val scale: Float, val extraYaw: Float)
}
