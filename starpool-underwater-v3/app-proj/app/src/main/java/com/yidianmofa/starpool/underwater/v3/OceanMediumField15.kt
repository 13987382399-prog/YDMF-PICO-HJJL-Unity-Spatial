package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

private fun smoothstepF(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Module 1 Foundation: Unified Water Medium & Bathymetry Field (`OceanMediumField15`).
 * Single shared physical reference so currents, surge waves, jellyfish drift, bubbles,
 * and autonomous fish boids move inside the same body of water.
 */
internal object OceanMediumField15 {
    data class Vec3(val x: Float, val y: Float, val z: Float)

    /**
     * Ambient ocean current + wave-coupled surge + subtle cross-eddy at (x, y, z, t).
     * Units: m/s gentle drift influence vector.
     */
    fun currentAt(x: Float, y: Float, z: Float, t: Float): Vec3 {
        val depthAtten = (1.12f - 0.14f * (3.6f - y).coerceIn(0f, 3.0f)).coerceIn(0.45f, 1.15f)
        val surge = sin(t * 0.78f + x * 0.35f + z * 0.28f)
        val eddy = cos(t * 0.23f + z * 0.22f - x * 0.18f)
        val lift = sin(t * 0.41f + x * 0.42f + y * 0.65f)
        return Vec3(
            x = (0.11f + 0.14f * surge + 0.05f * eddy) * depthAtten,
            y = (0.03f * lift) * depthAtten,
            z = (-0.06f + 0.10f * cos(t * 0.62f + z * 0.31f) - 0.05f * eddy) * depthAtten,
        )
    }

    /**
     * Smooth analytic reef elevation ceiling (in metres) approximating Sea03's basalt shelf
     * and drop-off wall so boids flow over rock ridges without clipping into terrain.
     */
    fun reefClearanceY(x: Float, z: Float): Float {
        // High left basalt wall rising for x < -1.1
        val leftWall = 2.85f * smoothstepF(-0.9f, -2.35f, x) * smoothstepF(-8.5f, -2.0f, z)
        // Stepped sunlit mid-shelf reef plateau around x in [-1.5..+0.9], z in [-7.6..-2.8]
        val onShelfX = 1f - smoothstepF(0.25f, 1.55f, x)
        val onShelfZ = smoothstepF(-8.2f, -6.5f, z) * (1f - smoothstepF(-2.0f, 1.5f, z))
        val shelf = 1.65f * onShelfX * onShelfZ + 0.35f * (1f - smoothstepF(-5.5f, -2.5f, z)) * onShelfX
        return maxOf(-0.5f, leftWall, shelf)
    }
}
