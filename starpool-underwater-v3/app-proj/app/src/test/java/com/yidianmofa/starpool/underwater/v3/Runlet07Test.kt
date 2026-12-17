package com.yidianmofa.starpool.underwater.v3
import org.junit.Assert.*
import org.junit.Test
class Runlet07Test {
 @Test fun shortSpurPreservesNorthAndCanReturn(){
  for(count in 0..10) {
   val s=SwimStepV3(true);repeat(count){s.step(0,-1)};repeat(300){s.advance(.02f)}
   assertEquals(-.6f*count.coerceAtMost(3),s.z,.00001f)
   repeat(count.coerceAtMost(3)){s.step(0,1)};repeat(300){s.advance(.02f)}
   assertTrue(s.idle);assertEquals(0f,s.z,.00001f)
   repeat(10){s.step(0,1)};repeat(400){s.advance(.02f)};assertEquals(4.2f,s.z,.00001f)
  }
 }
 @Test fun rearmOnlyAfterComingBack(){
  for(dt in listOf(.01f,.025f,.05f,.095f)){
   val r=Runlet07();val states=linkedSetOf<String>();r.update(0f,0f)
   repeat(2){round->
    repeat((9f/dt).toInt()){
     r.update(dt,-1.8f);states.add(r.phase)
     for(f in r.shoal){
      assertTrue(f.x in .19f..1.72f);assertTrue(f.y in .69f..1.91f);assertTrue(f.z in 4.0f..5.3f)
      assertTrue(f.yaw.isFinite())
     }
    }
    assertEquals(round+1,r.entries)
    assertEquals("SETTLE",r.phase);r.update(dt,0f);assertEquals("REST",r.phase)
   }
   assertEquals(listOf("RETREAT","SHELTER","RECROSS","SETTLE"),states.toList())
  }
 }
}

