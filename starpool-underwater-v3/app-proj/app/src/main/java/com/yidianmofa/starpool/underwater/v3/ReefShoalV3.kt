package com.yidianmofa.starpool.underwater.v3

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Separate small shoal; the ten open-water fish retain their RNG and integrator. */
internal class ReefShoalV3 {
    private val sim=ReefResponseV3 { ms,n,name -> Log.i("ReefShallows","event,"+ms+","+n+","+name) }
    private class Rig(val tr:TransformComponent,val mat:ShaderGraphMaterial)
    private val rigs=ArrayList<Rig>(4)
    private var nextLog=0L
    suspend fun spawn(add:(Entity)->Unit,bundle:AssetBundle) {
        rigs.clear()
        for(f in sim.fish) {
            val mat=ShaderGraphMaterial.loadFromAssetBundle(bundle,WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("causticsEnabled",1f)
            }
            val e=withContext(Dispatchers.IO) { Entity.load("asset://models/v3_reef_silver.glb") }
            applyMaterialTreeV3(e,mat)
            val tr=checkNotNull(e.components.get<TransformComponent>())
            tr.setScaleVector(Vector3(f.scale,f.scale,f.scale))
            val r=Rig(tr,mat)
            rigs.add(r);pose(r,f);add(e)
        }
        Log.i("ReefShallows","loaded,count="+rigs.size)
    }
    fun update(dt:Float,swim:SwimStepV3) {
        sim.advance(dt,swim.x,swim.z,swim.idle)
        val log=sim.ms<=30000L && sim.ms>=nextLog
        if (log) nextLog+=80L
        for(i in rigs.indices) {
            val f=sim.fish[i]
            pose(rigs[i],f)
            if(log) Log.d("ReefShallows","sample,"+sim.ms+","+i+","+f.x+","+f.y+","+f.z+","+
                swim.x+","+swim.z+","+f.state+","+f.baseX+","+f.baseY+","+f.baseZ)
        }
    }
    private fun pose(r:Rig,f:ReefResponseV3.Fry) {
        r.tr.setPosition(Vector3(f.x,f.y,f.z))
        r.tr.setQuaternion(EulerAngles(-f.bend*18f,f.yaw*57.29578f,f.pitch*57.29578f).toQuat())
        r.mat.setParameter("phase",-1f-f.beat)
        r.mat.setParameter("turnBend",f.bend)
        r.mat.setParameter("swimFreq",f.frequency)
    }
}
