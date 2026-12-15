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

internal class Painted09 {
    private class Rig(val tr: TransformComponent, val mat: ShaderGraphMaterial)
    private val rigs = ArrayList<Rig>(2)
    private var route = Drift09()
    private var last = 0f

    suspend fun spawn(add: (Entity) -> Unit, bundle: AssetBundle) {
        route = Drift09(); rigs.clear(); last = 0f
        suspend fun bind(mesh: String): Rig {
            val mat = ShaderGraphMaterial.loadFromAssetBundle(bundle, WorldSeedV3.MAT_FISH).apply {
                setCullingMode(MaterialCullingMode.NONE)
                setParameter("causticsEnabled", 1f)
            }
            val entity = withContext(Dispatchers.IO) { Entity.load("asset://models/$mesh.glb") }
            applyMaterialTreeV3(entity, mat)
            val tr = checkNotNull(entity.components.get<TransformComponent>())
            add(entity)
            return Rig(tr, mat)
        }
        bind("s03_shelter")
        for (f in route.school) {
            val rig = bind("s03_pair")
            val k = f.scale
            rig.tr.setScaleVector(Vector3(k, k, k))
            rigs.add(rig)
        }
        update(0f, 0f, 0f)
        Log.i("Sea03", "F09 ready,clown=2,surge=0,shelter=1")
    }

    fun update(t: Float, sx: Float, depth: Float) {
        if (!t.isFinite()) return
        route.update(t - last, sx, depth); last = t
        for (i in rigs.indices) {
            val r = rigs[i]; val f = route.school[i]
            r.tr.setPosition(Vector3(f.x, f.y, f.z))
            r.tr.setQuaternion(EulerAngles(f.bank, f.yaw * 57.29578f, f.pitch * 57.29578f).toQuat())
            r.mat.setParameter("phase", -1f - f.beat)
            r.mat.setParameter("turnBend", f.bend)
            r.mat.setParameter("swimFreq", f.effort)
        }
    }
}
