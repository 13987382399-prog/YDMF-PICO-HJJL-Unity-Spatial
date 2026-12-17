package com.yidianmofa.starpool.underwater.v3
import org.junit.Assert.*
import org.junit.Test
class Sea03Test {
 @Test fun checkEveryLandingAndReturn() {
  for(w in 0..9)for(a in -4..4){
   val s=SwimStepV3(true)
   repeat(w){s.step(0,1)}
   repeat(kotlin.math.abs(a)){s.step(if(a<0)-1 else 1,0)}
   repeat(650){s.advance(.010f)}
   assertTrue(s.idle);assertEquals(w.coerceAtMost(7)*.6f,s.z,.0001f)
   s.home()
   repeat(650){s.advance(.010f)}
   assertTrue(s.idle);assertEquals(0f,s.z,.0001f);assertEquals(0f,s.x,.0001f)
  }
 }
}
