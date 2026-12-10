package com.yidianmofa.starpool.config

import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Quat
import com.pico.spatial.core.math.Vector3
import kotlin.math.sqrt

object MathExt {
    fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * clamp01(t)

    fun smoothstep(t: Float): Float {
        val c = clamp01(t)
        return c * c * (3f - 2f * c)
    }

    fun lerpColor(a: Color4, b: Color4, t: Float, alphaOverride: Float? = null): Color4 {
        val k = clamp01(t)
        return Color4(
            a.red + (b.red - a.red) * k,
            a.green + (b.green - a.green) * k,
            a.blue + (b.blue - a.blue) * k,
            alphaOverride ?: (a.alpha + (b.alpha - a.alpha) * k),
        )
    }

    fun vecAdd(a: Vector3, b: Vector3): Vector3 = Vector3(a.x + b.x, a.y + b.y, a.z + b.z)

    fun vecSub(a: Vector3, b: Vector3): Vector3 = Vector3(a.x - b.x, a.y - b.y, a.z - b.z)

    fun vecScale(v: Vector3, s: Float): Vector3 = Vector3(v.x * s, v.y * s, v.z * s)

    fun vecLength(v: Vector3): Float = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

    fun vecDistance(a: Vector3, b: Vector3): Float = vecLength(vecSub(a, b))

    fun vecDot(a: Vector3, b: Vector3): Float = a.x * b.x + a.y * b.y + a.z * b.z

    fun vecCross(a: Vector3, b: Vector3): Vector3 = Vector3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x,
    )

    fun vecNormalizeOr(v: Vector3, fallback: Vector3): Vector3 {
        val len = vecLength(v)
        return if (len > 1e-5f) Vector3(v.x / len, v.y / len, v.z / len) else fallback
    }

    /** 标准四元数旋转向量: v' = v + 2 * cross(q.xyz, cross(q.xyz, v) + q.w * v) */
    fun rotateByQuat(q: Quat, v: Vector3): Vector3 {
        val qv = Vector3(q.x, q.y, q.z)
        val t = vecScale(vecCross(qv, v), 2f)
        val crossQT = vecCross(qv, t)
        return Vector3(
            v.x + q.w * t.x + crossQT.x,
            v.y + q.w * t.y + crossQT.y,
            v.z + q.w * t.z + crossQT.z,
        )
    }
}
