package com.yidianmofa.starpool.underwater.v2

import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

enum class StageMode(val key: String) {
    STAGE1_ENV("stage1"),
    STAGE2_ASSETS("stage2"),
    STAGE3_ANIM("stage3"),
    STAGE4_FULL("stage4");

    companion object {
        @Volatile
        var current: StageMode = STAGE1_ENV

        fun fromKey(raw: String?): StageMode =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: current
    }
}

object WorldSeed {
    const val SEED = 202612L
    const val BUNDLE_URI = "asset://underwater-v2.bundle"
    const val MAIN_SCENE_KEY = "Scenes/Main"

    const val MAT_SKY = "Scenes/V2Materials/Root/Mat_UnderwaterSky"
    const val MAT_OCEAN_SURFACE = "Scenes/V2Materials/Root/Mat_OceanSurface"
    const val MAT_SEABED_SAND = "Scenes/V2Materials/Root/Mat_SeabedSand"
    const val MAT_OCEAN_ROCK = "Scenes/V2Materials/Root/Mat_OceanRock"
    const val MAT_GOD_RAYS = "Scenes/V2Materials/Root/Mat_GodRays"
    const val MAT_SEAGRASS = "Scenes/V2Materials/Root/Mat_Seagrass"
    const val MAT_FISH = "Scenes/V2Materials/Root/Mat_FishProcedural"
    const val MAT_JELLY = "Scenes/V2Materials/Root/Mat_JellyProcedural"

    const val SEABED_BASE_Y = -1.55f
    const val WATER_SURFACE_Y = 4.35f
}

/**
 * Deterministic Kotlin mirror of terrain_height_world() & uwSampleFlowField()
 * so Boids fish, jellyfish drift, bubbles, and procedural placements match GLSL/Blender exactly.
 */
object TerrainMath {
    private fun fract(v: Double): Double = v - floor(v)

    private fun hash12(x: Double, y: Double): Double {
        var p3x = fract(x * 0.1031)
        var p3y = fract(y * 0.1031)
        var p3z = fract(x * 0.1031)
        val d = p3x * (p3y + 33.33) + p3y * (p3z + 33.33) + p3z * (p3x + 33.33)
        p3x += d; p3y += d; p3z += d
        return fract((p3x + p3y) * p3z)
    }

    fun noise2D(x: Double, y: Double): Double {
        val ix = floor(x)
        val iy = floor(y)
        val fx = x - ix
        val fy = y - iy
        val ux = fx * fx * (3.0 - 2.0 * fx)
        val uy = fy * fy * (3.0 - 2.0 * fy)
        val a = hash12(ix, iy)
        val b = hash12(ix + 1.0, iy)
        val c = hash12(ix, iy + 1.0)
        val d = hash12(ix + 1.0, iy + 1.0)
        return (a * (1.0 - ux) + b * ux) * (1.0 - uy) + (c * (1.0 - ux) + d * ux) * uy
    }

    fun fbm2D(x0: Double, y0: Double, octaves: Int = 3): Double {
        var x = x0
        var y = y0
        var v = 0.0
        var amp = 0.5
        repeat(octaves) {
            v += amp * noise2D(x, y)
            val nx = 0.80 * x + 0.60 * y
            val ny = -0.60 * x + 0.80 * y
            x = nx * 2.03 + 17.1
            y = ny * 2.03 + 31.7
            amp *= 0.5
        }
        return v
    }

    fun heightAt(wx: Float, wz: Float): Float {
        val x = wx.toDouble()
        val z = wz.toDouble()
        val r = hypot(x, z)
        val macro = (fbm2D(x * 0.14 + 4.2, z * 0.14 - 2.8, 3) - 0.5) * 0.52
        val dClear = hypot(x * 0.8, z + 4.5)
        val valley = -0.18 * exp(-(dClear / 4.8).pow(2.0))
        val outerSwell = 0.35 * max(0.0, (r - 12.0) / 22.0).pow(1.3) * (0.6 + 0.4 * sin(atan2(z, x) * 3.0))
        return (WorldSeed.SEABED_BASE_Y + macro + valley + outerSwell).toFloat()
    }
}

object FlowField {
    fun sample(pos: Vector3, timeSec: Float): Vector3 {
        val w1 = sin(timeSec * 0.95f + pos.x * 0.55f + pos.z * 0.38f)
        val w2 = cos(timeSec * 0.68f - pos.x * 0.32f + pos.z * 0.62f)
        val turb = (TerrainMath.noise2D(pos.x * 0.35 + timeSec * 0.22, pos.z * 0.35 + timeSec * 0.12) - 0.5).toFloat()
        val fx = 0.28f + 0.55f * w1 + 0.35f * turb
        val fz = 0.12f + 0.42f * w2 - 0.25f * turb
        val fy = 0.06f * sin(timeSec * 1.1f + pos.x * 0.7f)
        return Vector3(fx, fy, fz)
    }
}

fun applyMaterialTree(entity: Entity, material: Material) {
    entity.components.get<ModelComponent>()?.let { mc ->
        mc.materials[0] = material
    }
    for (child in entity.getChildren()) {
        applyMaterialTree(child, material)
    }
}
