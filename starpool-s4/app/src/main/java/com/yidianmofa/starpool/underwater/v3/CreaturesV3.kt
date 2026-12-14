package com.yidianmofa.starpool.underwater.v3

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
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * TASK 05 & TASK 06 — Hero Midground Jellyfish System.
 * Keeps ONE unmistakable, visually magnetic hero jellyfish in midground sunlit negative space!
 */
private fun List<Vector3>.near(p: Vector3, r:Float) = any {
    val x=it.x-p.x
    val y=it.y-p.y
    val z=it.z-p.z
    x*x+y*y+z*z<r*r
}
class HeroJellyfishSystemV3(
    private val basePos: Vector3 = Vector3(-1.32f, 1.72f, -3.12f),
    private val basePhase: Float = 0.4f,
    private val size: Float = 1.12f,
) {
    private var heroEntity: Entity? = null
    private lateinit var trails:Entity
    private var extra=0f
    private var escape=0f
    private var position=basePos

    suspend fun spawnHero(addEntity: (Entity) -> Unit, bundle: AssetBundle) {
        val entity = withContext(Dispatchers.IO) { Entity.load("asset://models/medusa_blue.glb") }
        trails=withContext(Dispatchers.IO){Entity.load("asset://models/medusa_trails.glb")}
        entity.addChild(trails)
        heroEntity=entity
        update(0f,emptyList(),0f)
        addEntity(entity)
    }

    private var launch=0f
    private var away=basePos
    private var held=-1
    private var returning=false
    private var flight=0f
    private var rest=0f
    fun retain(pinches:Array<Vector3?>,busy:BooleanArray){
        if(held<0)return
        if(pinches[held]==null){
            held=-1
            returning=true
            launch=.76f
            rest=2.6f
            escape=.72f
            away=Vector3(position.x*.68f,(position.y+.58f).coerceAtMost(3.24f),position.z-1.24f)
        }else busy[held]=true
    }
    fun update(t: Float, hands: List<Vector3>, dt:Float,
               pinches:Array<Vector3?> = arrayOfNulls(2),busy:BooleanArray=BooleanArray(2)) {
        val entity = heroEntity ?: return
        rest=max(0f,rest-dt)
        if(size>=.6f && held<0 && rest==0f){
            for(i in pinches.indices){
                val hand=pinches[i] ?: continue
                if(!busy[i] && listOf(hand).near(position,.17f+.43f*size)){
                    held=i
                    busy[i]=true
                    break
                }
            }
        }else if(size<.6f && rest==0f && hands.near(position,.46f+.35f*size)){
            escape=.78f
            rest=2.4f
        }
        flight+=((if(escape>.28f)1f else 0f)-flight)*min(1f,dt*(if(escape>.28f)5.6f else .92f))
        extra+=dt*escape*6f
        escape=max(0f,escape-dt)
        val time=t+extra
        val cycle=time*(1.67f+.27f*cos(basePhase))+basePhase
        // Fast jet, slower refill and glide. Phase is local to each animal.
        fun pulse(c:Float):Float {
            val u=c/6.2831853f-floor(c/6.2831853f)
            val f=if(u<.29f)u/.29f else 1f-(u-.29f)/.71f
            return f*f*(3f-2f*f)
        }
        val squeeze=pulse(cycle)
        val lag=pulse(cycle-.72f)
        val heading=basePhase*2.31f+time*(.23f+.065f*sin(basePhase))
        val path=.29f+.09f*sin(basePhase)
        val thrust=.115f*(pulse(cycle-.49f)-.5f)
        val x=basePos.x+(path+.35f*thrust)*cos(heading)
        val y=basePos.y+.19f*sin(time*.39f+basePhase)+thrust
        val z=basePos.z+(path+thrust)*sin(heading)
        val grip=pinches.getOrNull(held)
        launch=max(0f,launch-dt)
        val goal=if(launch>0f)away else if(grip!=null)Vector3(grip.x,grip.y+.06f,grip.z-.09f)
            else Vector3(x+.46f*flight*cos(heading),y+.54f*flight,z-.75f*flight)
        val delta=Vector3(goal.x-position.x,goal.y-position.y,goal.z-position.z)
        val dist=sqrt(delta.x*delta.x+delta.y*delta.y+delta.z*delta.z)
        if(launch==0f && returning && dist<.05f)returning=false
        val f=when{
            grip!=null -> min(1f,min(dt*6f,.48f*dt/max(.001f,dist)))
            launch>0f -> min(1f,min(dt*5f,2.18f*dt/max(.001f,dist)))
            returning -> min(1f,.87f*dt/max(.001f,dist))
            else -> 1f
        }
        position=Vector3(position.x+delta.x*f,position.y+delta.y*f,position.z+delta.z*f)
        val width=1.055f-.215f*squeeze
        val height=.94f+.19f*squeeze
        trails.components.get<TransformComponent>()?.apply{
            val spread=(.55f*width+.45f*(1.055f-.215f*lag))/width
            setScaleVector(Vector3(spread,(1f+.047f*lag)/height,spread))
            setQuaternion(EulerAngles(3.6f*sin(cycle-.9f),0f,3f*cos(cycle-.6f)).toQuat())
        }
        entity.components.get<TransformComponent>()?.apply {
            setPosition(this@HeroJellyfishSystemV3.position)
            val radial=size*width
            setScaleVector(Vector3(radial,size*height,radial))
            setQuaternion(EulerAngles(20f+8f*sin(cycle*.5f),-heading*57.29578f,6f*sin(heading)).toQuat())
        }
    }
}

data class BoidFishV3(
    val entity: Entity,
    var escape:Float=0f,
    val phase: Float,
    val scale: Float,
    var pos: Vector3,
    var vel: Vector3,
    var targetSpeed: Float,
    var currentSwimFreq: Float,
    var currentTurnBend: Float,
    var lastYawRad: Float,
    val homeCenter: Vector3,
    var stateTimer: Float,
    var burstMode: Boolean,
)

/**
 * TASK 05 & TASK 06 — Cohesive Orange-Gold / Silver-White Reef Fish School System.
 * Acts as warm golden visual accents gliding in the mid-right sunlit water column,
 * with independent animation phase per fish, Boids schooling, and live GPU swim-wave coupling.
 */
class FishSchoolSystemV3(private val rng: Random = Random(WorldSeedV3.SEED + 808L)) {
    val agents = mutableListOf<BoidFishV3>()

    private val rockObstacles = listOf(
        Vector3(-2.30f, -1.2f, -2.55f) to 1.05f,
        Vector3(-3.35f, -1.0f, -4.45f) to 1.35f,
        Vector3(2.25f, -1.2f, -2.42f) to 1.00f,
        Vector3(3.45f, -1.0f, -5.05f) to 1.30f,
    )

    suspend fun spawnSchool(
        addEntity: (Entity) -> Unit,
        bundle: AssetBundle,
        count: Int = 10,
    ) {
        agents.clear()
        // Cohesive mid-right golden accent school (matching TASK 06 composition, leaving negative space open!)
        for (i in 0 until count) {
            val schoolCenter = when (i) {
                in 0..9 -> Vector3(1.75f, 1.95f, -4.65f)
                in 10..17 -> Vector3(-1.45f,1.17f,-8.65f)
                in 18..23 -> Vector3(.94f,2.12f,-13.45f)
                in 24..31 -> Vector3(-.86f,.89f,-2.78f)
                in 32..39 -> Vector3(-.74f,1.56f,-16.2f)
                else -> { val g=(i-40)/6 + if(i>=52) 2 else 0
                    Vector3(if(g%2==0) .87f else -.87f, .86f+(g/2%2)*1.42f,-17.2f-(g/2)*2.3f-.62f*(g%2)) }
            }
            val rowOffset = Vector3(
                (rng.nextFloat() - 0.5f) * 1.65f,
                (rng.nextFloat() - 0.5f) * 0.62f,
                (rng.nextFloat() - 0.5f) * 1.15f,
            )
            val startPos = Vector3(
                schoolCenter.x + rowOffset.x,
                schoolCenter.y + rowOffset.y,
                schoolCenter.z + rowOffset.z,
            )
            // Broadside orientation gently angling leftward/rightward so vibrant orange-gold & silver profiles read cleanly
            val initAng = PI + rng.nextDouble(-0.28, 0.28)
            val initSpeed = 0.24f + rng.nextFloat() * 0.14f
            val initVel = Vector3(
                (cos(initAng) * initSpeed).toFloat(),
                (rng.nextFloat() - 0.5f) * 0.025f,
                (sin(initAng) * initSpeed).toFloat(),
            )
            // Guaranteed distinct animation phase per individual fish!
            val phase = (i.toFloat() / count.toFloat()) * 6.283f + rng.nextFloat() * 0.45f
            val scale = if (i < 2) 1.24f else (0.86f + rng.nextFloat() * 0.34f)

            val entity = withContext(Dispatchers.IO) { Entity.load(WorldSeedV3.MODEL_FISH_HERO) }
            entity.components.get<TransformComponent>()?.apply {
                setPosition(startPos)
                setScaleVector(Vector3(scale, scale, scale))
            }
            addEntity(entity)

            val yaw = atan2(-initVel.z, initVel.x)
            agents.add(
                BoidFishV3(
                    entity = entity,
                    phase = phase,
                    scale = scale,
                    pos = startPos,
                    vel = initVel,
                    targetSpeed = initSpeed,
                    currentSwimFreq = 6.5f,
                    currentTurnBend = 0f,
                    lastYawRad = yaw,
                    homeCenter = schoolCenter,
                    stateTimer = 1.6f + rng.nextFloat() * 3.0f,
                    burstMode = false,
                )
            )
        }
    }

    private var nextVisit=1.5f
    private var visitLeft=0f
    private var guests=emptyList<Int>()
    private val arrivals=arrayOfNulls<Pair<Vector3,Vector3>>(6)
    private val startled=BooleanArray(6)
    // Enter the light together, then drift toward the far bank.
    private fun arc(p:Vector3,v:Vector3,q:Vector3,w:Vector3,u:Float,seconds:Float):Vector3{
        fun axis(x:Float,a:Float,y:Float,b:Float)=x+(y-x)*u*u*(3f-2f*u)+seconds*u*(1f-u)*((1f-u)*a-u*b)
        return Vector3(axis(p.x,v.x,q.x,w.x),axis(p.y,v.y,q.y,w.y),axis(p.z,v.z,q.z,w.z))
    }
    private fun procession(k:Int,t:Float,z:Float,a:BoidFishV3):Vector3?{
        val s=t-.29f*k
        if(s<0f || s>15f || startled[k])return null
        if(a.escape>0f){startled[k]=true;return null}
        val initial=arrivals[k] ?: (a.pos to a.vel).also{arrivals[k]=it}
        val y=1.78f+.17f*(k%3)+.09f*(k/3)
        val lane=z-.64f-.19f*(k/3)
        val join=Vector3(-1.24f,y,lane)
        val tangent=Vector3(.30f,.055f,-.035f)
        if(s<4f)return arc(initial.first,initial.second,join,tangent,s*.25f,4f)
        val end=Vector3(1.16f,y+.06f,lane-.28f)
        if(s<=12f)return arc(join,tangent,end,Vector3(.27f,-.04f,-.12f),(s-4f)/8f,8f)
        return arc(end,Vector3(.27f,-.04f,-.12f),Vector3(1.34f,y-.25f,lane-1.5f),Vector3(-.12f,-.1f,-.35f),(s-12f)/3f,3f)
    }
    fun update(dtRaw: Float, timeSec: Float, hands: List<Vector3>, eye:Vector3, gaze:Vector3, show:Float, figureDepth:Float) {
        val dt = dtRaw.coerceIn(0.004f, 0.05f)
        nextVisit-=dt
        visitLeft-=dt
        val depth=-eye.z
        if(depth>14.2f || visitLeft<=0f)guests=emptyList()
        if(nextVisit<=0f && (depth in -1f..4.5f || depth in 6f..14.2f)){
            guests=agents.indices.filter { i->
                val p=agents[i].pos
                val x=p.x-eye.x
                val y=p.y-eye.y
                val z=p.z-eye.z
                x*x+y*y+z*z<13f && x*gaze.x+y*gaze.y+z*gaze.z>.55f && agents[i].escape<=0f
            }.sortedBy { i->
                val p=agents[i].pos
                hypot(p.x-eye.x,p.z-eye.z)
            }.take(if(rng.nextBoolean())1 else 2)
            visitLeft=4.6f
            nextVisit=if(guests.isEmpty())1f else 9f+rng.nextFloat()*4f
        }
        val jellyAvoidPos = Vector3(-1.05f, 1.32f, -3.15f)

        for (i in agents.indices) {
            val a = agents[i]
            a.stateTimer -= dt
            if (a.stateTimer <= 0f) {
                a.burstMode = rng.nextFloat() < 0.16f
                a.stateTimer = if (a.burstMode) (0.7f + rng.nextFloat() * 0.7f) else (2.2f + rng.nextFloat() * 3.0f)
            }

            // Boids separation, alignment & cohesion
            var sepX = 0f; var sepY = 0f; var sepZ = 0f
            var aliX = 0f; var aliY = 0f; var aliZ = 0f
            var cohX = 0f; var cohY = 0f; var cohZ = 0f
            var neighbors = 0

            for (j in agents.indices) {
                if (i == j) continue
                val b = agents[j]
                val dx = a.pos.x - b.pos.x
                val dy = a.pos.y - b.pos.y
                val dz = a.pos.z - b.pos.z
                val dSq = dx * dx + dy * dy + dz * dz
                if (dSq < 4.2f && dSq > 0.0001f) {
                    val d = sqrt(dSq)
                    neighbors++
                    aliX += b.vel.x; aliY += b.vel.y; aliZ += b.vel.z
                    cohX += b.pos.x; cohY += b.pos.y; cohZ += b.pos.z
                    if (d < 0.56f) {
                        val push = (0.56f - d) / (d * 0.56f)
                        sepX += dx * push; sepY += dy * push; sepZ += dz * push
                    }
                }
            }

            var accX = 0f; var accY = 0f; var accZ = 0f
            if (neighbors > 0) {
                val invN = 1f / neighbors
                accX += sepX * 1.55f + (aliX * invN - a.vel.x) * 0.90f + ((cohX * invN) - a.pos.x) * 0.48f
                accY += sepY * 1.25f + (aliY * invN - a.vel.y) * 0.70f + ((cohY * invN) - a.pos.y) * 0.38f
                accZ += sepZ * 1.55f + (aliZ * invN - a.vel.z) * 0.90f + ((cohZ * invN) - a.pos.z) * 0.48f
            }

            // Gentle figure-8 / elliptical patrol in mid-right sunlit zone
            val patrolAngle = timeSec * 0.24f + a.phase * 0.18f
            val goalX = a.homeCenter.x + cos(patrolAngle) * 1.15f
            val goalY = a.homeCenter.y + sin(patrolAngle * 1.35f) * 0.28f
            val goalZ = a.homeCenter.z + sin(patrolAngle * 0.90f) * 0.95f
            accX += (goalX - a.pos.x) * 0.42f
            accY += (goalY - a.pos.y) * 0.48f
            accZ += (goalZ - a.pos.z) * 0.42f

            // Obstacle avoidance (rocks, hero jellyfish, seabed, water surface, player)
            for ((obsPos, obsR) in rockObstacles) {
                val dx = a.pos.x - obsPos.x
                val dy = a.pos.y - obsPos.y
                val dz = a.pos.z - obsPos.z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < obsR + 0.65f && d > 0.01f) {
                    val f = (obsR + 0.65f - d) * 2.2f
                    accX += (dx / d) * f; accY += (dy / d + 0.35f) * f; accZ += (dz / d) * f
                }
            }
            // Keep clear of hero jellyfish personal space so silhouettes never collide!
            run {
                val dx = a.pos.x - jellyAvoidPos.x
                val dy = a.pos.y - jellyAvoidPos.y
                val dz = a.pos.z - jellyAvoidPos.z
                val d = sqrt(dx * dx + dy * dy + dz * dz)
                if (d < 1.35f && d > 0.01f) {
                    val f = (1.35f - d) * 2.4f
                    accX += (dx / d) * f; accY += (dy / d) * f; accZ += (dz / d) * f
                }
            }
            val floorY = TerrainMathV3.heightAt(a.pos.x, a.pos.z) + 0.65f
            if (a.pos.y < floorY) accY += (floorY - a.pos.y) * 3.5f
            if (a.pos.y > 2.55f) accY -= (a.pos.y - 2.55f) * 2.8f

            val flow = FlowFieldV3.sample(a.pos, timeSec)
            accX += flow.x * 0.12f
            accY += flow.y * 0.06f
            accZ += flow.z * 0.12f

            a.escape=if(hands.near(a.pos,.29f)) .68f else max(0f,a.escape-dt)
            if(a.escape>0f && i in guests)guests=guests-i
            val slot=guests.indexOf(i)
            var approach=0f
            if(slot>=0){
                val side=if(slot==0)-.36f else .36f
                val dx=eye.x+gaze.x*1.08f-side*gaze.z-a.pos.x
                val dy=eye.y+.45f*gaze.y-.09f+.07f*sin(timeSec*2f+i)-a.pos.y
                val dz=eye.z+gaze.z*1.08f+side*gaze.x-a.pos.z
                val gap=sqrt(dx*dx+dy*dy+dz*dz)
                approach=(gap*.85f).coerceIn(.08f,.83f)
                val gain=3.4f*approach/max(.01f,gap)
                accX=dx*gain-3.4f*a.vel.x
                accY=dy*gain-3.4f*a.vel.y
                accZ=dz*gain-3.4f*a.vel.z
            }
            val desiredSpd = if (a.escape>0f) 1.42f else if(slot>=0) approach else if (a.burstMode) 0.58f else 0.30f
            if(a.escape>.52f){accX=0f;accY=0f;accZ=0f;a.targetSpeed=desiredSpd}
            a.targetSpeed += (desiredSpd - a.targetSpeed) * min(1f, dt * 2.6f)

            var vx = a.vel.x + accX * dt
            var vy = (a.vel.y + accY * dt).coerceIn(-0.24f, 0.24f)
            var vz = a.vel.z + accZ * dt
            val spd = max(0.02f, sqrt(vx * vx + vy * vy + vz * vz))
            val clampedSpd = spd + (a.targetSpeed - spd) * min(1f, dt * 3.8f)
            vx = (vx / spd) * clampedSpd
            vy = (vy / spd) * clampedSpd
            vz = (vz / spd) * clampedSpd

            val waypoint=if(i in 52..57) procession(i-52,show,-figureDepth,a) else null
            if(waypoint!=null){
                vx=(waypoint.x-a.pos.x)/dt
                vy=(waypoint.y-a.pos.y)/dt
                vz=(waypoint.z-a.pos.z)/dt
            }
            a.vel = Vector3(vx, vy, vz)
            a.pos = Vector3(a.pos.x + vx * dt, a.pos.y + vy * dt, a.pos.z + vz * dt)

            val yawRad = atan2(-vz, vx)
            var dYaw = yawRad - a.lastYawRad
            while (dYaw > PI) dYaw -= (2.0 * PI).toFloat()
            while (dYaw < -PI) dYaw += (2.0 * PI).toFloat()
            a.lastYawRad = yawRad

            val targetBend = (dYaw / dt).coerceIn(-1.4f, 1.4f) * 0.62f
            a.currentTurnBend += (targetBend - a.currentTurnBend) * min(1f, dt * 4.8f)

            val targetFreq = 4.6f + min(1.45f,sqrt(vx*vx+vy*vy+vz*vz)) * 11.0f
            a.currentSwimFreq += (targetFreq - a.currentSwimFreq) * min(1f, dt * 3.2f)

            val horizSpd = max(0.01f, hypot(vx.toDouble(), vz.toDouble()).toFloat())
            val pitchDeg = (atan2(vy, horizSpd) * 180.0 / PI).toFloat().coerceIn(-16f, 16f)
            val yawDeg = (yawRad * 180.0 / PI).toFloat()
            val bankRollDeg = (-a.currentTurnBend * 13f).coerceIn(-15f, 15f)

            a.entity.components.get<TransformComponent>()?.apply {
                setPosition(a.pos)
                setQuaternion(EulerAngles(bankRollDeg, yawDeg+4f*sin(timeSec*8f+a.phase), pitchDeg).toQuat())
            }
        }
    }
}
