package com.yidianmofa.starpool.underwater.v3

import kotlin.math.abs

/** Gesture classifier; called only for a foreground, active dive. */
internal class Stroke04 {
    private var x=0f; private var y=0f; private var tracking=false
    private var last=-5000L; private var rest=-5000L
    private var sum=0f; private var fired=false
    fun down(x:Float,y:Float){ this.x=x; this.y=y; tracking=true }
    fun cancel(){ tracking=false }
    fun up(x:Float,y:Float,scale:Float,ms:Long):Int {
        if (!tracking) return 0
        cancel()
        val dy=this.y-y
        if (!dy.isFinite() || !x.isFinite() || !scale.isFinite() ||
            abs(dy)<48f*scale.coerceAtLeast(1f) || abs(dy)<1.6f*abs(x-this.x) || ms-last<220) return 0
        last=ms
        return if(dy>0f) 1 else -1
    }
    fun scroll(v:Float,h:Float,ms:Long):Int {
        if (!v.isFinite() || !h.isFinite() || abs(v)<=abs(h)*1.6f) return 0
        if(ms-rest>185) { sum=0f; fired=false }
        rest=ms
        if(fired || ms-last<240) return 0
        sum+=v
        if(abs(sum)<.38f) return 0
        last=ms; fired=true
        return if(sum>0f) 1 else -1
    }
}
