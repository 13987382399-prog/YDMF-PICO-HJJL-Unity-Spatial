package com.yidianmofa.starpool.underwater.content

import android.app.Activity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.yidianmofa.starpool.underwater.R
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.media.*
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.pico.spatial.core.ecs.*
import com.pico.spatial.core.ecs.resource.*
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.tracking.hand.HandJoint
import com.pico.spatial.tracking.hand.HandTrackingProvider
import com.pico.spatial.tracking.hmd.HMDTrackingProvider
import kotlin.math.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.pico.spatial.core.math.EulerAngles

private fun Entity.at(p: Vector3) = components.get<TransformComponent>()?.setPosition(p)
private fun Entity.size(s: Float) = components.get<TransformComponent>()?.setScaleVector(Vector3(s,s,s))
private fun Vector3.diff(b:Vector3)=Vector3(x-b.x,y-b.y,z-b.z)
private fun Vector3.project(b:Vector3)=x*b.x+y*b.y+z*b.z
private fun Vector3.unit():Vector3 {
    val n=max(.00001f,sqrt(project(this)))
    return Vector3(x/n,y/n,z/n)
}
private class Stroke {
    var last:Vector3?=null
    private var pull=0f
    private var direction=0
    private var recovery=0f
    var started=false
    fun sample(p:Vector3?, forward:Vector3, dt:Float):Float {
        started=false
        val prev=last
        last=p
        if(prev==null || p==null){pull=0f;direction=0;recovery=0f;return 0f}
        val d=p.diff(prev)
        if(d.project(d)>.0196f){last=null;return 0f}
        val dz=-d.project(forward)
        recovery=max(0f,recovery-dz)
        if(recovery>.055f){pull=0f;direction=0;recovery=0f}
        if(direction==0)recovery=0f
        if(direction==0){
            pull=max(0f,pull+dz-.065f*dt)
            if(pull<.047f)return 0f
            direction=1
            started=true
        }
        if(recovery>0f)return 0f
        val step=(dz-.04f*dt).coerceIn(0f,min(2.95f*dt/4.52f,max(0f,.37f-pull)))
        pull+=step
        return direction*step*4.52f
    }
}

class Dive(private val context:Context) {
    val cave=Entity()
    val ocean=Entity()
    private val fogBanks=mutableListOf<Entity>()
    private val flies=mutableListOf<Entity>()
    private val rings=mutableListOf<Entity>()
    // Tip coordinates projected from the approved front view, relative to seated eye.
    private val tips=listOf(Vector3(-2.34f,.411f,-2.1f),Vector3(-1.74f,1.27f,-4.35f),
        Vector3(2.44f,1.08f,-4.0f),Vector3(-2.86f,.025f,-3.1f))
    private val drops=mutableListOf<Entity>()
    private lateinit var gold:Entity
    private lateinit var ripples:Entity
    private var panel:Entity?=null
    private var shoreSound:AudioTrack?=null
    private var seated:Vector3?=null
    @Volatile private var requested=false
    private var crossed=false
    private var elapsed=0f
    var swimming=false
        private set
    fun enter(){requested=true}
    private var hint:Entity?=null
    private val breezes=mutableListOf<Entity>()
    private lateinit var haze:Entity
    private lateinit var shimmer:Entity
    private var swimHint:Entity?=null
    private var hintSeconds=0f
    var caption by mutableStateOf("双手划水可以向前游动")
    var ended=false
        private set
    private var midway=-1f
    private val trails=mutableListOf<Entity>()
    private val scores=mutableListOf<MediaPlayer?>()
    private val poses=mutableListOf<Pair<Entity,UnlitMaterial>>()
    private var menu:Entity?=null
    fun menu(node:Entity?,add:(Entity)->Unit){menu=node;node?.let{it.enabled=false;it.size(1.55f);add(it)}}
    fun exit(){
        var c=context
        while(c is ContextWrapper && c !is Activity)c=c.baseContext
        if(c is Activity)c.finishAndRemoveTask() else android.os.Process.killProcess(android.os.Process.myPid())
    }
    private fun score(i:Int,v:Float){
        val m=scores.getOrNull(i)?:return
        m.setVolume(v,v)
        if(active && v>0 && !m.isPlaying && (i!=2 || finale<2f))m.start()
        if(v<=0 && m.isPlaying)m.pause()
    }
    private val dialogue=listOf("你来了","你做的很好","把不要的留在这里就好","回去后，对自己好一点")
    private val cues=floatArrayOf(5.55f,14.5f,18.4f,24.4f)
    private val flankMist=mutableListOf<Entity>()
    suspend fun prepareCave(button:Entity?,label:Entity?,tutorial:Entity?,attach:(Entity)->Unit){
        swimHint=tutorial
        tutorial?.let{attach(it);it.size(2.25f);it.enabled=false}
            ?: Log.e("S4Hint","Missing swimHint attachment")
        prepareStroke()
        listOf(R.raw.score0,R.raw.score1,R.raw.score2).forEachIndexed{i,id->
            scores+=MediaPlayer.create(context,id)?.apply{isLooping=i<2}
        }
        hint=label
        label?.let{it.enabled=false;it.size(2.5f);cave.addChild(it)}
        panel=button
        button?.let{ it.size(1.52f);it.at(Vector3(0f,-.38f,-1.62f));cave.addChild(it) }
        suspend fun piece(name:String):Entity {
            val n=withContext(Dispatchers.IO){Entity.load("asset://models/$name.glb")}
            cave.addChild(n)
            return n
        }
        for (part in listOf("vault","basalt","velvet","garden","pool","distance")) piece(part)
        gold=Entity()
        cave.addChild(gold)
        for((s,a) in listOf(.066f to 1f,.093f to .47f,.126f to .24f,.17f to .115f,.22f to .052f,.29f to .022f)){
            val m=UnlitMaterial.create(BlendingMode.ADD).apply{
                setBaseColor(if(s<.07f) Color4(1f,.93f,.71f,1f) else Color4(1f,.63f,.22f,1f))
                setApplyToneMapping(false)
                setDepthWrite(false)
                setOpacity(a)
            }
            gold.addChild(ModelEntity(MeshResource.createSphere(s),m))
        }
        val anchors=listOf(Vector3(-1.42f,-.88f,-1.05f),Vector3(1.42f,-.88f,-1.05f),
            Vector3(-1.8f,3.06f,-3f),Vector3(0f,3.06f,-3f),Vector3(1.8f,3.06f,-3f))
        anchors.forEachIndexed{i,p->val node=piece("wind$i");node.at(p);breezes+=node}
        haze=piece("haze")
        shimmer=piece("shimmer")
        ripples=piece("wavelets")
        repeat(4){rings+=piece("shore_ring")}
        repeat(9){fogBanks+=piece("mist")}
        repeat(3){flankMist+=piece("flank")}
        repeat(3){val vine=piece("trail$it");vine.at(Vector3(0f,4f,0f));trails+=vine}
        val dust=UnlitMaterial.create(BlendingMode.ADD).apply{
            setBaseColor(Color4(.19f,.9f,.86f,1f))
            setDepthWrite(false)
            setOpacity(.78f)
        }
        val speck=MeshResource.createSphere(.005f)
        repeat(56){val n=ModelEntity(speck,dust);cave.addChild(n);flies+=n}
        repeat(4){val n=ModelEntity(speck,dust);cave.addChild(n);drops+=n}
    }
    private fun shoreFrame(eye:Vector3,t:Float,dt:Float,tracked:Boolean):Boolean{
        if(swimming)return false
        val origin=seated ?: eye.also{if(tracked || requested)seated=it}
        score(0,.24f*(1f-((elapsed-10f)/3.2f).coerceIn(0f,1f)))
        if(requested && active)elapsed+=dt.coerceIn(0f,.05f)
        fun ease(x:Float):Float{val u=x.coerceIn(0f,1f);return u*u*(3f-2f*u)}
        val sink=ease((elapsed-3.5f)/4f)
        val descend=ease((elapsed-5.5f)/8f)
        val wash=ease((elapsed-11.2f)/2f)
        val clear=ease((elapsed-13.2f)/2.6f)
        hint?.enabled=requested && elapsed<3.5f
        panel?.enabled=!requested
        cave.at(Vector3(origin.x,origin.y+1.056f*descend,origin.z+3.48f*descend))
        shade.at(eye)
        dim.setOpacity(wash*(1f-.71f*clear))
        val orbY=-.18f+.032f*sin(.86f*t)*(1f-sink)-1.01f*sink
        gold.at(Vector3(0f,orbY,-4.14f))
        hint?.at(Vector3(0f,orbY+.54f,-4.12f))
        gold.size(1f+.085f*sin(t*1.43f))
        breezes.forEachIndexed{i,n->
            val phase=t*(.69f+i*.047f)+i*1.51f
            n.components.get<TransformComponent>()?.setQuaternion(EulerAngles(.83f*cos(phase),0f,(if(i<2)3.1f else 1.52f)*(sin(phase)+.22f*sin(2.37f*phase))).toQuat())
        }
        val mistTime=t*1.1f
        haze.at(Vector3(.28f*sin(.18f*mistTime),.12f*cos(.27f*mistTime),-10.8f))
        shimmer.at(Vector3(.07f*sin(.49f*t),-1.034f,.14f*sin(.37f*t)))
        ripples.at(Vector3(.065f*sin(t*.63f),-1.028f,.047f*sin(t*1.45f)))
        trails.forEachIndexed{i,n->
            val phase=.77f*t+i*1.87f
            n.components.get<TransformComponent>()?.setQuaternion(EulerAngles(.32f*sin(phase),0f,1.24f*sin(phase)+.31f*cos(1.74f*phase)).toQuat())
        }
        flankMist.forEachIndexed{i,n->
            val phase=mistTime*(.18f+i*.047f)+i*2.1f
            val r=1.08f+i*.86f
            n.at(Vector3(0f,-.64f+.031f*i+.031f*sin(phase),.12f*cos(phase)))
            n.components.get<TransformComponent>()?.apply{
                setScaleVector(Vector3(r,.83f+.064f*i,r))
                setQuaternion(EulerAngles(0f,6f*sin(phase),0f).toQuat())
            }
        }
        fogBanks.forEachIndexed{i,n->
            val side=if(i%2==0)-1f else 1f
            val u=mistTime*(.15f+.013f*i)+i*2.41f
            if(i>=6){
                n.at(Vector3(.65f*sin(u),-.34f+.38f*(i-6),-7.4f-(i-6)*1.16f))
                n.components.get<TransformComponent>()?.setScaleVector(Vector3(1.55f,1.74f,1f))
                return@forEachIndexed
            }
            n.at(Vector3(side*(2.17f+.69f*sin(u)),-.77f+.14f*(i/2)+.12f*sin(1.31f*u),-5.05f-.89f*(i/2)+.13f*cos(u)))
            n.components.get<TransformComponent>()?.setScaleVector(Vector3(side*(.63f+.17f*(i/2)),.6f+.19f*cos(u),1f))
        }
        flies.forEachIndexed{i,n->
            val u=t*.37f+i*7.39f
            if(i>=42){
                val j=(i-42)/2
                val side=if(i%2==0)-1f else 1f
                val phase=i*2.39996f+t*(.36f+.04f*(i%5))
                n.at(Vector3(side*(1.36f+.19f*j+.16f*sin(phase)),
                    -.56f+.48f*(.5f+.5f*cos(i*4.1f))+.13f*sin(phase*1.3f),
                    -1.08f+.21f*j+.19f*cos(phase)))
                n.size(.18f+.52f*(.5f+.5f*sin(phase*2.14f)))
                return@forEachIndexed
            }
            n.at(Vector3(3.25f*sin(i*2.39f)+.15f*cos(u),-.79f+(i%9)*.23f+.13f*sin(u),-2.2f-(i%7)*.48f+.18f*cos(u*.6f)))
            n.size(.25f+.77f*(.5f+.5f*sin(u*2.3f)))
        }
        drops.forEachIndexed{i,n->
            val age=(t+3.3f*i+1.8f)%(10.6f+i*1.27f)
            val tip=tips[i]
            val y=tip.y-4.9f*age*age
            val since=age-sqrt((tip.y+1.04f)/4.9f)
            val ring=rings[i]
            ring.enabled=since in 0f..1.18f
            if(since in 0f..1.18f){
                ring.at(Vector3(tip.x,-1.021f-.021f*since*since,tip.z))
                ring.size(.012f+.21f*sqrt(since))
            }
            n.enabled=y> -1.04f
            if(y> -1.04f){
                val sway=.77f*t
                val a=(1.24f*sin(sway)+.31f*cos(1.74f*sway))*.0174533f
                n.at(Vector3(tip.x+(4f-tip.y)*a,y,tip.z))
                n.components.get<TransformComponent>()?.setScaleVector(Vector3(1f,1f+age*3f,1f))
            }
        }
        if(requested){
            shoreSound?.setVolume(.8f*(1f-wash))
            if(elapsed>=13.2f){
                if(!crossed){
                    crossed=true
                    cave.enabled=false
                    ocean.enabled=true
                    local.enabled=true
                    shoreSound?.pause()
                    play(false)
                }
                bg?.setVolume(clear)
                world.at(Vector3(0f,-.62f*(1f-clear),0f))
            }
            if(elapsed>=15.8f)swimming=true
        }
        return !swimming
    }
    val world=Entity()
    private val local=Entity()
    val occupied=BooleanArray(2)
    private val strokes=List(2){Stroke()}
    private val hand=HandTrackingProvider()
    private val head=HMDTrackingProvider()
    private var tracking=false
    private var asked=false
    private var active=false
    var gaze=Vector3(0f,0f,-1f)
        private set
    var viewer=Vector3(0f,1.35f,0f)
        private set
    private var offset=Vector3(0f,0f,0f)
    private var lastSound=-1f

    private val permission="com.picovr.permission.HAND_TRACKING"
    private fun player(id:Int,loop:Boolean):AudioTrack? = runCatching {
        val bytes=context.resources.openRawResource(id).use{it.readBytes()}
        val wav=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var pos=12
        while(wav.getInt(pos)!=0x61746164){
            val length=wav.getInt(pos+4)
            pos+=8+length+(length and 1)
        }
        val len=wav.getInt(pos+4)
        val track=AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(if(loop) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).setSampleRate(44100).build())
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(len).build()
        try {
            check(track.write(bytes,pos+8,len)==len)
            if(loop)check(track.setLoopPoints(0,len/4,-1)==AudioTrack.SUCCESS)
            track.setVolume(if(!loop).7f else if(id==R.raw.abyss_loop)1f else .8f)
            track
        } catch(e:Exception){track.release();throw e}
    }.onFailure{Log.e("S4Audio","PCM initialization failed loop=$loop",it)}.getOrNull()
    private var bg:AudioTrack?=null
    private var fx:AudioTrack?=null
    private var pool:SoundPool?=null
    @Volatile private var strokeId=0
    private fun prepareStroke(){
        runCatching {
            val sounds=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
            pool=sounds
            sounds.setOnLoadCompleteListener { _,id,status ->
                if(status==0) strokeId=id else Log.e("S4Audio","Stroke decode failed $status")
            }
            sounds.load(context,com.yidianmofa.starpool.underwater.R.raw.stroke,1)
        }.onFailure{Log.e("S4Audio","Stroke preload failed",it)}
    }

    private fun splash(){

        if(strokeId==0 || (pool?.play(strokeId,.7f,.7f,1,0,1f) ?: 0)==0)play(true)
    }
    private fun play(stroke:Boolean){
        runCatching {
            val track=if(stroke){
                fx ?: player(com.yidianmofa.starpool.underwater.R.raw.stroke,false)?.also{fx=it}
            }else{
                bg ?: player(com.yidianmofa.starpool.underwater.R.raw.abyss_loop,true)?.also{bg=it}
            } ?: return
            if(stroke){
                if(track.playState==AudioTrack.PLAYSTATE_PLAYING)track.pause()
                check(track.setPlaybackHeadPosition(0)==AudioTrack.SUCCESS)
            }
            track.play()
            Log.i("S4Audio","stroke=$stroke state=${track.playState} session=${track.audioSessionId}")
        }.onFailure{Log.e("S4Audio","Playback failed stroke=$stroke",it)}
    }
    private data class Glow(val node:Entity,val mat:UnlitMaterial,val phase:Float,val alpha:Float)
    private val glows=mutableListOf<Glow>()
    private data class Bubble(val node:Entity,var p:Vector3=Vector3(0f,0f,0f),var age:Float=3f)
    private val bubbles=mutableListOf<Bubble>()
    val processionTime get()=finale-6.2f
    private val beds=mutableListOf<Vector3>()
    private val beads=mutableListOf<Pair<Entity,UnlitMaterial>>()
    private var nextPearl=1.7f
    private var pearlAge=10f
    private var plant:Vector3?=null
    private var count=0
    private val random=kotlin.random.Random(712)
    private fun breathe(dt:Float){
        nextPearl-=dt
        if(nextPearl<=0f){
            val pick=beds.filter{it!==plant && it.z-viewer.z in -6f..1f && abs(it.x-viewer.x)<5f}.randomOrNull(random)
            if(pick!=null){
                plant=pick
                count=if(random.nextFloat()<.18f)3 else random.nextInt(1,3)
                pearlAge=0f
            }
            nextPearl=4.8f+random.nextFloat()*3.6f
        }
        pearlAge+=dt
        val p=plant ?: return
        beads.forEachIndexed{i,(node,mat)->
            val age=pearlAge-i*.39f
            node.enabled=i<count && age in 0f..3.6f
            if(node.enabled){
                val u=age/3.6f
                node.at(Vector3(p.x+.065f*sin(age*2.4f+i),p.y+age*(.39f+.05f*i),p.z+.07f*cos(age*1.65f+i)))
                node.size(.68f+.48f*u)
                mat.setOpacity(.52f*min(1f,min(age*3.5f,(3.6f-age)*1.4f)))
            }
        }
    }
    private var cursor=0
    private lateinit var orb:Entity
    private lateinit var surface:Entity
    val pinches=arrayOfNulls<Vector3>(2)
    private val sparks=mutableListOf<Entity>()
    suspend fun loadWater(add:(Entity)->Unit){
        suspend fun load(name:String)=withContext(Dispatchers.IO){Entity.load("asset://models/$name.glb")}
        beds.addAll(withContext(Dispatchers.IO){
            context.assets.open("banks.csv").bufferedReader().useLines{lines->
                lines.map{it.split(",").map(String::toFloat)}.filter{it[3]>0f}.map{
                    Vector3(it[0]*.94f,it[1]+.12f,it[2]+.06f)
                }.toList()
            }
        })
        repeat(3){
            val bead=sprite(world,"sprites/bubble.png",listOf(.033f,.022f,.027f)[it],Color4(.67f,.91f,1f,1f),false)
            bead.first.enabled=false
            beads+=bead
        }
        surface=load("smooth_sea")
        world.addChild(surface)
        val pearl=TextureResource.load("sprites/pearl.png",LoadType.FROM_ASSETS)
        repeat(17){i->
            val mesh=load("lb22_$i")
            val gold=UnlitMaterial.create(BlendingMode.ADD).apply{
                setBaseColorTexture(pearl)
                setBaseColor(Color4(1f,1f,1f,1f))
                setApplyToneMapping(false)
                setDepthWrite(false)
                setCullingMode(MaterialCullingMode.NONE)
                setOpacity(0f)
            }
            com.yidianmofa.starpool.underwater.v3.applyMaterialTreeV3(mesh,gold)
            mesh.enabled=false
            world.addChild(mesh)
            poses+=mesh to gold
        }
        world.addChild(load("sand_tint"))
    }
    private val textures=mutableMapOf<String,TextureResource>()
    private fun sprite(parent:Entity,tex:String,width:Float,color:Color4,add:Boolean):Pair<Entity,UnlitMaterial>{
        val texture=textures.getOrPut(tex){TextureResource.load(tex,LoadType.FROM_ASSETS)}
        val m=UnlitMaterial.create(if(add) BlendingMode.ADD else BlendingMode.TRANSPARENT).apply{
            setBaseColorTexture(texture)
            setBaseColor(color)
            setDepthWrite(false)
            setCullingMode(MaterialCullingMode.NONE)
            setApplyToneMapping(false)
        }
        val node=ModelEntity(MeshResource.createPlane(width,width),m)
        node.components[LookAtComponent::class.java]=LookAtComponent().apply{setViewerAsTarget()}
        parent.addChild(node)
        return node to m
    }

    private var startDepth=0f
    private var startHeight=0f
    private var guideY=.78f
    private lateinit var shade:ModelEntity
    private lateinit var dim:UnlitMaterial
    // At sand height the centre of the rear wall is z = -24.39 m.
    private val wallDepth=24.39f
    val figureDepth=wallDepth-3.79f
    private val finishDepth=figureDepth-1.48f
    private val arrivalDepth=finishDepth*.80f
    private var entryDepth:Float?=null
    private var finale=-1f
    private var lead=2.5f
    fun mount(add:(Entity)->Unit){
        add(cave)
        add(ocean)
        ocean.addChild(world)
        ocean.enabled=false
        add(local)
        local.enabled=false
        val white=Color4(1f,1f,1f,1f)
        orb=Entity()
        world.addChild(orb)
        dim=UnlitMaterial.create(BlendingMode.TRANSPARENT).apply{
            setBaseColor(Color4(.001f,.007f,.027f,1f))
            setCullingMode(MaterialCullingMode.NONE)
            setDepthWrite(false)
            setOpacity(.2f)
        }
        shade=ModelEntity(MeshResource.createSphere(.28f),dim)
        add(shade)
        dim.setOpacity(0f)
        orb.at(Vector3(0f,1.34f,-3.3f))
        for((s,a) in listOf(.051f to 1f,.078f to .52f,.105f to .27f,.142f to .15f,.19f to .075f,.255f to .032f)){
            val m=UnlitMaterial.create(BlendingMode.ADD).apply{
                setBaseColor(if(s<.06f) Color4(1f,.93f,.69f,1f) else Color4(1f,.63f,.20f,1f))
                setApplyToneMapping(false)
                setDepthWrite(false)
                setOpacity(a)
            }
            val n=ModelEntity(MeshResource.createSphere(s),m)
            orb.addChild(n)
            glows+=Glow(n,m,0f,a)
        }
        val dust=UnlitMaterial.create(BlendingMode.ADD).apply{
            setBaseColor(Color4(1f,.74f,.34f,1f))
            setOpacity(.72f)
            setDepthWrite(false)
        }
        val seed=MeshResource.createSphere(.004f)
        repeat(15){val n=ModelEntity(seed,dust);world.addChild(n);sparks+=n}
        repeat(24){
            val (n,m)=sprite(local,"sprites/bubble.png",.018f+.005f*(it%5),white,false)
            m.setOpacity(.68f)
            n.enabled=false
            bubbles+=Bubble(n)
        }
    }
    private fun enableHands(){
        if(!tracking && ContextCompat.checkSelfPermission(context,permission)==PackageManager.PERMISSION_GRANTED){
            tracking=runCatching{hand.start();true}.getOrDefault(false)
        }
    }
    fun start(){
        if(active || ended)return

        active=true
        if(crossed)play(false) else {
            if(shoreSound==null)shoreSound=player(com.yidianmofa.starpool.underwater.R.raw.cave,true)
            shoreSound?.play()
        }
        runCatching{head.start()}
        enableHands()
        if(!tracking && !asked){
            asked=true
            var c=context
            while(c is ContextWrapper && c !is Activity)c=c.baseContext
            if(c is Activity)ActivityCompat.requestPermissions(c,arrayOf(permission),341)
        }
    }
    fun pause(){
        if(!active)return
        active=false
        scores.forEach{it?.pause()}
        runCatching { shoreSound?.pause() }
        runCatching { bg?.pause() }
        runCatching { fx?.pause() }
        pool?.autoPause()

        runCatching{head.stop()}
        if(tracking)runCatching{hand.stop()}
        tracking=false
        strokes.forEach{it.last=null}
    }
    fun close(){
        pause()
        scores.forEach{it?.release()}
        shoreSound?.release()
        bg?.release()
        fx?.release()
        pool?.release()

    }
    private var nextCheck=0f


    var words by mutableStateOf("你来了")
    private var speech:Entity?=null
    fun dialoguePanel(node:Entity?,add:(Entity)->Unit){
        speech=node
        node?.let{it.enabled=false;add(it)}
    }
    private var landing:Vector3?=null
    private fun ending(eye:Vector3,t:Float){
        fun ease(x:Float):Float {val a=x.coerceIn(0f,1f);return a*a*(3f-2f*a)}
        val f=finale
        val approach=ease((f-8f)/6.2f)

        val fade=ease((f-29.4f)/2.7f)
        if(f>=7.8f && landing==null)landing=viewer
        val dest=landing ?: viewer
        val pose=16f*((f-8f)/7f).coerceIn(0f,1f)*(1f-((f-25f)/6f).coerceIn(0f,1f))
        val strength=ease((f-3.82f)/2.05f)*(.346f-.048f*approach+.018f*sin(t*1.42f))*(1f-fade)
        // At full bend the shoulder is about 1.94 m above the mesh origin.
        val lean=ease((f-10f)/4.5f)*(1f-ease((f-25f)/5.8f))
        val dz=figureDepth+dest.z
        val range=sqrt(dest.x*dest.x+dz*dz).coerceAtLeast(.01f)
        val ux=dest.x/range
        val uz=dz/range
        val yaw=atan2(ux,uz)*180f/PI.toFloat()
        val travel=(range-1.23f+.17f*lean)*approach
        val target=Vector3(ux*travel,-1.305f+(dest.y-.94f+.095f*lean)*approach,
            -figureDepth+uz*travel)
        poses.forEachIndexed{i,(mesh,mat)->
            val alpha=strength*max(0f,1f-abs(i-pose))
            mesh.enabled=alpha>.0001f
            if(alpha>.0001f){
                mesh.at(target)
                mesh.components.get<TransformComponent>()?.setQuaternion(EulerAngles(0f,yaw,0f).toQuat())
                mat.setOpacity(alpha)
            }
        }
        val current=cues.indexOfLast{it<=f}
        score(1,.22f*(1f-ease(f/3f)))
        score(2,.32f*(1f-fade))
        if(speech!=null)swimHint?.enabled=false
        (speech?:swimHint)?.let{label->
            val show=current>=0 && f-cues[current]<floatArrayOf(2.55f,3.25f,5.15f,4.9f)[current]
            label.enabled=show
            if(show){
                if(speech!=null)words=dialogue[current] else caption=dialogue[current]
                if(current==0){
                    label.size(2.35f)
                    label.at(Vector3(offset.x,offset.y+1.55f,offset.z-figureDepth+.08f))
                }else{
                    // Keep a comfortable reading distance and constant angular size.
                    val readDistance=1.05f
                    label.size(1.48f*readDistance/1.65f)
                    val dx=target.x+offset.x-eye.x
                    val depth=target.z+offset.z-eye.z
                    val scale=readDistance/sqrt(dx*dx+depth*depth).coerceAtLeast(.01f)
                    label.at(Vector3(eye.x+dx*scale,eye.y+.32f*1.08f*readDistance/1.65f,eye.z+depth*scale))
                }
            }
        }
        if(f>=4.8f)bg?.setVolume((1f-.775f*ease((f-4.8f)/.7f))*(1f-fade))
        if(f>=29.4f){
            val reveal=ease((f-32.1f)/2.8f)
            dim.setBaseColor(Color4(.31f,.247f,.17f,1f))
            dim.setOpacity(fade*(1f-reveal))
            if(f>=32.1f){
                ocean.enabled=false
                local.enabled=false
                bg?.pause()
            }
            if(f>=34.9f){
                shade.enabled=false
                menu?.apply{at(Vector3(eye.x,eye.y-.14f,eye.z-1.55f));enabled=true}
                ended=true
                pause()
            }
        }
    }
    fun frame(t:Float,dt:Float):List<Vector3>{
        if(!active){pinches.fill(null);return emptyList()}
        if(!tracking && t>nextCheck){nextCheck=t+1f;enableHands()}
        val hmd=runCatching{head.latestData?.hmdPose}.getOrNull()
        val q=hmd?.rotation
        val forward=if(q==null)Vector3(0f,0f,-1f) else Vector3(
            -2f*(q.x*q.z+q.w*q.y),2f*(q.w*q.x-q.y*q.z),2f*(q.x*q.x+q.y*q.y)-1f).unit()
        gaze=forward
        var distance=0f
        val eye=hmd?.position
            ?.let{local.convertPositionFrom(it,null)} ?: Vector3(0f,1.5f,0f)
        if(shoreFrame(eye,t,dt,hmd!=null))return emptyList()
        surface.at(Vector3(.21f*sin(t*.31f),.016f*sin(t*.83f),.27f*sin(t*.43f)))
        surface.components.get<TransformComponent>()?.setQuaternion(EulerAngles(0f,4f*sin(t*.19f),0f).toQuat())
        breathe(dt)
        shade.at(eye)
        if(finale<0f)score(1,.22f)
        val depth=-viewer.z
        if(entryDepth==null && hmd!=null)entryDepth=-eye.diff(offset).z
        fun smooth(v:Float):Float { val u=v.coerceIn(0f,1f);return u*u*(3f-2f*u) }
        val night=smooth((depth-3f)/5f)
        val dawn=smooth((depth-14f)/6f)
        dim.setOpacity(.29f+.34f*night-.62f*dawn)
        if(finale<0f){
            lead+=(min(figureDepth,depth+2.5f)-lead)*min(1f,dt*5f)
            guideY+=((viewer.y-.41f).coerceIn(-.55f,2.15f)-guideY)*min(1f,dt*3f)
            if(depth>=arrivalDepth){
                startDepth=lead
                startHeight=guideY
                finale=0f
            }
        }
        if(finale>=0f)finale+=dt.coerceAtMost(.05f)
        val arrive=smooth(finale/1.25f)
        if(finale>=0f){
            lead=startDepth+(figureDepth-startDepth)*arrive
            guideY=startHeight+(-.005f-startHeight)*arrive
        }
        val pulse=finale-1.25f
        val flash=if(pulse in 0f..2.1f)sin(PI.toFloat()*pulse/.7f).pow(4) else 0f
        val bloom=smooth((pulse-2.1f)/.95f)
        val form=smooth((pulse-2.57f)/2.05f)
        val center=Vector3(.09f*sin(t*.47f)*(1f-arrive),guideY+.032f*sin(t*1.35f),-lead)
        orb.at(center)
        orb.enabled=bloom<1f
        orb.size((1f+.76f*flash)*(1f-.98f*bloom))
        sparks.forEachIndexed{i,n->
            val angle=i*2.4f+t*(.42f+.08f*(i%4))
            val radius=(.12f+.31f*bloom)*(1f-form)
            n.enabled=form<1f
            n.at(Vector3(center.x+radius*cos(angle),center.y+.1f*sin(angle)+bloom*(i/14f-.5f)*2.54f,center.z+radius*sin(angle)))
            n.size((1f+2f*bloom)*(1f-form))
        }

        glows.forEach{
            val b=sin(t*1.42f+it.phase)
            it.node.size(1f+.095f*b)
            it.mat.setOpacity(min(1f,it.alpha*(.89f+.11f*b+1.7f*flash)*(1f-form)))
        }
        val sample=if(tracking)runCatching{hand.latestData}.getOrNull() else null
        val palms=listOf(sample?.left,sample?.right).mapIndexed { i,pose ->
            val raw=runCatching{pose?.get(HandJoint.Index.PALM)?.position}.getOrNull()
            val p=raw?.let{local.convertPositionFrom(it,null)}
            val tip=runCatching{pose?.get(HandJoint.Index.INDEX_TIP)?.position}.getOrNull()
            val thumb=runCatching{pose?.get(HandJoint.Index.THUMB_TIP)?.position}.getOrNull()
            val closed=if(tip!=null && thumb!=null){
                val dx=tip.x-thumb.x
                val dy=tip.y-thumb.y
                val dz=tip.z-thumb.z
                val limit=if(pinches[i]!=null).042f else .030f
                dx*dx+dy*dy+dz*dz<limit*limit
            }else false
            pinches[i]=if(closed && tip!=null && raw!=null)world.convertPositionFrom(tip,null) else null
            val strokePoint=if(occupied[i] || closed || finale>=7.8f)null else p?.let{Vector3(it.x-eye.x,it.y-eye.y,it.z-eye.z)}
            val step=strokes[i].sample(if(hmd==null)null else strokePoint,forward,dt)
            if(abs(step)>abs(distance))distance=step
            if(strokes[i].started && p!=null){
                repeat(7){j->
                    val b=bubbles[cursor++%bubbles.size]
                    b.p=Vector3(p.x+.044f*sin(j*4f),p.y+j*.01f,p.z+.04f*cos(j*2f))
                    b.age=0f
                    b.node.enabled=true
                }
            }
            raw?.let{world.convertPositionFrom(it,null)}
        }
        if(hmd!=null){
            val here=eye.diff(offset)
            val z=(here.z+distance*forward.z).coerceIn(-finishDepth,4f)
            // Inner envelope of the two generated rock banks, including mesh jitter.
            fun limit(side:Float)=2.46f+.4f*sin(z*.86f+side)-.92f*((-z-13f)/9f).coerceIn(0f,1f)
            val x=(here.x+distance*forward.x).coerceIn(-limit(-1f),limit(1f))
            val y=(here.y+distance*forward.y).coerceIn(.14f,3.56f)
            viewer=Vector3(x,y,z)
            offset=eye.diff(viewer)
            world.at(offset)
        }
        if(strokes.any{it.started} && t-lastSound>.29f){
            lastSound=t
            splash()
        }
        entryDepth?.let{start->
            if(midway<0f && -viewer.z>=(start+arrivalDepth)*.5f){
                midway=0f
                hintSeconds=max(hintSeconds,10.5f)
            }
        }
        if(finale>=0f)ending(eye,t)
        else swimHint?.let { label->
            val p=Vector3(center.x+offset.x,center.y+offset.y+.41f,center.z+offset.z+.12f)
            label.at(p)
            val visible=forward.project(p.diff(eye).unit())>.82f
            if(midway>=0f && visible && hmd!=null)midway+=dt.coerceIn(0f,.05f)
            if(visible && hmd!=null)hintSeconds+=dt.coerceIn(0f,.05f)
            val text=when {
                midway in 0f..4.8f -> "光会指引你的方向"
                hintSeconds in .45f..5.45f -> "双手划水可以向前游动"
                hintSeconds in 5.95f..10.45f -> "手停下，也不会沉"
                else -> ""
            }
            if(text.isNotEmpty())caption=text
            label.enabled=text.isNotEmpty()
        }
        bubbles.forEachIndexed{i,b->
            if(b.age<1.45f){
                b.age+=dt
                b.node.at(Vector3(b.p.x+.024f*sin(5*b.age+i),b.p.y+b.age*(.24f+.035f*(i%6)),b.p.z-.08f*b.age))
                b.node.size(min(1f,max(0f,(1.45f-b.age)*3)))
                b.node.enabled=b.age<1.45f
            }
        }
        return palms.filterNotNull()
    }
}
