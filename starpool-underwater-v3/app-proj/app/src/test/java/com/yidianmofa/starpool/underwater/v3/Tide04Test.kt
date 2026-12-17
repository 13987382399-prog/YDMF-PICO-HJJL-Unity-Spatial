package com.yidianmofa.starpool.underwater.v3
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class Tide04Test {
    @Test fun singleGestureIsOneStroke() {
        val g=Stroke04()
        g.down(100f,340f)
        assertEquals(1,g.up(110f,80f,2f,1000L))
        assertEquals(0,g.up(110f,80f,2f,1000L))
        g.down(100f,340f)
        assertEquals(0,g.up(400f,300f,1f,1300L))
        g.down(100f,340f); g.cancel()
        assertEquals(0,g.up(110f,80f,1f,1600L))
        assertEquals(0,g.scroll(.04f,1f,2000L))
        assertEquals(1,g.scroll(.65f,0f,2050L))
        repeat(28){ assertEquals(0,g.scroll(.7f,0f,2060L+it*30)) }
        assertEquals(-1,g.scroll(-.5f,0f,3500L))
    }
    @Test fun guideOnlyLeadsForwardThenWaitsAndRearms() {
        val sim=Tide04()
        repeat(90){sim.advance(.01f,.6f,0f,0f)}
        assertEquals(0,sim.cues)
        assertEquals(-9.22f,sim.guideZ,.001f)
        repeat(45){sim.advance(.01f,.6f,.009f*it,.6f)}
        assertTrue(sim.flight>.41f)
        assertTrue(sim.guideZ+.405f< -9.46f)
        repeat(480){sim.advance(.01f,.6f,.6f,.6f)}
        assertEquals(1,sim.cues)
        assertEquals(.6f,sim.flight,.002f)
        repeat(200){sim.advance(.01f,.6f,.6f,0f)}
        assertEquals(1,sim.cues)
        repeat(240){sim.advance(.01f,.6f,0f,0f)}
        assertTrue(sim.flight<.002f)
        repeat(540){sim.advance(.01f,.6f,min(4.2f,.009f*it),4.2f)}
        assertEquals(2,sim.cues)
        repeat(500){sim.advance(.01f,.6f,4.2f,4.2f)}
        assertEquals(4.2f,sim.flight,.002f)
        assertEquals(2,sim.cues)
    }
    @Test fun startleIsLocalStaggeredAndCanRecover() {
        var minEye=10f; var minPair=10f
        for (side in listOf(-.6f,0f,.6f)) for (wait in listOf(0,200,545,950)){
            val s=Tide04()
            val starts=ArrayList<Int>()
            repeat(wait){s.advance(.01f,side,0f,0f)}
            repeat(1250){k->
                val d=min(4.2f,k*.009f)
                s.advance(.01f,side,d,4.2f)
                for (a in s.fish) {
                    if(a.response>0f && a.response<.012f) starts.add(k)
                    val r=sqrt((a.x+side).pow(2)+(a.y-1.63f-.115f*d).pow(2)+(a.z+d).pow(2))
                    minEye=min(minEye,r)
                    for (i in 0 until a.i) {
                        val b=s.fish[i]
                        minPair=min(minPair,sqrt((a.x-b.x).pow(2)+(a.y-b.y).pow(2)+(a.z-b.z).pow(2)))
                    }
                }
            }
            assertTrue(starts.size>=3)
            assertTrue(starts.last()-starts.first()>30)
            assertTrue(s.fish.all{it.turnCount<=1 && it.response<0f})
            assertTrue(s.fish.filter{it.back}.all{it.turnCount==0})
            repeat(640){s.advance(.01f,0f,max(0f,4.2f-.009f*it),0f)}
            assertTrue(s.fish.all{it.armed})
            repeat(470){s.advance(.01f,0f,min(4.2f,it*.009f),4.2f)}
            assertTrue(s.fish.any{it.turnCount==2})
        }
        println("minEye=$minEye minPair=$minPair")
        assertTrue(minEye>1.18f)
        assertTrue(minPair>.195f)
    }
    @Test fun coordinatedTurningAndTailBeats() {
        val s=Tide04()
        var glide=0; var power=0; var bank=0; var forward=0; var moving=0
        repeat(1600) {
            val f=s.fish[4]
            val beat=f.beat
            s.advance(.01f,0f,0f,0f)
            assertEquals(.01f*f.hz,(f.beat-beat+6.2831853f)%6.2831853f,.00001f)
            if(f.hz<4.5f) glide++
            if(f.hz>8f) power++
            if(abs(f.bend)>.35f) bank++
            if(f.vx*f.vx+f.vz*f.vz>.025f){
                moving++
                if(cos(f.yaw)*f.vx-sin(f.yaw)*f.vz>0f) forward++
            }
        }
        println("glide=$glide power=$power turns=$bank alignment=$forward/$moving")
        assertTrue(glide>20 && power>20 && bank>10 && forward>.90f*moving)
    }
    @Test fun boundedGasAndNumericalSafety() {
        val s=Tide04()
        val first=s.bubbles[0]
        s.advance(Float.NaN,0f,0f,0f); s.advance(-1f,0f,0f,0f)
        assertEquals(0f,s.clock,0f)
        var minCount=6; var maxCount=0
        repeat(7200) {
            s.advance(1f/60f,0f,0f,0f)
            var n=0
            for(b in s.bubbles){
                assertTrue(b.radius in 0f..0.016f)
                if(b.radius>.001f) n++
                assertTrue(b.y in .46f..3.66f)
                assertTrue(b.z in -6.1f..-4.8f)
            }
            minCount=min(n,minCount); maxCount=max(n,maxCount)
            assertTrue(s.fish.all{it.y.isFinite() && it.beat>=0f && it.beat<6.283186f})
        }
        println("bubbles=$minCount..$maxCount")
        assertTrue(maxCount in 3..6 && minCount<=2)
        assertSame(first,s.bubbles[0])
        assertEquals(0,s.fish.sumOf{it.turnCount})
    }
}
