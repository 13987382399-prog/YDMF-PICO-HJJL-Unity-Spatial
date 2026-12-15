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

internal class Refuge07 {
    private class Rig(val tr:TransformComponent,val mat:ShaderGraphMaterial)
    private val rigs=ArrayList<Rig>(3)
    private var run=Runlet07()
    private var last=0f
    suspend fun spawn(add:(Entity)->Unit,bundle:AssetBundle) {
        run=Runlet07();rigs.clear();last=0f
        val plant=ShaderGraphMaterial.loadFromAssetBundle(bundle,WorldSeedV3.MAT_SEAGRASS).apply {
            setCullingMode(MaterialCullingMode.NONE)
            setParameter("causticsEnabled",1f)
        }
        for(part in listOf("s03_refuge","s03_fan")){
            val e=withContext(Dispatchers.IO){ Entity.load("asset://models/"+part+".glb") }
            applyMaterialTreeV3(e,plant);add(e)
        }
        for(f in run.shoal) {
            val mat=ShaderGraphMaterial.loadFromAssetBundle(bundle,WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE); setParameter("causticsEnabled",1f)
            }
            val e=withContext(Dispatchers.IO){Entity.load("asset://models/v3_reef_silver.glb")}
            applyMaterialTreeV3(e,mat)
            val tr=checkNotNull(e.components.get<TransformComponent>())
            val k=.74f-.073f*f.n
            tr.setScaleVector(Vector3(k,k*.61f,k*.73f))
            rigs.add(Rig(tr,mat));add(e)
        }
        update(0f,0f)
        Log.i("Sea03","LEE07 ready: Eelgrass_Current=3,SeaFan_Motion=2,Seahorse_Motion=1,fry="+rigs.size)
    }
    fun update(t:Float,depth:Float){
        if(!t.isFinite())return
        val state=run.phase
        run.update(t-last,depth);last=t
        if(run.phase!=state)Log.i("Sea03","LEE07 "+run.phase+" stroke="+run.entries+" depth="+depth+" t="+t)
        for(i in rigs.indices){
            val r=rigs[i];val f=run.shoal[i]
            r.tr.setPosition(Vector3(f.x,f.y,f.z))
            r.tr.setQuaternion(EulerAngles(f.bend*6.5f,57.29578f*f.yaw,57.29578f*f.pitch).toQuat())
            r.mat.setParameter("phase",-1f-f.beat);r.mat.setParameter("turnBend",f.bend)
            r.mat.setParameter("swimFreq",f.frequency)
        }
    }
}

