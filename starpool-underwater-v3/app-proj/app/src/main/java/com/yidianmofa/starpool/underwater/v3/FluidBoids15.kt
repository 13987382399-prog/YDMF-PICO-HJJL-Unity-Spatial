package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

private const val TAU_FB = 6.2831853f

/**
 * Module 1B: Autonomous 3D Reynolds Boids (`FluidBoids15`).
 * Simulates 32 independent individual silver fish across 2 reef/drop-off flocks with:
 *  - True per-fish Separation, Alignment, Cohesion
 *  - Reef contour avoidance (`OceanMediumField15.reefClearanceY`)
 *  - Shared current coupling (`OceanMediumField15.currentAt`)
 *  - Swimmer parting response & burst-and-glide swimming biomechanics
 * Plus 1 deep pelagic distant shoal cruising smoothly along the far abyssal wall.
 */
internal class FluidBoids15 {
    data class Bounds3D(
        val minX: Float, val maxX: Float,
        val minY: Float, val maxY: Float,
        val minZ: Float, val maxZ: Float,
    )

    class Boid(
        val id: Int,
        val flockId: Int,
        val scale: Float,
        startX: Float, startY: Float, startZ: Float,
        initVx: Float, initVy: Float, initVz: Float,
        val seed: Float,
    ) {
        var x = startX; var y = startY; var z = startZ
        var vx = initVx; var vy = initVy; var vz = initVz
        var yaw = atan2(-initVz, initVx)
        var pitch = 0f
        var bank = 0f
        var turnBend = 0f
        var swimFreq = 5.2f
        var beat = seed % TAU_FB
        var burstTimer = (seed * 1.37f) % 4.8f
        var burstDuration = 2.4f + (id % 5) * 0.55f
        var isBursting = (id % 3 == 0)
        var fleeTimer = 0f
        var fleeVx = 0f
        var fleeVy = 0f
        var fleeVz = 0f
    }

    class DistantShoal(
        startX: Float, startY: Float, startZ: Float,
        initYawDeg: Float,
    ) {
        var x = startX; var y = startY; var z = startZ
        var yaw = initYawDeg * (PI.toFloat() / 180f)
        var pitch = 0f; var bank = 0f; var turnBend = 0f
        var swimFreq = 2.8f; var phase = 0f
        var speed = 0.28f
        private var ouYaw = 0f
        private var rngState: UInt = 0x51F7A23Bu

        private fun nextSigned(): Float {
            var s = rngState
            s = s xor (s shl 13); s = s xor (s shr 17); s = s xor (s shl 5)
            rngState = s
            return (((s and 0x00FFFFFFu).toFloat() / 16777216f) * 2f - 1f)
        }

        fun step(h: Float, clock: Float) {
            val cur = OceanMediumField15.currentAt(x, y, z, clock)
            ouYaw = (ouYaw + (-1.1f * ouYaw * h) + 0.35f * sqrt(max(h, 0.001f)) * nextSigned()).coerceIn(-0.45f, 0.45f)
            var steer = ouYaw
            val cx = 6.2f; val cz = -18.5f
            val dx = x - cx; val dz = z - cz
            val edge = ((sqrt(dx * dx + dz * dz) - 1.6f) / 1.8f).coerceIn(0f, 1f)
            if (edge > 0.01f) {
                val toCenter = atan2(-(cz - z), cx - x)
                val err = atan2(sin(toCenter - yaw), cos(toCenter - yaw))
                steer += err * 1.4f * edge
            }
            yaw = (yaw + steer * h) % TAU_FB
            speed = 0.26f + 0.06f * sin(clock * 0.31f + 0.8f)
            val vx = cos(yaw) * speed + cur.x * 0.35f
            val vy = 0.06f * sin(clock * 0.29f) + (2.68f - y) * 0.25f
            val vz = -sin(yaw) * speed + cur.z * 0.35f
            x = (x + vx * h).coerceIn(4.2f, 8.8f)
            y = (y + vy * h).coerceIn(2.25f, 3.30f)
            z = (z + vz * h).coerceIn(-21.5f, -15.8f)
            turnBend += ((steer * 0.55f).coerceIn(-0.55f, 0.55f) - turnBend) * min(1f, h * 2.5f)
            bank = (-turnBend * 12f).coerceIn(-12f, 12f)
            pitch += (atan2(vy, max(0.12f, speed)).coerceIn(-0.18f, 0.18f) - pitch) * min(1f, h * 2.5f)
            swimFreq += ((2.6f + abs(turnBend) * 1.8f) - swimFreq) * min(1f, h * 2.4f)
            phase = (phase + swimFreq * h) % TAU_FB
        }
    }

    private val flockBounds = arrayOf(
        Bounds3D(-1.15f, 3.85f, 1.90f, 3.25f, -11.20f, -5.20f),
        Bounds3D(1.05f, 5.85f, 1.95f, 3.35f, -14.20f, -7.80f),
    )

    val boids: Array<Boid>
    private val ax: FloatArray
    private val ay: FloatArray
    private val az: FloatArray
    var streamParting = 0f
        private set

    var caughtBoidId: Int = -1
        private set
    var catchTimer: Float = 0f
        private set
    var catchTargetX: Float = 0.25f
        private set
    var catchTargetY: Float = 2.05f
        private set
    var catchTargetZ: Float = -4.20f
        private set

    var clock = 0f
        private set

    private var rng = 0xA341316Cu
    private val attractors = arrayOf(
        floatArrayOf(1.10f, 2.48f, -7.80f, 0.2f, 0.1f, -0.15f),
        floatArrayOf(3.15f, 2.65f, -10.80f, -0.25f, 0.05f, 0.18f),
    )

    init {
        val list = ArrayList<Boid>(32)
        // Flock 0 (18 mid-shelf agile silvers) + Flock 1 (14 outer drop-off silvers)
        for (i in 0 until 32) {
            val flock = if (i < 18) 0 else 1
            val idx = if (flock == 0) i else i - 18
            val phi = idx * 2.39996f
            val r = 0.25f + 0.12f * sqrt(idx + 1f)
            val b = flockBounds[flock]
            val cx = if (flock == 0) 0.95f else 3.05f
            val cy = if (flock == 0) 2.48f else 2.62f
            val cz = if (flock == 0) -7.75f else -10.65f
            val sx = (cx + r * cos(phi)).coerceIn(b.minX + 0.3f, b.maxX - 0.3f)
            val sy = (cy + 0.26f * sin(phi * 1.3f)).coerceIn(b.minY + 0.15f, b.maxY - 0.15f)
            val sz = (cz + r * sin(phi) * 1.15f).coerceIn(b.minZ + 0.3f, b.maxZ - 0.3f)
            val ang = (if (flock == 0) 142f else -36f) + (idx % 7 - 3) * 11f
            val sp = 0.38f + (idx % 5) * 0.04f
            val sc = 0.62f + ((idx * 37) % 13) / 13f * 0.32f
            list.add(
                Boid(
                    id = i, flockId = flock, scale = sc,
                    startX = sx, startY = sy, startZ = sz,
                    initVx = cos(ang * PI.toFloat() / 180f) * sp,
                    initVy = 0.02f * sin(phi),
                    initVz = -sin(ang * PI.toFloat() / 180f) * sp,
                    seed = idx * 1.618f + flock * 4.1f,
                ),
            )
        }
        boids = list.toTypedArray()
        ax = FloatArray(boids.size)
        ay = FloatArray(boids.size)
        az = FloatArray(boids.size)
        advance(0.016f, 0f, 0f)
    }

    private fun randSigned(): Float {
        var s = rng
        s = s xor (s shl 13); s = s xor (s shr 17); s = s xor (s shl 5)
        rng = s
        return ((s and 0x00FFFFFFu).toFloat() / 16777216f) * 2f - 1f
    }

    fun advance(dt: Float, side: Float, depth: Float, ecoPulse: Float = 0f) {
        if (!dt.isFinite() || !side.isFinite() || !depth.isFinite() || !ecoPulse.isFinite() || dt <= 0f) return
        val elapsed = min(0.10f, dt)
        val n = ceil(elapsed * 60f).toInt().coerceIn(1, 6)
        val h = elapsed / n
        val camX = -side.coerceIn(-3.4f, 0.6f)
        val d = depth.coerceIn(-1.8f, DeepRoute.END)
        val camY = 1.63f + DeepRoute.lift(d)
        val camZ = -d
        val pulse = ecoPulse.coerceIn(0f, 1f)

        for (step in 1..n) {
            clock += h
            updateAttractors(h)
            stepBoids(h, camX, camY, camZ)
            if (pulse > 0.05f) {
                for (b in boids) {
                    val ang = clock * 2.1f + b.seed
                    b.vx += kotlin.math.cos(ang) * pulse * h * 0.65f
                    b.vz += kotlin.math.sin(ang) * pulse * h * 0.65f
                    b.swimFreq = (b.swimFreq + pulse * 1.4f * h).coerceAtMost(9.2f)
                }
            }
        }
        val u = ((d - 0.8f) / 2.2f).coerceIn(0f, 1f)
        val wantPart = kotlin.math.max(u * u * (3f - 2f * u), pulse * 0.72f)
        streamParting += (wantPart - streamParting) * min(1f, elapsed * 2.2f)
    }

    /** Startles free fish within [radius] meters of [(fx, fy, fz)] so they dart radially away. */
    fun scatterFrom(fx: Float, fy: Float, fz: Float, radius: Float = 2.8f, strength: Float = 1.95f): Int {
        var hits = 0
        val r2 = radius * radius
        for (b in boids) {
            if (b.id == caughtBoidId && catchTimer > 0f) continue
            val dx = b.x - fx
            val dy = b.y - fy
            val dz = b.z - fz
            val d2 = dx * dx + dy * dy + dz * dz
            if (d2 < r2) {
                val d = sqrt(max(1e-5f, d2))
                val k = (1f - d / radius).coerceIn(0.25f, 1f) * strength
                b.fleeVx = (dx / d) * k
                b.fleeVy = ((dy / d) * 0.45f + 0.18f) * k
                b.fleeVz = (dz / d) * k
                b.fleeTimer = 2.3f
                b.isBursting = true
                b.swimFreq = 12.5f
                hits++
            }
        }
        return hits
    }

    /**
     * Interacts with a specific boid: catches foreground companion fish into a gentle orbital follow,
     * releases an already-caught fish, or scatters the local school on other taps.
     */
    fun interactBoid(boidId: Int, holdX: Float, holdY: Float, holdZ: Float): String {
        val target = boids.firstOrNull { it.id == boidId } ?: return "none"
        if (caughtBoidId == boidId && catchTimer > 0f) {
            val bx = target.x; val by = target.y; val bz = target.z
            caughtBoidId = -1
            catchTimer = 0f
            target.fleeVx = 0.9f; target.fleeVy = 0.25f; target.fleeVz = -1.1f
            target.fleeTimer = 1.6f
            scatterFrom(bx, by, bz, radius = 1.8f, strength = 1.15f)
            return "released"
        }
        if (caughtBoidId < 0 && (boidId < 16 || boidId % 2 == 0)) {
            caughtBoidId = boidId
            catchTimer = 6.5f
            catchTargetX = holdX.coerceIn(-1.4f, 3.2f)
            catchTargetY = holdY.coerceIn(1.75f, 3.10f)
            catchTargetZ = holdZ.coerceIn(-16f, -2.0f)
            target.fleeTimer = 0f
            scatterFrom(target.x, target.y, target.z, radius = 2.0f, strength = 1.25f)
            return "caught"
        }
        scatterFrom(target.x, target.y, target.z, radius = 2.8f, strength = 1.95f)
        return "scattered"
    }

    fun interactNearest(refX: Float, refY: Float, refZ: Float, holdX: Float, holdY: Float, holdZ: Float): String {
        if (caughtBoidId >= 0 && catchTimer > 0f) {
            return interactBoid(caughtBoidId, holdX, holdY, holdZ)
        }
        var best = boids[0]
        var bestD2 = Float.MAX_VALUE
        for (b in boids) {
            val dx = b.x - refX; val dy = b.y - refY; val dz = b.z - refZ
            val d2 = dx * dx + dy * dy + dz * dz
            if (d2 < bestD2) {
                bestD2 = d2; best = b
            }
        }
        return interactBoid(best.id, holdX, holdY, holdZ)
    }

    fun dragCaughtBoid(dx: Float, dy: Float, dz: Float) {
        if (caughtBoidId < 0 || catchTimer <= 0f) return
        catchTargetX = (catchTargetX + dx).coerceIn(-1.6f, 3.6f)
        catchTargetY = (catchTargetY + dy).coerceIn(1.75f, 3.20f)
        catchTargetZ = (catchTargetZ + dz).coerceIn(-16f, -1.8f)
    }

    fun caughtBoid(): Boid? = if (caughtBoidId >= 0 && catchTimer > 0f) boids.getOrNull(caughtBoidId) else null

    private fun updateAttractors(h: Float) {
        for (f in attractors.indices) {
            val a = attractors[f]
            val b = flockBounds[f]
            val sq = sqrt(max(h, 0.001f))
            // Ornstein-Uhlenbeck stochastic meandering target inside the flock volume
            val cx = (b.minX + b.maxX) * 0.5f; val cy = (b.minY + b.maxY) * 0.5f; val cz = (b.minZ + b.maxZ) * 0.5f
            a[3] += (-0.75f * a[3] + 0.45f * (cx - a[0])) * h + 0.48f * sq * randSigned()
            a[4] += (-0.95f * a[4] + 0.55f * (cy - a[1])) * h + 0.18f * sq * randSigned()
            a[5] += (-0.75f * a[5] + 0.45f * (cz - a[2])) * h + 0.48f * sq * randSigned()
            a[0] = (a[0] + a[3] * h).coerceIn(b.minX + 0.5f, b.maxX - 0.5f)
            a[1] = (a[1] + a[4] * h).coerceIn(b.minY + 0.25f, b.maxY - 0.25f)
            a[2] = (a[2] + a[5] * h).coerceIn(b.minZ + 0.5f, b.maxZ - 0.5f)
        }
    }

    private fun stepBoids(h: Float, camX: Float, camY: Float, camZ: Float) {
        val count = boids.size


        for (i in 0 until count) {
            val b = boids[i]
            var sepX = 0f; var sepY = 0f; var sepZ = 0f
            var aliX = 0f; var aliY = 0f; var aliZ = 0f; var aliN = 0
            var cohX = 0f; var cohY = 0f; var cohZ = 0f; var cohN = 0

            for (j in 0 until count) {
                if (i == j) continue
                val o = boids[j]
                val dx = b.x - o.x; val dy = b.y - o.y; val dz = b.z - o.z
                val d2 = dx * dx + dy * dy + dz * dz
                if (d2 < 0.0001f) continue
                // Cross-flock separation prevents any two fish occupying same space
                if (d2 < 0.44f * 0.44f) {
                    val d = sqrt(d2)
                    val w = (0.44f - d) / (0.44f * d)
                    sepX += dx * w; sepY += dy * w; sepZ += dz * w
                }
                if (b.flockId == o.flockId) {
                    if (d2 < 1.65f * 1.65f) {
                        aliX += o.vx; aliY += o.vy; aliZ += o.vz; aliN++
                    }
                    if (d2 < 2.35f * 2.35f) {
                        cohX += o.x; cohY += o.y; cohZ += o.z; cohN++
                    }
                }
            }

            var fx = sepX * 2.25f
            var fy = sepY * 2.25f
            var fz = sepZ * 2.25f

            if (aliN > 0) {
                fx += ((aliX / aliN) - b.vx) * 1.45f
                fy += ((aliY / aliN) - b.vy) * 1.45f
                fz += ((aliZ / aliN) - b.vz) * 1.45f
            }
            if (cohN > 0) {
                val mx = (cohX / cohN) - b.x
                val my = (cohY / cohN) - b.y
                val mz = (cohZ / cohN) - b.z
                fx += mx * 0.58f; fy += my * 0.65f; fz += mz * 0.58f
            }

            // Flock wandering attractor
            val attr = attractors[b.flockId]
            fx += (attr[0] - b.x) * 0.36f
            fy += (attr[1] - b.y) * 0.55f
            fz += (attr[2] - b.z) * 0.36f

            // Individual subtle wander perturbation so fish never align identically
            fx += 0.24f * sin(clock * 1.13f + b.seed * 3.7f)
            fy += 0.12f * cos(clock * 0.91f + b.seed * 2.3f)
            fz += 0.24f * cos(clock * 1.07f + b.seed * 4.1f)

            // Reef terrain & basalt left-wall avoidance
            val floorY = OceanMediumField15.reefClearanceY(b.x, b.z) + 0.42f
            if (b.y < floorY) {
                fy += (floorY - b.y) * 4.2f
                fx += 0.65f // gently deflect outward over the drop-off lip
            }
            if (b.x < -1.10f && b.z > -6.5f) {
                fx += (-1.10f - b.x) * 2.8f
            }

            // Soft bounds containment
            val bounds = flockBounds[b.flockId]
            val pad = 0.65f
            if (b.x < bounds.minX + pad) fx += (bounds.minX + pad - b.x) * 1.8f
            if (b.x > bounds.maxX - pad) fx -= (b.x - (bounds.maxX - pad)) * 1.8f
            if (b.y < bounds.minY + 0.25f) fy += (bounds.minY + 0.25f - b.y) * 2.4f
            if (b.y > bounds.maxY - 0.25f) fy -= (b.y - (bounds.maxY - 0.25f)) * 2.4f
            if (b.z < bounds.minZ + pad) fz += (bounds.minZ + pad - b.z) * 1.8f
            if (b.z > bounds.maxZ - pad) fz -= (b.z - (bounds.maxZ - pad)) * 1.8f

            // Swimmer parting response
            val cdx = b.x - camX; val cdy = b.y - camY; val cdz = b.z - camZ
            val cd = sqrt(cdx * cdx + cdy * cdy + cdz * cdz)
            if (cd < 2.50f && cd > 0.001f) {
                val push = (2.50f - cd) / 2.50f
                fx += (cdx / cd) * push * 2.6f
                fy += (cdy / cd) * push * 1.1f
                fz += (cdz / cd) * push * 2.2f
            }

            // Shared water medium drift
            val cur = OceanMediumField15.currentAt(b.x, b.y, b.z, clock)
            fx += cur.x * 0.85f
            fy += cur.y * 0.85f
            fz += cur.z * 0.85f

            ax[i] = fx; ay[i] = fy; az[i] = fz
        }

        if (catchTimer > 0f) {
            catchTimer = (catchTimer - h).coerceAtLeast(0f)
            if (catchTimer <= 0f) {
                caughtBoidId = -1
            }
        }

        for (i in 0 until count) {
            val b = boids[i]
            val bounds = flockBounds[b.flockId]
            val oldYaw = b.yaw

            if (b.id == caughtBoidId && catchTimer > 0f) {
                val orbT = clock * 2.2f + b.seed * 0.3f
                val gx = catchTargetX + 0.28f * cos(orbT)
                val gy = catchTargetY + 0.13f * sin(orbT * 2f)
                val gz = catchTargetZ + 0.24f * sin(orbT)
                b.vx += ((gx - b.x) * 3.8f - b.vx * 2.6f) * h
                b.vy += ((gy - b.y) * 4.2f - b.vy * 2.8f) * h
                b.vz += ((gz - b.z) * 3.8f - b.vz * 2.6f) * h
                b.x = (b.x + b.vx * h).coerceIn(-2.0f, 5.5f)
                b.y = (b.y + b.vy * h).coerceIn(1.65f, 3.4f)
                b.z = (b.z + b.vz * h).coerceIn(-12.0f, -1.6f)

                val horiz = sqrt(b.vx * b.vx + b.vz * b.vz).coerceAtLeast(0.05f)
                val targetYaw = atan2(-b.vz, b.vx)
                val dyaw = atan2(sin(targetYaw - b.yaw), cos(targetYaw - b.yaw))
                b.yaw = (b.yaw + dyaw * min(1f, h * 7.5f)) % TAU_FB
                val yawRate = atan2(sin(b.yaw - oldYaw), cos(b.yaw - oldYaw)) / max(h, 0.001f)
                b.pitch += (atan2(b.vy, horiz).coerceIn(-0.42f, 0.42f) - b.pitch) * min(1f, h * 6.0f)
                b.turnBend += ((yawRate * 0.22f).coerceIn(-0.80f, 0.80f) - b.turnBend) * min(1f, h * 6.0f)
                b.bank = (-b.turnBend * 20f).coerceIn(-24f, 24f)
                b.swimFreq += (7.8f - b.swimFreq) * min(1f, h * 5.0f)
                b.beat = (b.beat + b.swimFreq * h) % TAU_FB
                continue
            }

            b.burstTimer += h
            if (b.burstTimer >= b.burstDuration) {
                b.burstTimer = 0f
                b.isBursting = !b.isBursting
                b.burstDuration = if (b.isBursting) 1.4f + 1.2f * ((i * 7 % 10) / 10f) else 2.6f + 2.0f * ((i * 3 % 10) / 10f)
            }

            if (b.fleeTimer > 0f) {
                b.fleeTimer = (b.fleeTimer - h).coerceAtLeast(0f)
                b.vx += b.fleeVx * h * 4.0f
                b.vy += b.fleeVy * h * 3.0f
                b.vz += b.fleeVz * h * 4.0f
            } else {
                b.vx += ax[i] * h
                b.vy += ay[i] * h
                b.vz += az[i] * h
            }

            val fleeBoost = if (b.fleeTimer > 0f) 1.95f else 1f
            val minSp = (if (b.isBursting) 0.56f else 0.26f) * fleeBoost
            val maxSp = (if (b.isBursting) 0.96f else 0.54f) * fleeBoost
            val spd = sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz).coerceAtLeast(0.001f)
            val clampedSpd = spd.coerceIn(minSp, maxSp)
            b.vx = (b.vx / spd) * clampedSpd
            b.vy = ((b.vy / spd) * clampedSpd).coerceIn(-0.55f, 0.55f)
            b.vz = (b.vz / spd) * clampedSpd

            b.x = (b.x + b.vx * h).coerceIn(bounds.minX, bounds.maxX)
            b.y = (b.y + b.vy * h).coerceIn(bounds.minY, bounds.maxY)
            b.z = (b.z + b.vz * h).coerceIn(bounds.minZ, bounds.maxZ)

            val horiz = sqrt(b.vx * b.vx + b.vz * b.vz).coerceAtLeast(0.05f)
            val targetYaw = atan2(-b.vz, b.vx)
            val dyaw = atan2(sin(targetYaw - b.yaw), cos(targetYaw - b.yaw))
            b.yaw = (b.yaw + dyaw * min(1f, h * (if (b.fleeTimer > 0f) 7.5f else 4.5f))) % TAU_FB
            val yawRate = atan2(sin(b.yaw - oldYaw), cos(b.yaw - oldYaw)) / max(h, 0.001f)

            val targetPitch = atan2(b.vy, horiz).coerceIn(-0.38f, 0.38f)
            b.pitch += (targetPitch - b.pitch) * min(1f, h * 4.5f)
            val targetBend = (yawRate * 0.24f).coerceIn(-0.75f, 0.75f)
            b.turnBend += (targetBend - b.turnBend) * min(1f, h * 5.0f)
            b.bank = (-b.turnBend * 18f).coerceIn(-20f, 20f)

            val targetHz = if (b.fleeTimer > 0f) 11.8f else if (b.isBursting) 6.8f + abs(b.turnBend) * 2.5f else 2.4f + clampedSpd * 2.2f
            b.swimFreq += (targetHz - b.swimFreq) * min(1f, h * 3.8f)
            b.beat = (b.beat + b.swimFreq * h) % TAU_FB
        }
    }
}
