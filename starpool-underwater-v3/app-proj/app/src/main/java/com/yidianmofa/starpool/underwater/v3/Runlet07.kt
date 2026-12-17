package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*

/** Perched juvenile school on the lee side. Sliding state only; no camera references. */
internal class Runlet07 {
    class Fry(val n:Int) {
        var x=0f;var y=0f;var z=0f
        var beat=1.03f+n*1.84f;var yaw=-3.14159f
        var pitch=0f;var bend=0f;var frequency=3f
    }
    val shoal=Array(3){Fry(it)}
    private var elapsed=0f
    private var reaction=-1f
    private var armed=true
    var entries=0;private set
    var phase="REST";private set
    private fun ramp(t:Float):Float { val r=t.coerceIn(0f,1f);return r*r*(3f-2f*r) }
    fun update(delta:Float,depth:Float) {
        if (!delta.isFinite() || !depth.isFinite() || delta<0f)return
        val h=min(.1f,delta);elapsed+=h
        val now=elapsed
        if(armed && depth<=-.51f){
            armed=false;reaction=0f;entries++
        }
        if(reaction>=0f) reaction+=h
        phase=when{
            reaction<0f->"REST"
            reaction<1.25f->"RETREAT"
            reaction<2.73f->"SHELTER"
            reaction<5.56f->"RECROSS"
            else->"SETTLE"
        }
        if(!armed && reaction>5.6f && depth>=-.08f){ armed=true;reaction=-1f;phase="REST" }
        for (f in shoal) {
            val n=f.n;val shift=n*.19f; val a=now*(.57f+.066f*n)+n*.61f
            val age=reaction-shift
            val dart=ramp(age/.99f)
            val returnSwim=ramp((age-2.54f)/2.47f)
            val press=dart*(1f-returnSwim)
            val trail=sin(returnSwim*3.141593f)
            val stay=.94f+.155f*cos(a)-.246f*n
            val dx=(stay+(1.28f+.145f*n-stay)*press+.328f*trail)-f.x
            val dz=4.48f+.13f*sin(a)+.267f*n-.18f*press-.073f*trail-f.z
            val dy=1.48f-.125f*n+.076f*sin(1.63f*a+.9f*n)-press*(.558f-.071f*n)+trail*.169f-f.y
            f.x+=dx;f.y+=dy;f.z+=dz
            val speed=if(h>0f) hypot(dx,dz)/h else 0f
            val desired=atan2(-dz,dx)
            val turn=atan2(sin(desired-f.yaw),cos(desired-f.yaw))
            val factor=if(press>.012f)5.1f else 2.71f
            f.yaw+=turn.coerceIn(-h*factor,h*factor)
            f.bend=turn.coerceIn(-.76f,.76f)
            f.pitch+=((atan2(dy,.087f*h+abs(dx)+abs(dz))).coerceIn(-.38f,.31f)-f.pitch)*min(1f,h*6.2f)
            f.frequency=2.4f+min(9f,speed*10f)+.66f*(1f+sin(a*4.03f+f.n))
            f.beat=(f.beat+h*f.frequency)%6.283185f
        }
    }
}

