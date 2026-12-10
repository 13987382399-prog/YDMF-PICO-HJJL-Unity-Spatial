package com.yidianmofa.starpool.perception

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.ModelEntity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PolygonFillMode
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.lifecycle.Cancellable
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.sense.base.AnchorUpdate
import com.pico.spatial.sense.base.SemanticLabelType
import com.pico.spatial.sense.plane.PlaneAnchor
import com.pico.spatial.sense.plane.PlaneTrackingManager
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.state.RoomProfile
import com.yidianmofa.starpool.state.ScanMode
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.min

private const val TAG = "STARP_SCAN"

/**
 * 房间扫描模块：
 * - REAL: ≥1 地面 + ≥2 墙面，取真实地面高度与安全活动半径
 * - PARTIAL: 仅地面，墙体用 3.5m 假想舱
 * - FALLBACK: 权限被拒/无数据/Emulator 兜底
 * 扫描期间用淡荧光线框网格将技术扫描剧情化为“星潭在房间中显形”。
 */
class RoomScan(
    private val sceneRoot: Entity,
    private val onProfileUpdated: (RoomProfile) -> Unit,
    private val onScanRatioUpdated: (Float) -> Unit,
) {
    private val scanRoot = Entity().apply { setName("ScanWireframeRoot") }
    private val wireEntities = LinkedHashMap<UUID, Entity>()
    private val wireMaterials = LinkedHashMap<UUID, UnlitMaterial>()
    private val detectedFloors = LinkedHashMap<UUID, Float>()
    private val detectedWalls = LinkedHashMap<UUID, Float>()

    private var subscription: Cancellable? = null
    private var started = false

    @Volatile
    var hasRealPlanes: Boolean = false
        private set

    var currentProfile: RoomProfile = RoomProfile()
        private set

    fun attachToScene() {
        sceneRoot.addChild(scanRoot)
    }

    fun start(spatialPermissionGranted: Boolean) {
        if (started) return
        if (!spatialPermissionGranted) {
            Log.i(TAG, "SPATIAL_DATA not granted, running FALLBACK mode")
            currentProfile = RoomProfile(mode = ScanMode.FALLBACK)
            onProfileUpdated(currentProfile)
            return
        }
        started = true
        runCatching {
            subscription = PlaneTrackingManager.subscribeAnchorUpdate { update ->
                handleAnchorUpdate(update)
            }
            PlaneTrackingManager.start()
            Log.i(TAG, "PlaneTrackingManager started")
        }.onFailure { err ->
            Log.w(TAG, "PlaneTrackingManager unavailable (Emulator/device?), using FALLBACK: ${err.message}")
            currentProfile = RoomProfile(mode = ScanMode.FALLBACK)
            onProfileUpdated(currentProfile)
        }
    }

    private fun handleAnchorUpdate(update: AnchorUpdate<PlaneAnchor>) {
        val anchor = update.anchor
        val uuid = anchor.anchorUUID

        when (update.event) {
            AnchorUpdate.Event.ADDED, AnchorUpdate.Event.LOADED -> {
                hasRealPlanes = true
                recordSemantic(anchor)
                runCatching {
                    val mesh = MeshResource.loadFromPlaneAnchor(uuid)
                    val mat = UnlitMaterial.create(BlendingMode.FADE).apply {
                        setBaseColor(Tuning.COLOR_SCAN_WIRE)
                        setPolygonFillMode(PolygonFillMode.LINE)
                        setDepthWrite(false)
                        setOpacity(0.55f)
                    }
                    val entity = ModelEntity(mesh, mat)
                    applyAnchorTransform(entity, anchor)
                    scanRoot.addChild(entity)
                    wireEntities[uuid] = entity
                    wireMaterials[uuid] = mat
                }
                recomputeProfile()
            }

            AnchorUpdate.Event.UPDATED -> {
                recordSemantic(anchor)
                wireEntities[uuid]?.let { entity ->
                    runCatching {
                        val mesh = MeshResource.loadFromPlaneAnchor(uuid)
                        entity.components[ModelComponent::class.java]?.mesh = mesh
                        applyAnchorTransform(entity, anchor)
                    }
                }
                recomputeProfile()
            }

            AnchorUpdate.Event.REMOVED -> {
                detectedFloors.remove(uuid)
                detectedWalls.remove(uuid)
                wireEntities.remove(uuid)?.destroy()
                wireMaterials.remove(uuid)
                recomputeProfile()
            }

            else -> Unit
        }
    }

    private fun applyAnchorTransform(entity: Entity, anchor: PlaneAnchor) {
        val pos = sceneRoot.convertPositionFrom(anchor.transform.position, null)
        val rot = sceneRoot.convertRotationFrom(anchor.transform.rotation.toQuat(), null)
        entity.components[TransformComponent::class.java]?.apply {
            setPosition(pos)
            setQuaternion(rot)
        }
    }

    private fun recordSemantic(anchor: PlaneAnchor) {
        val pos = sceneRoot.convertPositionFrom(anchor.transform.position, null)
        when (anchor.semantics) {
            SemanticLabelType.FLOOR -> detectedFloors[anchor.anchorUUID] = pos.y
            SemanticLabelType.WALL -> {
                val dist = hypot(pos.x.toDouble(), pos.z.toDouble()).toFloat()
                if (dist > 0.6f) {
                    detectedWalls[anchor.anchorUUID] = dist
                }
            }
            else -> Unit
        }
    }

    private fun recomputeProfile() {
        val floorY = detectedFloors.values.minOrNull() ?: Tuning.FALLBACK_FLOOR_Y
        val minWallDist = detectedWalls.values.minOrNull()
        val mode = when {
            detectedFloors.isNotEmpty() && detectedWalls.size >= 2 -> ScanMode.REAL
            detectedFloors.isNotEmpty() -> ScanMode.PARTIAL
            else -> ScanMode.FALLBACK
        }
        val radius = when (mode) {
            ScanMode.REAL -> min(minWallDist ?: Tuning.DEFAULT_RADIUS, Tuning.MAX_ROOM_RADIUS).coerceAtLeast(1.8f)
            ScanMode.PARTIAL, ScanMode.FALLBACK -> Tuning.DEFAULT_RADIUS
        }
        currentProfile = RoomProfile(
            floorY = floorY,
            radius = radius,
            swimDepth = Tuning.SWIM_DEPTH,
            mode = mode,
        )
        onProfileUpdated(currentProfile)

        // 归一化扫描进度：地面占 0.45，每面墙占 0.22（2面墙 + 地面即达到 0.89 >= 0.85）
        val ratio = (if (detectedFloors.isNotEmpty()) 0.45f else 0f) +
            min(detectedWalls.size, 3) * 0.22f
        onScanRatioUpdated(MathExt.clamp01(ratio))
    }

    /** 扫描结束后渐隐并隐藏线框 */
    fun setWireframeVisibility(alpha: Float) {
        val clamped = MathExt.clamp01(alpha)
        val visible = clamped > 0.01f
        scanRoot.enabled = visible
        if (visible) {
            wireMaterials.values.forEach { it.setOpacity(clamped * 0.55f) }
        }
    }

    fun stop() {
        subscription?.cancel()
        subscription = null
        if (started) {
            runCatching { PlaneTrackingManager.stop() }
            started = false
        }
        wireEntities.values.forEach { it.destroy() }
        wireEntities.clear()
        wireMaterials.clear()
    }
}
