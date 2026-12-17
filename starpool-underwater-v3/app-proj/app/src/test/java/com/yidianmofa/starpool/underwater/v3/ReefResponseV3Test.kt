package com.yidianmofa.starpool.underwater.v3

import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test

class ReefResponseV3Test {
    private class Run {
        val world=SwimStepV3()
        val events=mutableListOf<Triple<Long,Int,String>>()
        val sim=ReefResponseV3 {ms,c,name->events.add(Triple(ms,c,name))}
        fun frames(n:Int) = repeat(n) { world.advance(1f/120);sim.advance(1f/120,world.x,world.z,world.idle) }
    }
    @Test fun approachAndHold() {
        val r=Run()
        r.frames(360);assertEquals(0,r.sim.cycle)
        r.world.step(0,1);r.frames(480);assertEquals(0,r.sim.cycle)
        r.world.step(0,1);r.frames(110)
        assertEquals(1,r.sim.cycle)
        assertTrue(r.sim.fish[0].amount>r.sim.fish[3].amount)
        val starts=r.events.filter { it.third.endsWith(":STARTLE") }.map { it.first }
        assertEquals(4,starts.size)
        assertTrue(starts.zipWithNext().all { it.second-it.first>=110 })
        r.frames(170);assertEquals(ReefResponseV3.Mode.WATCH,r.sim.mode)
        r.frames(1200);assertEquals(ReefResponseV3.Mode.FEED,r.sim.mode)
        assertTrue(r.sim.fish.all { it.x==it.baseX && it.y==it.baseY && it.z==it.baseZ })
        r.world.step(0,1)
        repeat(8){r.world.step(0,1);r.frames(60)}
        assertEquals(1,r.sim.cycle)
        r.world.step(0,-1);r.world.step(0,-1);r.frames(360)
        assertFalse(r.sim.armed)
        r.world.step(0,1);r.frames(360);assertEquals(1,r.sim.cycle)
        r.world.home();r.frames(180);assertTrue(r.sim.armed)
        repeat(2){r.world.step(-1,0)}
        r.world.step(0,1);r.frames(180);assertEquals(2,r.sim.cycle)
    }
    @Test fun waitForStillAndReturnWithoutSnap() {
        val r=Run();repeat(3){r.world.step(0,1)}
        repeat(12){k->r.world.step(if(k%2==0) -1 else 1,0);r.frames(75)}
        assertEquals(ReefResponseV3.Mode.WATCH,r.sim.mode)
        assertTrue(r.sim.fish.all{it.amount>.99f})
        r.frames(420);assertEquals(ReefResponseV3.Mode.RETURN,r.sim.mode)
        val held=r.sim.fish.map{it.amount}
        r.world.home();r.frames(20)
        assertEquals(held,r.sim.fish.map{it.amount})
        r.frames(800);assertEquals(ReefResponseV3.Mode.FEED,r.sim.mode)
        assertTrue(r.sim.armed)
        assertEquals(1,r.events.count { it.third=="SETTLED" })
    }
    @Test fun replayContinuityAndFrustum() {
        val r=Run();var minGap=99f;var maxSpeed=0f;var minY=99f;var maxNdc=0f;var minDepth=99f
        repeat(24000){tick->
            if(tick%1400==0)repeat(3){r.world.step(-1,1)}
            if(tick%1400==600)repeat(6){r.world.step(1,0)}
            if(tick%1400==940)r.world.home()
            val xyz=r.sim.fish.map{listOf(it.x,it.y,it.z,it.yaw,it.scale)}
            r.frames(1)
            val fs=r.sim.fish
            for ((i,f) in fs.withIndex()) {
                val (x,y,z,yaw,scale)=xyz[i]
                val rate=sqrt((x-f.x).pow(2)+(y-f.y).pow(2)+(z-f.z).pow(2))*120f
                maxSpeed=max(maxSpeed,rate)
                assertTrue(abs(yaw-f.yaw)<.054f)
                assertEquals(scale,f.scale,0f)
                minY=min(minY,f.y)
                val depth= -f.z-.6f-.21f
                minDepth=min(minDepth,depth)
                maxNdc=max(maxNdc,max((abs(f.x)+.6f+.21f)*1.299038f/depth,(abs(f.y-1.6f)+.21f)*1.732051f/depth))
                for (j in 0 until i) {
                    val g=fs[j]
                    val dist=sqrt((g.x-f.x).pow(2)+(g.y-f.y).pow(2)+(g.z-f.z).pow(2))
                    minGap=min(minGap,dist)
                }
            }
        }
        println("SAFETY minGap="+minGap+" maxSpeed="+maxSpeed+" minY="+minY+" maxNdc="+maxNdc+" minDepth="+minDepth)
        assertTrue(minGap>.34f && maxSpeed<2.6f && minY>0f && maxNdc<1f && minDepth>3.9f)
    }
    @Test fun deterministicWhenStillAtDifferentRatesAndBadDt() {
        val all=listOf(30,60,72,90,120).map{hz->
            val s=ReefResponseV3()
            for(dt in listOf(0f,Float.NaN,-2f,Float.POSITIVE_INFINITY))s.advance(dt,0f,.6f,true)
            assertEquals(0L,s.ms)
            repeat(hz*4){s.advance(1f/hz,0f,.6f,true)}
            s.fish.map{listOf(it.x,it.y,it.z,it.yaw,it.beat,it.amount)}
        }
        for(v in all)assertEquals(all[0],v)
    }
}
