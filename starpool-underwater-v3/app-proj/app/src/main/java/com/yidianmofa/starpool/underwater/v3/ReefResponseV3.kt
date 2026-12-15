package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

/**
 * The juvenile shoal uses scene-local metres. The viewer is at (-rootX,-rootZ).
 * R27 translates the world, not the headset. No synthetic key events or autofocus.
 * At home the shoal centre is 5.40m away; W once ~5.21, twice ~5.02.
 */
internal class ReefResponseV3(private val log: (Long,Int,String)->Unit = { _,_,_ -> }) {
    internal enum class Mode { FEED, STARTLE, WATCH, RETURN }
    internal class Fry(
        val id:Int, val scale:Float, val hx:Float, val hy:Float, val hz:Float,
        val dx:Float, val dy:Float, val dz:Float, val arc:Float,
        val delay:Float, val dart:Float, val lag:Float
    ) {
        var x=hx; var y=hy; var z=hz
        var baseX=hx; var baseY=hy; var baseZ=hz
        var yaw=0f; var pitch=0f; var bend=0f
        var beat=id*1.42f; var frequency=4f
        var state=Mode.FEED
        var amount=0f
    }
    val fish=listOf(
        Fry(0,.87f,-1.56f,.37f,-5.12f,-.84f,-.07f,-.48f,-.10f,.00f,1.12f,.37f),
        Fry(1,.79f,-1.05f,.63f,-5.46f, .65f, .25f,-.38f,-.15f,.14f,1.04f,.00f),
        Fry(2,.83f,-1.95f,.91f,-5.47f,-.78f, .36f,-.38f, .10f,.36f,1.31f,.72f),
        Fry(3,.72f, -.87f,.135f,-5.02f, .53f, .04f,-.40f, .08f,.58f,1.19f,.19f)
    )
    private var remainder=0.0
    private var tick=0L
    val ms get()=tick*1000L/120L
    private var age=0f
    private var calm=0f
    private var homeTime=0f
    private var lastX=0f
    private var lastZ=0f
    var armed=true
        private set
    var cycle=0
        private set
    var mode=Mode.FEED
        private set
    private val step=1f/120f

    init {
        fish.forEach { f ->
            place(f,0f,0f,0f)
            val px=f.x; val pz=f.z
            place(f,step,0f,0f)
            f.yaw=atan2(pz-f.z,f.x-px)
            place(f,0f,0f,0f)
        }
    }

    fun advance(dt:Float,rootX:Float,rootZ:Float,idle:Boolean) {
        if (!dt.isFinite() || dt<=0f || !rootX.isFinite() || !rootZ.isFinite()) return
        val shift=abs(rootX-lastX)+abs(rootZ-lastZ)
        val still=idle && shift<.00001f
        lastX=rootX; lastZ=rootZ
        val x=rootX-1.40f; val z=rootZ-5.22f
        val d2=x*x+z*z
        remainder+=min(.10,dt.toDouble())*120.0
        while (remainder>=1.0) {
            remainder-=1.0
            tick++
            calm=if (still) calm+step else 0f
            if (mode==Mode.FEED) {
                if (!armed && d2>5.32f*5.32f) { armed=true; log(ms,cycle,"REARM") }
                if (armed && d2<5.14f*5.14f) {
                    armed=false; cycle++; mode=Mode.STARTLE
                    calm=0f; age=0f; homeTime=0f
                    log(ms,cycle,"ENTER")
                }
            }
            if (mode!=Mode.FEED) age+=step
            if (mode==Mode.WATCH && calm>=1.60f && age>=2.22f) {
                mode=Mode.RETURN; log(ms,cycle,"CALM")
            }
            if (mode==Mode.RETURN && still) homeTime+=step
            for (f in fish) move(f)
            if (mode==Mode.STARTLE && fish.all { it.state==Mode.WATCH }) {
                mode=Mode.WATCH; log(ms,cycle,"HOLD")
            }
            if (mode==Mode.RETURN && fish.all { it.state==Mode.FEED }) {
                mode=Mode.FEED; log(ms,cycle,"SETTLED")
            }
        }
    }

    private fun place(f:Fry,t:Float,u:Float,curve:Float) {
        // Keep feeding, even at the outer edge of the arc. The baseline is
        // the same clock and phase as a run where the viewer never moves.
        val w=t*(.82f+.053f*f.id)+f.id*1.47f
        f.baseX=f.hx+.118f*sin(w)+.026f*sin(1.51f*w)
        f.baseZ=f.hz+.073f*cos(w)+.021f*cos(.71f*w)
        f.baseY=f.hy+.056f*sin(.76f*w+.73f*f.id)
        f.x=f.baseX+f.dx*u
        f.y=f.baseY+f.dy*u+.055f*curve
        f.z=f.baseZ+f.dz*u+f.arc*curve
    }

    private fun move(f:Fry) {
        val last=f.state
        // Lead the turn before the impulse. Each fish has its own cue;
        // keep coasting on its original feeding track during the head turn.
        val launch=age-f.delay
        val inbound=homeTime-f.lag
        val out=((launch-.26f)/f.dart).coerceIn(0f,1f)
        val back=((inbound-.26f)/(2.35f+.13f*f.id)).coerceIn(0f,1f)
        f.state=when {
            mode==Mode.FEED || back>=1f || launch<=0f -> Mode.FEED
            inbound>0f -> Mode.RETURN
            out<1f -> Mode.STARTLE
            else -> Mode.WATCH
        }
        if (last!=f.state) log(ms,cycle,"fish"+f.id+":"+f.state)
        // Early impulse with long glide. Inbound curve bends the other way.
        val tail=1f-out
        val u=if(mode==Mode.FEED) 0f else if(back>0f) 1f-back*back*(3f-2f*back)
              else 1f-tail*tail*tail*(1f+3f*out)
        val arc=4f*u*(1f-u)*(if(back>0f) -.68f else 1f)
        val x=f.x;val y=f.y;val z=f.z
        place(f,tick/120f,u,arc)
        val dx=f.x-x; val dy=f.y-y; val dz=f.z-z
        val v=sqrt(dx*dx+dz*dz)*120f
        val aim=when {
            f.state==Mode.STARTLE && launch<.315f -> atan2(-f.dz-4f*f.arc,f.dx)
            f.state==Mode.RETURN && inbound<.41f -> atan2(f.dz+2.72f*f.arc,-f.dx)
            else -> atan2(-dz,dx)
        }
        val delta=aim-f.yaw
        val speed=if(f.state==Mode.STARTLE || (f.state==Mode.RETURN && inbound<.46f)) 6.2f else 3.2f
        val turn=if(v>.018f || f.state==Mode.STARTLE || f.state==Mode.RETURN) (atan2(sin(delta),cos(delta))*14f).coerceIn(-speed,speed) else 0f
        f.yaw+=turn*step
        f.pitch+=(atan2(dy*120f,max(v,.14f)).coerceIn(-.43f,.43f)-f.pitch)*step*7f
        f.bend+=(turn*.142f-f.bend)*step*10f
        f.frequency+=(3.1f+min(12f,v*8.4f)+.5f*abs(turn)-f.frequency)*step*11f
        f.beat=(f.beat+f.frequency*step)%6.2831855f
        f.amount=u
    }
}
