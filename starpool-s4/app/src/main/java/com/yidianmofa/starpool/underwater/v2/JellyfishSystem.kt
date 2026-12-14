package com.yidianmofa.starpool.underwater.v2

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
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

data class JellyfishInstance(
    val entity: Entity,
    val basePos: Vector3,
    val scale: Float,
    val phase: Float,
    var curPos: Vector3,
)

/**
 * Section 09: Multi-layer Wet-Gel Jellyfish with pulsed jet propulsion + FlowField drift.
 * Bell contraction and trailing tentacle inertia run on GPU in Mat_JellyProcedural.
 */
class JellyfishSystem {
    val jellies = mutableListOf<JellyfishInstance>()

    // 4-jellyfish spatial hierarchy matching reference image depth rhythm (hero foreground-left + 3 depth layers)
    private val specs = listOf(
        // (basePos, scale, phase)
        Triple(Vector3(-1.35f, 1.34f, -3.55f), 1.06f, 0.0f),   // Hero translucent moon jellyfish floating in left god rays!
        Triple(Vector3(-0.18f, 1.65f, -6.45f), 0.72f, 1.85f),  // Center-mid companion
        Triple(Vector3(1.58f,  1.35f, -6.10f), 0.78f, 3.40f),  // Right-mid companion behind fish school
        Triple(Vector3(-0.92f, 1.02f, -8.40f), 0.56f, 4.95f),  // Far small depth jellyfish
    )

    suspend fun spawnAll(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
    ) {
        jellies.clear()
        for ((pos, scale, phase) in specs) {
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeed.MAT_JELLY).apply {
                setBlendingMode(BlendingMode.TRANSPARENT)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("phase", phase)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load("asset://models/v2_jellyfish_v2.glb") }
            applyMaterialTree(entity, mat)
            entity.components.get<TransformComponent>()?.apply {
                setPosition(pos)
                setScaleVector(Vector3(scale, scale, scale))
            }
            addEntity(entity)
            jellies.add(JellyfishInstance(entity, pos, scale, phase, pos))
        }
    }

    fun update(timeSec: Float) {
        for (j in jellies) {
            // Synced with GPU bell contraction cycle (time * 1.75 + phase):
            // Each contraction produces a gentle upward-forward jet impulse followed by slow glide!
            val cycle = timeSec * 1.75f + j.phase
            val thrustBob = 0.075f * sin(cycle - 0.65f) + 0.025f * max(0f, sin(cycle))
            val slowDriftY = 0.14f * sin(timeSec * 0.36f + j.phase)
            val flow = FlowField.sample(j.basePos, timeSec * 0.65f)
            val x = j.basePos.x + flow.x * 0.22f + 0.09f * cos(timeSec * 0.28f + j.phase)
            val y = j.basePos.y + slowDriftY + thrustBob
            val z = j.basePos.z + flow.z * 0.18f

            // Gentle organic bell tilt into current (NO uniform scaling!)
            val tiltX = 6.5f + 4.5f * sin(timeSec * 0.42f + j.phase)
            val tiltZ = -11.0f + 5.0f * cos(timeSec * 0.38f + j.phase)
            val yaw = 12.0f * sin(timeSec * 0.22f + j.phase)

            j.curPos = Vector3(x, y, z)
            j.entity.components.get<TransformComponent>()?.apply {
                setPosition(j.curPos)
                setQuaternion(EulerAngles(tiltX, yaw, tiltZ).toQuat())
            }
        }
    }
}
