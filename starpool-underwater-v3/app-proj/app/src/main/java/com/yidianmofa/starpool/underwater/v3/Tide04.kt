package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

private const val TAU = 6.2831853f
private fun saturate(t: Float) = t.coerceIn(0f, 1f)
private fun ease(t: Float): Float { val u=saturate(t); return u*u*(3f-2f*u) }
private fun sq(t: Float) = t*t

/** Stage metres. 14 silver fish over the shoulder; four small ones make a slower
 * counterpass in open water. Motion never alters the headset pose or advances the user. */
internal class Tide04 {
    class Fish(val i:Int, val bx:Float, val by:Float, val bz:Float) {
        val back=i>=14
        val seed=i*2.399963f
        val scale=(if (back) .71f else .88f) + .29f*(i*31%13)/13f
        var x=bx; var y=by; var z=bz
        var vx=0f; var vy=0f; var vz=0f
        var yaw=if (back) 3.14159f else .14f
        var pitch=-.13f; var bank=0f
        var beat=seed%TAU; var hz=4f; var bend=0f
        var response=-1f; var armed=true; var flee=1f
        var turnCount=0
        var targetX=x; var targetY=y; var targetZ=z
        var pushX=0f; var pushY=0f; var pushZ=0f
    }

    val fish = arrayOf(
        Fish(0,-3.54f,3.38f,-6.76f),Fish(1,-3.73f,3.08f,-6.31f),
        Fish(2,-2.94f,3.12f,-6.94f),Fish(3,-2.78f,2.87f,-6.02f),
        Fish(4,-3.38f,2.94f,-7.18f),Fish(5,-3.02f,2.64f,-6.50f),
        Fish(6,-2.41f,2.67f,-6.81f),Fish(7,-2.31f,2.37f,-5.76f),
        Fish(8,-1.86f,2.85f,-6.47f),Fish(9,-1.98f,2.37f,-6.22f),
        Fish(10,-1.48f,2.44f,-6.94f),Fish(11,-1.17f,2.15f,-5.52f),
        Fish(12,-.59f,1.96f,-6.36f),Fish(13,-.26f,1.71f,-5.42f),
        Fish(14,5.47f,2.51f,-10.58f),Fish(15,5.98f,2.68f,-10.25f),
        Fish(16,6.34f,2.44f,-10.89f),Fish(17,6.65f,2.8f,-10.47f)
    )
    class Bubble { var x=0f; var y=0f; var z=0f; var radius=0f }
    val bubbles=Array(6){Bubble()}
    var clock=0f; private set
    var guideX=1.042f; private set
    var guideY=1.99f; private set
    var guideZ=-9.22f; private set
    var cues=0; private set
    var flight=0f; private set
    private var lastGoal=0f
    private var wake=0f
    private var guideVelocity=0f
    private var lastDepth=0f
    private var lastSide=0f

    fun advance(dt:Float, side:Float, depth:Float, goal:Float) {
        if (!dt.isFinite() || !side.isFinite() || !depth.isFinite() || !goal.isFinite() || dt<=0f) return
        // Clamps resume spikes. Bound integration error at low simulator cadence.
        val elapsed=min(.12f,dt)
        val n=ceil(elapsed*60f).toInt().coerceIn(1,8)
        val h=elapsed/n
        if (goal>lastGoal+.02f && goal>depth) { cues++; wake=1.55f }
        if (goal<lastGoal-.02f) wake=0f
        lastGoal=goal
        for (k in 1..n) {
            clock+=h
            val u=k.toFloat()/n
            val d=lastDepth+(depth-lastDepth)*u
            val px=-(lastSide+(side-lastSide)*u)
            val py=1.63f+.115f*d
            guide(h,d,goal)
            for (f in fish) plan(f,d,px,py,h)
            separate()
            for (f in fish) steer(f,h)
        }
        lastDepth=depth; lastSide=side
        gas()
    }

    private fun guide(h:Float,d:Float,goal:Float) {
        // The orb uses the requested stroke before the swimmer reaches it, then waits.
        // It moves out over the right-hand drop instead of receding on the optical axis.
        val anticipation=ease(wake/.94f)
        val aim=(d+max(0f,goal-d).coerceAtMost(.48f)+.62f*anticipation).coerceIn(0f,4.82f)
        wake=max(0f,wake-h)
        guideVelocity=(guideVelocity+(aim-flight)*37f*h)/(1f+11.9f*h)
        guideVelocity=guideVelocity.coerceIn(-1.2f,1.8f)
        if (goal<d-.01f && wake==0f) guideVelocity=min(0f,guideVelocity)
        flight=(flight+h*guideVelocity).coerceIn(0f,4.82f)
        val a=flight
        guideX=1.042f+.445f*a+.27f*sin(.91f*a)+.044f*sin(.84f*clock)
        guideY=1.99f+.26f*ease(a/2.3f)-.68f*ease((a-2.12f)/2.6f)+
            .042f*sin(1.15f*clock)+.052f*anticipation
        guideZ=-9.22f-1.33f*a
    }

    private fun plan(f:Fish,d:Float,px:Float,py:Float,h:Float) {
        val q=f.seed
        val lag=(13-f.i)*.044f+.096f*sin(q)
        val angle=if (f.back) .298f*clock+.13f*(f.i-14) else
            .52f*clock-lag+.11f*sin(1.85f*clock+q)+.09f*sin(.68f*clock+q)
        val dx=if (f.back) -3.18f*sin(angle) else .86f*sin(angle)+.12f*sin(clock*.85f+q)
        f.targetX=f.bx+dx
        f.targetZ=f.bz+(if (f.back) .71f else .39f)*cos(angle)+.095f*sin(q+clock*.91f)
        f.targetY=f.by-(if(f.back) .06f else .17f)*dx+.086f*sin(angle*2f+q)
        val dist2=sq(f.x-px)+sq(f.y-py)+sq(f.z+d)
        val range=3.95f+.21f*sin(q)
        // A frontal approach initiates a startle; do not loop it as the swimmer waits.
        val approaching=d>lastDepth+.00001f || abs(px+lastSide)>.00001f
        if (approaching && !f.back && f.armed && d>.2f && dist2<range*range) {
            f.armed=false; f.response=0f; f.turnCount++
            f.flee=if (f.x<px-.11f || (abs(f.x-px)<.11f && f.i%2==1)) -1f else 1f
        }
        if (f.response>=0f) {
            f.response+=h
            val age=f.response-.035f-.17f*(.5f+.5f*cos(q))
            val burst=ease(age/(.88f+.13f*sin(q)))*(1f-ease((age-1.26f)/3.64f))
            f.targetX+=f.flee*burst*(.89f+.24f*cos(q))
            f.targetY+=burst*(.24f+.21f*sin(q))
            f.targetZ-=burst*(.81f+.24f*sin(q))
            if(age>4.91f) f.response=-1f
        }
        if(!f.armed && f.response<0f && d<1.55f && dist2>sq(range+.40f)) f.armed=true
        // Centreline ahead of the eye stays open even after the startle has settled.
        val near=ease((2.95f-abs(f.targetZ+d))/1.85f)
        val side=if (f.bx<-.4f) -1f else 1f
        f.targetX+=near*.65f*side
        f.targetZ-=near*.5f
        // The descending ledge rises to the left, with a higher lip in deep water.
        val lip=1.60f-.18f*f.targetX+.15f*(-f.targetZ-8f)
        f.targetY=max(f.targetY, lip+.29f)
        f.pushX=0f; f.pushY=0f; f.pushZ=0f
    }

    private fun separate() {
        for (i in fish.indices) for(j in i+1 until fish.size) {
            val a=fish[i]; val b=fish[j]
            val dx=a.x-b.x; val dy=a.y-b.y; val dz=a.z-b.z
            val ds=dx*dx+dy*dy+dz*dz
            if(ds>=.54f*.54f) continue
            val r=sqrt(max(.00001f,ds))
            val k=(.54f-r)/r*1.87f
            a.pushX+=dx*k; a.pushY+=dy*k; a.pushZ+=dz*k
            b.pushX-=dx*k; b.pushY-=dy*k; b.pushZ-=dz*k
        }
    }

    private fun steer(f:Fish,h:Float) {
        val quick=f.response in 0f..1.53f
        val gain=if(quick) 6.1f else 4.5f
        val ux=(f.targetX-f.x+f.pushX)*gain
        val uy=(f.targetY-f.y+f.pushY)*gain
        val uz=(f.targetZ-f.z+f.pushZ)*gain
        val limit=if (quick) 2.38f else 1.18f
        val s=min(1f,limit/max(.01f,sqrt(ux*ux+uy*uy+uz*uz)))
        val accel=h*(if(quick) 12f else 8f)
        f.vx+=(s*ux-f.vx)*accel
        f.vy+=(s*uy-f.vy)*accel
        f.vz+=(s*uz-f.vz)*accel
        val v=sqrt(f.vx*f.vx+f.vz*f.vz)
        val heading=atan2(-f.vz,f.vx)
        val da=atan2(sin(heading-f.yaw),cos(heading-f.yaw))
        val turn=if(v>.028f) (da*13f).coerceIn(-6.3f,6.3f) else 0f
        f.yaw+=turn*h
        f.pitch+=(atan2(f.vy,max(.16f,v)).coerceIn(-.45f,.45f)-f.pitch)*h*8.4f
        f.bend+=(turn*.151f-f.bend)*h*9f
        f.bank=-f.bend*19f
        val effort=saturate((v-.12f)/.67f)
        f.hz+=(3.2f+effort*8.8f+abs(f.bend)*1.7f+.5f*sin(f.seed)-f.hz)*h*8f
        f.beat=(f.beat+f.hz*h)%TAU
        // Trim translation during the high-curvature part of a turn.
        val trim=.37f+.63f*max(0f,cos(da))
        f.x+=f.vx*h*trim; f.y+=f.vy*h; f.z+=f.vz*h*trim
    }

    private fun gas() {
        for (i in bubbles.indices) {
            val b=bubbles[i]; val first=i<3; val j=i%3
            val age=(clock+(if(first) 1.8f else 4.43f)+j*.59f)%(if(first) 7.5f else 9.2f)
            val u=saturate(age/(4.35f+.40f*j))
            val q=i*1.91f
            b.radius=(.0095f+.0031f*j)*ease(u/.12f)*ease((1f-u)/.14f)
            b.x=(if(first) 1.89f else -.98f)+.16f*u+.038f*sin(3.57f*age+q)+.058f*j
            b.z=(if(first) -5.66f else -4.91f)-.09f*j-.091f*u+.026f*sin(4.02f*age+q)
            b.y=(if(first) .48f else 1.27f)+u*(2.13f+.11f*j)
        }
    }
}
