package com.yidianmofa.starpool.underwater.v3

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

enum class SceneModeV3(val key: String) {
    LOOKDEV_WATER("lookdev_water"),
    LOOKDEV_SAND_OFF("lookdev_sand_off"),
    LOOKDEV_SAND_ON("lookdev_sand_on"),
    LOOKDEV_SEAGRASS("lookdev_seagrass"),
    LOOKDEV_ROCK("lookdev_rock"),
    LOOKDEV_FISH("lookdev_fish"),
    LOOKDEV_JELLYFISH("lookdev_jellyfish"),
    V3_FULL("v3_full");

    companion object {
        fun fromKey(raw: String?): SceneModeV3 =
            entries.firstOrNull { it.key.equals(raw?.trim(), ignoreCase = true) } ?: V3_FULL
    }
}

object WorldSeedV3 {
    const val SEED = 202613L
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

    const val MODEL_SKY = "asset://models/v3_sky_dome.glb"
    const val MODEL_OCEAN_SURFACE = "asset://models/v3_ocean_surface.glb"
    const val MODEL_SEABED = "asset://models/v3_seabed.glb"
    const val MODEL_ROCKS = "asset://models/v3_rocks.glb"
    const val MODEL_ROCK_SOLO_LEFT = "asset://models/v3_rock_solo_left.glb"
    const val MODEL_ROCK_SOLO_RIGHT = "asset://models/v3_rock_solo_right.glb"
    const val MODEL_GODRAYS = "asset://models/v3_godrays.glb"
    const val MODEL_SEAGRASS_FOREST = "asset://models/v3_seagrass_forest.glb"
    const val MODEL_SEAGRASS_SOLO = "asset://models/v3_seagrass_solo.glb"
    const val MODEL_FISH_HERO = "asset://models/v3_fish_hero.glb"
    const val MODEL_JELLY_HERO = "asset://models/v3_jellyfish_hero.glb"

    const val SEABED_BASE_Y = -1.55f
    const val WATER_SURFACE_Y = 4.35f
}

/**
 * Exact Kotlin mirror of tools/v3/v3_common.py terrain_height_world() & v3_common.glsl uwSampleFlowField().
 */
object TerrainMathV3 {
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
        val dunePrimary = 0.24 * sin(x * 0.48 + z * 0.62 + fbm2D(x * 0.16 + 2.1, z * 0.16 - 1.4, 3) * 2.4)
        val macroFbm = (fbm2D(x * 0.15 + 4.2, z * 0.15 - 2.8, 3) - 0.5) * 0.42
        val dClear = hypot(x * 0.72, (z + 4.6) * 0.85)
        val channel = -0.22 * exp(-(dClear / 4.2).pow(2.0))
        val sideBanks = 0.16 * (1.0 - exp(-(kotlin.math.abs(x) / 3.4).pow(2.0))) * exp(-((z + 3.2) / 5.5).pow(2.0))
        val outerSwell = 0.28 * max(0.0, (r - 13.0) / 14.0).pow(1.35) * (0.65 + 0.35 * sin(atan2(z, x) * 3.0))
        return (WorldSeedV3.SEABED_BASE_Y + dunePrimary + macroFbm + channel + sideBanks + outerSwell).toFloat()
    }
}

object FlowFieldV3 {
    fun sample(pos: Vector3, timeSec: Float): Vector3 {
        val w1 = sin(timeSec * 0.88f + pos.x * 0.52f + pos.z * 0.36f)
        val w2 = cos(timeSec * 0.62f - pos.x * 0.30f + pos.z * 0.58f)
        val turb = (TerrainMathV3.noise2D(pos.x * 0.32 + timeSec * 0.20, pos.z * 0.32 + timeSec * 0.11) - 0.5).toFloat()
        val fx = 0.34f + 0.58f * w1 + 0.32f * turb
        val fz = 0.14f + 0.42f * w2 - 0.24f * turb
        val fy = 0.05f * sin(timeSec * 1.05f + pos.x * 0.65f)
        return Vector3(fx, fy, fz)
    }
}

fun applyMaterialTreeV3(entity: Entity, material: Material) {
    entity.components.get<ModelComponent>()?.let { mc ->
        mc.materials[0] = material
    }
    for (child in entity.getChildren()) {
        applyMaterialTreeV3(child, material)
    }
}
