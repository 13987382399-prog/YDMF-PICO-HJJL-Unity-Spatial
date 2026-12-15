package com.yidianmofa.starpool.underwater.v3
import kotlin.math.*

/** Metres relative to the unshifted environment. Holds the clownfish pair orbiting the anemone shelter. */
internal class Drift09 {
    class Fish(val i: Int, val cx: Float, val cy: Float, val cz: Float, val scale: Float) {
        val pair = true
        val seed = (1.801f + 2.39996f * i) % 6.283185f
        var x = cx; var y = cy; var z = cz; var prevX = cx; var prevY = cy; var prevZ = cz
        var bank = 0f; var yaw = if (i == 0) 0f else 3.141593f; var pitch = 0f
        var beat = seed; var effort = 4f + 0.42f * i; var bend = 0f
        var near = 0f; var age = 0f
    }

    val school = arrayOf(
        Fish(0, -1.296f, 2.166f, -3.900f, 0.190f),
        Fish(1, -1.243f, 1.942f, -3.514f, 0.157f),
    )
    private var time = 0f

    init {
        for (f in school) position(f, 0f, 0f, 0f)
    }

    fun update(dt: Float, side: Float, depth: Float) {
        if (!dt.isFinite() || !side.isFinite() || !depth.isFinite() || dt <= 0f) return
        val elapsed = min(dt, 0.137f)
        val count = ceil(elapsed * 60f).toInt()
        val h = elapsed / count
        repeat(count) {
            time += h
            for (f in school) {
                f.prevX = f.x; f.prevY = f.y; f.prevZ = f.z
                position(f, h, -side.coerceIn(-0.6f, 0.6f), depth.coerceIn(-1.8f, 4.2f))
            }
            for (f in school) orient(f, h)
        }
    }

    private fun smooth(t: Float): Float {
        val u = t.coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    private fun position(f: Fish, h: Float, eyeX: Float, d: Float) {
        val q = f.seed; val t = time; val id = f.i
        val lead = id == 0
        val xGap = eyeX - f.cx; val zGap = d + f.cz
        val alert = smooth((2.55f - sqrt(xGap * xGap + zGap * zGap)) / 1.31f)
        val rate = if (alert > f.near) (if (lead) 4.25f else 5.91f) else 1.21f
        f.near += (alert - f.near) * h * rate
        f.age += h * (1f + 0.62f * f.near)
        val a = if (lead) 0.76f * f.age + 0.23f * sin(1.89f * t) + 0.146f * sin(2.36f * t + 0.13f)
        else 2.88f + 1.103f * f.age + 0.185f * sin(1.66f * t + 0.47f)
        f.x = f.cx + (if (lead) 0.224f else 0.161f) * sin(a) - (if (lead) 0.174f else 0.154f) * f.near
        f.z = f.cz + (if (lead) 0.147f else 0.053f) * cos(a) + 0.008f * sin(2.61f * t + q)
        f.y = f.cy + (if (lead) 0.038f else 0.026f) * sin(a * 1.88f + q) + 0.013f * sin(0.92f * t + q) + 0.008f * f.near
        if (h <= 0f) {
            f.yaw = if (id == 0) 0f else 3.141593f
        }
    }

    private fun orient(f: Fish, h: Float) {
        val xx = f.prevX; val yy = f.prevY; val zz = f.prevZ
        val q = f.seed; val t = time
        val vx = (f.x - xx) / h; val vz = (f.z - zz) / h; val vy = (f.y - yy) / h
        val speed = sqrt(vx * vx + vz * vz)
        val angle = atan2(-vz, vx)
        val delta = atan2(sin(angle - f.yaw), cos(angle - f.yaw))
        val turn = if (speed > 0.021f) (delta * 10.2f).coerceIn(-5.45f, 5.45f) else 0f
        f.yaw += turn * h
        f.bend += (turn * 0.167f - f.bend) * h * 8.6f
        f.bank = -14.2f * f.bend + 1.15f * sin(f.beat)
        f.pitch += (atan2(vy, max(speed, 0.137f)).coerceIn(-0.29f, 0.29f) - f.pitch) * h * 7.1f
        val stroke = 4.24f + speed * 15.4f
        f.effort += ((stroke + 0.63f * sin(q + t * 1.3f) + 0.83f * abs(f.bend)).coerceIn(2.3f, 13.76f) - f.effort) * h * 6.2f
        f.beat = (f.beat + f.effort * h) % 6.2831853f
    }
}
