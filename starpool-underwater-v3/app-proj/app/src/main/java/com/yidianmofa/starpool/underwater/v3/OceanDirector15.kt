package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

private const val TAU_D = 6.2831853f
private fun satD(t: Float) = t.coerceIn(0f, 1f)
private fun easeD(t: Float): Float { val u = satD(t); return u * u * (3f - 2f * u) }
private fun sqD(t: Float) = t * t

/**
 * Module 1C: Documentary Pacing & Wildlife Director (`OceanDirector15`).
 * Eliminates aquarium crowding by giving large pelagic species wide, staggered
 * oceanic corridors with spatial breathing room, while coupling jellyfish and
 * bubbles to the shared `OceanMediumField15.currentAt`.
 */
internal class OceanDirector15 {
    data class Waypoint(val x: Float, val y: Float, val z: Float)

    class Swimmer(
        val waypoints: List<Waypoint>,
        val maxSpeed: Float,
        val minSpeed: Float,
        val baseHz: Float,
        val speedHz: Float,
        val bankScale: Float,
        val burstPeriod: Float,
        val seed: Float,
    ) {
        var x = waypoints[0].x
        var y = waypoints[0].y
        var z = waypoints[0].z
        var vx = 0f; var vy = 0f; var vz = 0f
        var yaw = 0f; var pitch = 0f; var bank = 0f
        var beat = seed % TAU_D; var hz = baseHz; var bend = 0f
        var wpIndex = 1 % waypoints.size
        var state = "CRUISE"
        var armed = true
        var timer = -1f
        var encounters = 0
        var lastSpeed = minSpeed
    }

    class Jelly(val bx: Float, val by: Float, val bz: Float, val scale: Float, val seed: Float) {
        var x = bx; var y = by; var z = bz
        var tiltX = 12f; var yaw = 14f; var tiltZ = -10f
        var phaseParam = 0f
    }

    class Plume {
        var x = 0f; var y = 0f; var z = 0f; var radius = 0.008f
    }

    // Calm focal green sea turtle slightly left-of-center over sunlit mid-reef
    val turtle = Swimmer(
        waypoints = listOf(
            Waypoint(1.25f, 2.38f, -7.80f),
            Waypoint(2.55f, 2.52f, -9.40f),
            Waypoint(0.85f, 2.32f, -10.20f),
            Waypoint(0.35f, 2.40f, -7.20f),
        ),
        maxSpeed = 0.56f, minSpeed = 0.11f, baseHz = 1.15f, speedHz = 1.65f,
        bankScale = 13f, burstPeriod = 6.2f, seed = 0.7f,
    )

    // Wide, staggered manta arc soaring high in upper-mid open blue above sardine current
    val manta = Swimmer(
        waypoints = listOf(
            Waypoint(7.60f, 3.45f, -13.50f),
            Waypoint(4.80f, 3.15f, -11.20f),
            Waypoint(3.60f, 3.55f, -14.80f),
            Waypoint(7.40f, 3.70f, -16.40f),
        ),
        maxSpeed = 0.74f, minSpeed = 0.24f, baseHz = 0.78f, speedHz = 0.45f,
        bankScale = 16f, burstPeriod = 9.5f, seed = 1.1f,
    )

    // Quiet low outer cliff reef shark
    val shark = Swimmer(
        waypoints = listOf(
            Waypoint(11.40f, 2.96f, -22.80f),
            Waypoint(9.90f, 3.04f, -20.40f),
            Waypoint(14.80f, 2.92f, -24.40f),
            Waypoint(12.60f, 3.08f, -25.60f),
        ),
        maxSpeed = 0.76f, minSpeed = 0.28f, baseHz = 2.55f, speedHz = 2.15f,
        bankScale = 15f, burstPeriod = 5.8f, seed = 1.9f,
    )

    // The long axis keeps turns well beyond the center of the viewer's field.
    private var whaleAngle = START_ANGLE
    val whale = Swimmer(
        waypoints = listOf(Waypoint(-13.05f, 8.61f, -30.96f)),
        maxSpeed = 1.04f, minSpeed = 0.64f, baseHz = 1.25f, speedHz = 0.45f,
        bankScale = 10f, burstPeriod = 11.5f, seed = 0.4f,
    )

    // Foreground hero jelly upper-right + deep lower-right canyon bioluminescent accent (>4.7m apart)
    val jellies = arrayOf(
        Jelly(2.95f, 2.85f, -5.45f, 0.60f, 0.4f),
        Jelly(4.65f, 1.15f, -9.85f, 0.72f, 2.1f),
    )

    val plumes = Array(8) { Plume() }

    var clock = 0f; private set
    private var mantaSwoop = 0f
    private var mantaBoostTimer = 0f
    private var whaleSongTimer = 0f
    private var passageTime = 0f
    private var heroJellyDrift = 0f

    init {
        advance(0.016f, 0f, 0f, 0f)
    }

    fun advance(dt: Float, side: Float, depth: Float, jellyTapResponse: Float) {
        if (!dt.isFinite() || !side.isFinite() || !depth.isFinite() || !jellyTapResponse.isFinite() || dt <= 0f) return
        val elapsed = min(0.12f, dt)
        val n = ceil(elapsed * 60f).toInt().coerceIn(1, 8)
        val h = elapsed / n
        val px = -side.coerceIn(-3.4f, 0.6f)
        val d = depth.coerceIn(-1.8f, DeepRoute.END)
        val pz = -d
        val py = 1.63f + DeepRoute.lift(d)
        val resp = satD(jellyTapResponse)

        for (k in 1..n) {
            clock += h
            updateHeroTurtle(h, px, py, pz, d)
            updateManta(h, px, pz, d)
            stepWander(shark, h, 0f, 0f, 0f)
            updateWhale(h)
            updateJellies(h, px, pz, resp)
        }
        updatePlumes(resp)
    }

    private fun glideEnvelope(s: Swimmer): Float {
        val ph = (clock / s.burstPeriod) * TAU_D + s.seed
        val skew = sin(ph + 0.55f * sin(ph))
        return 0.5f + 0.5f * skew
    }

    private fun stepWander(s: Swimmer, h: Float, ovX: Float, ovY: Float, ovZ: Float, ovW: Float = 0f) {
        val wp = s.waypoints[s.wpIndex]
        val dwp = sqrt(sqD(wp.x - s.x) + sqD(wp.y - s.y) + sqD(wp.z - s.z))
        if (dwp < 0.85f && ovW < 0.35f) s.wpIndex = (s.wpIndex + 1) % s.waypoints.size
        val target = s.waypoints[s.wpIndex]

        val driftX = 0.26f * sin(clock * 0.23f + s.seed) + 0.13f * cos(clock * 0.37f + s.seed * 1.9f)
        val driftY = 0.10f * cos(clock * 0.29f + s.seed * 1.7f)
        val driftZ = 0.24f * cos(clock * 0.19f + s.seed * 2.3f) + 0.12f * sin(clock * 0.31f)

        val tx = (target.x + driftX) * (1f - ovW) + ovX * ovW
        val ty = (target.y + driftY) * (1f - ovW) + ovY * ovW
        val tz = (target.z + driftZ) * (1f - ovW) + ovZ * ovW

        val cur = OceanMediumField15.currentAt(s.x, s.y, s.z, clock)
        val g = glideEnvelope(s)
        val desiredSpeed = s.minSpeed + (s.maxSpeed - s.minSpeed) * g
        val dx = tx - s.x; val dy = ty - s.y; val dz = tz - s.z
        val dist = max(0.001f, sqrt(dx * dx + dy * dy + dz * dz))
        val accel = min(1f, h * (1.5f + 1.1f * g))
        s.vx += ((dx / dist) * desiredSpeed + cur.x * 0.20f - s.vx) * accel
        s.vy += ((dy / dist) * desiredSpeed + cur.y * 0.20f - s.vy) * accel
        s.vz += ((dz / dist) * desiredSpeed + cur.z * 0.20f - s.vz) * accel
        s.x += s.vx * h; s.y += s.vy * h; s.z += s.vz * h

        val speed = sqrt(s.vx * s.vx + s.vz * s.vz)
        s.lastSpeed = speed
        val heading = atan2(-s.vz, s.vx)
        val da = atan2(sin(heading - s.yaw), cos(heading - s.yaw))
        val turn = if (speed > 0.02f) (da * 3.0f).coerceIn(-1.4f, 1.4f) else 0f
        s.yaw += turn * h
        s.bend += (turn * 0.25f - s.bend) * min(1f, h * 3.8f)
        s.bank = (-s.bend * s.bankScale).coerceIn(-24f, 24f)
        val targetPitch = atan2(s.vy, max(0.16f, speed)).coerceIn(-0.28f, 0.28f)
        s.pitch += (targetPitch - s.pitch) * min(1f, h * 3.0f)
        val targetHz = s.baseHz + g * s.speedHz + abs(s.bend) * 0.42f
        s.hz += (targetHz - s.hz) * min(1f, h * 2.8f)
        s.beat = (s.beat + s.hz * h) % TAU_D
    }

    fun triggerTurtleCuriosity() {
        if (turtle.timer < 0f) {
            turtle.armed = false
            turtle.timer = 0f
            turtle.encounters++
            turtle.state = "CURIOUS"
        }
    }

    fun triggerMantaSwoop() {
        mantaBoostTimer = 3.2f
        manta.state = "SWOOP_PASS"
    }

    /** 刚沉到深处的静止时刻：让鲸从左侧远处缓缓横过正前方 */
    fun cueWhalePass() {
        passageTime = 35f
        whaleAngle = START_ANGLE
        whaleSongTimer = 0f
        whale.beat = 0f
        whale.pitch = 0f
        whale.bank = 0f
        updateWhale(0f)
    }

    fun triggerWhaleSong() {
        whaleSongTimer = 3.5f
    }

    private fun updateHeroTurtle(h: Float, px: Float, py: Float, pz: Float, d: Float) {
        val dist = sqrt(sqD(turtle.x - px) + sqD(turtle.y - py) + sqD(turtle.z - pz))
        if (turtle.armed && dist < 5.0f && d > 0.5f) {
            turtle.armed = false
            turtle.timer = 0f
            turtle.encounters++
            turtle.state = "CURIOUS"
        }
        var ovWeight = 0f
        var ovX = turtle.x; var ovY = turtle.y; var ovZ = turtle.z
        if (turtle.timer >= 0f) {
            turtle.timer += h
            val u = turtle.timer
            ovWeight = easeD(u / 1.1f) * (1f - easeD((u - 3.2f) / 2.2f))
            ovX = (px + 1.85f).coerceIn(-0.45f, 2.35f)
            ovZ = (pz - 2.65f).coerceIn(-7.8f, -4.9f)
            ovY = (py + 0.46f).coerceIn(2.15f, 2.62f)
            turtle.state = if (u < 2.2f) "CURIOUS" else if (u < 5.4f) "GLIDE_PAST" else "CRUISE"
            if (u >= 5.4f) {
                turtle.timer = -1f
                turtle.state = "CRUISE"
            }
        }
        if (!turtle.armed && turtle.timer < 0f && dist > 4.8f) turtle.armed = true
        stepWander(turtle, h, ovX, ovY, ovZ, ovWeight)
    }

    private fun updateManta(h: Float, px: Float, pz: Float, d: Float) {
        if (mantaBoostTimer > 0f) mantaBoostTimer = (mantaBoostTimer - h).coerceAtLeast(0f)
        val wantSwoop = maxOf(easeD((d - 1.5f) / 1.8f), if (mantaBoostTimer > 0f) 1.0f else 0f)
        mantaSwoop += (wantSwoop - mantaSwoop) * min(1f, h * 0.85f)
        manta.state = if (mantaSwoop > 0.35f) "SWOOP_PASS" else "PATROL"
        val wp = manta.waypoints[manta.wpIndex]
        val ovX = (wp.x - 0.85f * mantaSwoop).coerceIn(2.6f, 7.2f)
        val ovZ = (wp.z + 1.40f * mantaSwoop).coerceIn(-15.5f, -8.4f)
        val dx = ovX - px; val dz = ovZ - pz
        val dist = max(0.001f, sqrt(dx * dx + dz * dz))
        val safeX = if (dist < 2.6f) (ovX + dx * (2.6f - dist) / dist).coerceIn(2.6f, 7.2f) else ovX
        val safeZ = if (dist < 2.6f) (ovZ + dz * (2.6f - dist) / dist).coerceIn(-15.5f, -8.4f) else ovZ
        stepWander(manta, h, safeX, wp.y, safeZ, mantaSwoop)
    }

    private fun updateWhale(h: Float) {
        val w = whale
        if (whaleSongTimer > 0f) whaleSongTimer = (whaleSongTimer - h).coerceAtLeast(0f)
        val songNod = if (whaleSongTimer > 0f) 0.08f * sin((3.5f - whaleSongTimer) * 1.9f) else 0f
        passageTime = (passageTime - h).coerceAtLeast(0f)
        val u = w.beat
        val phase = 3f*u + .82f*sin(u-.8f) + .22f*sin(2f*u-.3f)
        val effort = .27f + .73f*easeD(.63f + .61f*cos(u-1.35f))
        val cruise = 1f - easeD(passageTime / 15f)
        val speed = w.minSpeed + .23f*cruise + effort*(.072f + .075f*sin(phase-1.1f))
        // Move along the tangent, keeping both the fins and flukes behind the far reef.
        val radiusX = 32f
        val radiusZ = 22.5f
        val tangent = hypot(radiusX * cos(whaleAngle), radiusZ * sin(whaleAngle))
        whaleAngle = (whaleAngle + h * speed / tangent) % TAU_D
        val s = sin(whaleAngle)
        val c = cos(whaleAngle)
        val rate = speed / hypot(radiusX * c, radiusZ * s)
        val dive = 4f * whaleAngle + .55f
        w.x = radiusX * s
        w.z = -51.5f + radiusZ * c
        w.y = 7.78f - .92f * sin(dive) + .28f * sin(u)
        w.vx = radiusX * c * rate
        w.vz = -radiusZ * s * rate
        w.lastSpeed = speed
        val beatRate = TAU_D * whalePlaybackSpeed / 20f
        w.vy = -3.68f * cos(dive)*rate + .28f * cos(u)*beatRate
        w.yaw = atan2(-w.vz, w.vx) + .035f*sin(u+.6f)
        w.bend = radiusX * radiusZ * rate / (tangent * tangent)
        w.bank = -w.bend * w.bankScale + 4.6f*sin(u-.45f) + 1.2f*sin(phase)
        val targetPitch = atan2(w.vy, speed) + .02f*effort*cos(phase) + songNod
        w.pitch += (targetPitch - w.pitch) * min(1f, h * 1.6f)
        w.beat = (w.beat + h * beatRate) % TAU_D
    }

    val whalePlaybackSpeed: Float get() = 0.60f + 0.45f * whale.lastSpeed

    companion object {
        const val DOME_RADIUS = 90f
        const val SURFACE_HEIGHT = 20f
        private const val START_ANGLE = -0.42f
    }

    private fun updateJellies(h: Float, px: Float, pz: Float, resp: Float) {
        val j0 = jellies[0]
        val dx = j0.bx - px; val dz = j0.bz - pz
        val near = easeD((2.5f - sqrt(dx * dx + dz * dz)) / 1.1f)
        heroJellyDrift += (near - heroJellyDrift) * min(1f, h * 2.2f)
        val cur0 = OceanMediumField15.currentAt(j0.x, j0.y, j0.z, clock)
        j0.x = j0.bx + 0.14f * cos(clock * 0.25f + j0.seed) + cur0.x * 0.45f + 0.22f * heroJellyDrift
        j0.y = j0.by + 0.11f * sin(clock * 0.33f + j0.seed) + 0.24f * resp + 0.10f * heroJellyDrift
        j0.z = j0.bz + 0.12f * sin(clock * 0.21f + j0.seed) + cur0.z * 0.45f - 0.25f * heroJellyDrift
        j0.tiltX = 12f + 4f * sin(clock * 0.39f + j0.seed) + 8f * resp
        j0.yaw = 16f + 8f * sin(clock * 0.22f + j0.seed)
        j0.tiltZ = -10f + 4f * cos(clock * 0.35f + j0.seed)
        j0.phaseParam = resp

        val j1 = jellies[1]
        val cur1 = OceanMediumField15.currentAt(j1.x, j1.y, j1.z, clock)
        val w = clock * 0.26f + j1.seed
        j1.x = j1.bx + 0.18f * cos(w * 0.67f) + cur1.x * 0.45f
        j1.y = j1.by + 0.14f * sin(w)
        j1.z = j1.bz + 0.15f * sin(w * 0.43f) + cur1.z * 0.45f
        j1.tiltX = 14f + 4f * sin(w)
        j1.yaw = -8f + 7f * cos(w * 0.75f)
        j1.tiltZ = -11f + 4f * sin(w * 0.81f)
        j1.phaseParam = 0f
    }

    private fun updatePlumes(resp: Float) {
        val j0 = jellies[0]
        for (i in plumes.indices) {
            val b = plumes[i]
            val group = i % 2
            val k = i / 2
            val period = 5.6f + group * 0.9f
            val age = (clock + i * 0.71f) % period
            val u = satD(age / (period * 0.74f))
            val q = i * 1.97f
            val baseR = (0.0078f + 0.0020f * (i % 3)) * (1f + (if (group == 1) 0.50f * resp else 0f))
            b.radius = baseR * easeD(u / 0.12f) * easeD((1f - u) / 0.15f)
            val baseX = if (group == 0) -1.42f + 0.04f * k else j0.x + 0.04f * (k - 1)
            val baseY = if (group == 0) 1.78f else j0.y + 0.08f
            val baseZ = if (group == 0) -3.96f else j0.z
            val cur = OceanMediumField15.currentAt(baseX, baseY + u * 1.8f, baseZ, clock)
            b.x = baseX + u * (0.14f + cur.x * 0.85f) + 0.03f * sin(3.3f * age + q)
            b.z = baseZ + u * (-0.06f + cur.z * 0.85f) + 0.025f * sin(3.7f * age + q)
            b.y = baseY + u * (1.75f + group * 0.15f)
        }
    }
}
