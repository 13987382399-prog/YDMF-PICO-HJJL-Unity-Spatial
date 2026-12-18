package com.yidianmofa.starpool.underwater.v3

import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The simulation is JVM-testable and separate from asset and ECS bindings. */
internal class SilverRun03 {
    private class Rig(val tr:TransformComponent, val mat:ShaderGraphMaterial)
    private val rigs=ArrayList<Rig>(18)
    private val bubbles=ArrayList<TransformComponent>(6)
    private lateinit var lure:TransformComponent
    private var wispTr:TransformComponent? = null
    private var sim=Tide04()
    private val cadence = ShoalCadence(sim.fish.size)
    private var last=0f
    private var logAt=0f
    private var logsLeft=0

    suspend fun spawn(add:(Entity)->Unit,bundle:AssetBundle) {
        sim=Tide04(); rigs.clear(); bubbles.clear(); last=0f
        for(f in sim.fish){
            val mat=ShaderGraphMaterial.loadFromAssetBundle(bundle,WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("causticsEnabled",1f)
            }
            val e=withContext(Dispatchers.IO){ Entity.load("asset://models/v3_reef_silver.glb") }
            applyMaterialTreeV3(e,mat)
            val tr=checkNotNull(e.components.get<TransformComponent>())
            val k=f.scale
            tr.setScaleVector(Vector3(k*1.13f,k*.65f,k*.76f))
            rigs.add(Rig(tr,mat)); add(e)
        }
        val mat=ShaderGraphMaterial.loadFromAssetBundle(bundle,WorldSeedV3.MAT_GOD_RAYS).apply {
            setBlendingMode(BlendingMode.ADD)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
        }
        suspend fun beacon(path:String):TransformComponent {
            val e=withContext(Dispatchers.IO){ Entity.load(path) }
            applyMaterialTreeV3(e,mat)
            val tr=checkNotNull(e.components.get<TransformComponent>())
            if(path.endsWith("gas.glb")) tr.setScaleVector(Vector3(.00001f,.00001f,.00001f))
            else tr.setPosition(Vector3(sim.guideX,sim.guideY,sim.guideZ))
            add(e)
            return tr
        }
        lure=beacon("asset://models/s03_lure.glb")
        val wispEnt=withContext(Dispatchers.IO){ Entity.load("asset://models/s03_wisp.glb") }
        applyMaterialTreeV3(wispEnt,mat)
        wispTr=wispEnt.components.get<TransformComponent>()?.apply { setPosition(Vector3(0f,0f,0f)) }
        add(wispEnt)
        Log.i("Sea03","Wisp ready: deep=1")
        repeat(sim.bubbles.size){ bubbles.add(beacon("asset://models/s03_gas.glb")) }
        update(0f,SwimStepV3())
        Log.i("Sea03","ready,fish="+rigs.size)
        Log.i("Sea03","V4 ready,bubbles="+bubbles.size+",guide=1")
    }

    fun update(t:Float,s:SwimStepV3){
        if (!t.isFinite()) return
        val old=sim.cues
        sim.advance(t-last,s.sceneX,s.z,s.targetZ)
        last=t
        if (sim.cues!=old){ logAt=t; logsLeft=6 }
        if (logsLeft>0 && t>=logAt) {
            logAt=t+.48f; logsLeft--
            Log.i("Sea03","guide cue="+sim.cues+" t="+t+" swimmer="+s.z+" local="+
                sim.guideX+","+sim.guideY+","+sim.guideZ+" alert="+sim.fish.count{it.response>=0f}+
                " passes="+sim.fish.sumOf{it.turnCount})
        }
        for(i in rigs.indices) {
            val r=rigs[i]; val f=sim.fish[i]
            if (!cadence.due(i, t, f.x + s.sceneX, f.z + s.z, f.response >= 0f)) continue
            r.tr.setPosition(Vector3(f.x,f.y,f.z))
            r.tr.setQuaternion(EulerAngles(f.bank,f.yaw*57.29578f,f.pitch*57.29578f).toQuat())
            r.mat.setParameter("phase",-1f-f.beat)
            r.mat.setParameter("turnBend",f.bend)
            r.mat.setParameter("swimFreq",f.hz)
        }
        val blend = DeepRoute.ease(s.z / 6f)
        fun align(value: Float, end: Float) = value + (end - value) * blend
        lure.setPosition(Vector3(align(sim.guideX,DeepRoute.STAR_X),align(sim.guideY,DeepRoute.STAR_Y),align(sim.guideZ,DeepRoute.STAR_Z)))
        val size = 1f - 0.97f * DeepRoute.ease((s.z - 8.8f)/2.85f)
        lure.setScaleVector(Vector3(size,size,size))
        // Pull the last stretch of the thread into the star instead of drawing it through her face.
        val consumed = .999f * DeepRoute.ease((s.z - 9f)/2.7f)
        val span = 1f - consumed
        wispTr?.apply {
            setScaleVector(Vector3(span,span,span))
            setPosition(Vector3(DeepRoute.STAR_X * consumed,
                DeepRoute.STAR_Y * consumed + span * .025f*kotlin.math.sin(t*.72f),
                DeepRoute.STAR_Z * consumed))
        }
        for(i in bubbles.indices) {
            val b=sim.bubbles[i]; val r=b.radius.coerceAtLeast(.00001f)
            bubbles[i].setPosition(Vector3(b.x,b.y,b.z))
            bubbles[i].setScaleVector(Vector3(r,r*1.045f,r))
        }
    }
}
