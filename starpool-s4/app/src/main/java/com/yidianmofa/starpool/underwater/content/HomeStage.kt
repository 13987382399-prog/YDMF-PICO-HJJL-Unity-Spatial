package com.yidianmofa.starpool.underwater.content

import android.util.Log
import androidx.compose.foundation.layout.width
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.yidianmofa.starpool.underwater.v2.MarineParticlesBuilder
import com.yidianmofa.starpool.underwater.v3.EnvironmentBuilderV3
import com.yidianmofa.starpool.underwater.v3.FishSchoolSystemV3
import com.yidianmofa.starpool.underwater.v3.HeroJellyfishSystemV3
import com.yidianmofa.starpool.underwater.v3.LookDevStageV3
import com.yidianmofa.starpool.underwater.v3.SceneModeV3
import com.yidianmofa.starpool.underwater.v3.WorldSeedV3
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.sin

private const val TAG = "UnderwaterV3"

@Composable
fun HomeStage() {
    var round by remember{mutableStateOf(0)}
    androidx.compose.runtime.key(round){Session21{round++}}
}
@Composable
private fun Session21(replay:()->Unit) {
    val context = LocalContext.current
    val dive = remember { Dive(context) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fishSystemV3 = remember { FishSchoolSystemV3() }
    val medusae = remember { List(4){g ->
        val side=if(g%2==0)-1f else 1f
        val z=-1.85f-g*4.35f
        listOf(
            HeroJellyfishSystemV3(Vector3(if(g==0)1.55f else .44f*side,1.34f,z),.5f+g*1.6f,.77f+.05f*g),
            HeroJellyfishSystemV3(Vector3(.94f*side,1.05f,z-.54f),1.1f+g,.31f),
            HeroJellyfishSystemV3(Vector3(.56f*side,2.08f,z-.76f),4.6f+g,.36f)
        )
    }.flatten()+List(3){g->
        val side=if(g%2==0)-1f else 1f
        List(3){i->HeroJellyfishSystemV3(Vector3(side*(.69f+i*.28f),1.72f+.32f*sin(i*2f+g),-16.4f-(g/2)*4.42f-.56f*(g%2)-.21f*i),g*2f+i,.21f+.05f*i)}
    }.flatten() }
    var activeMode by remember { mutableStateOf(SceneModeV3.V3_FULL) }
    var sceneReady by remember { mutableStateOf(false) }
    var lookDevJelly by remember { mutableStateOf<Entity?>(null) }

    DisposableEffect(lifecycle, sceneReady) {
        val observer = LifecycleEventObserver { _, event ->
            if (sceneReady && activeMode == SceneModeV3.V3_FULL) {
                if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) dive.start()
                if (event == Lifecycle.Event.ON_STOP) dive.pause()
            }
        }
        lifecycle.addObserver(observer)
        if (sceneReady && activeMode == SceneModeV3.V3_FULL) dive.start()
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(dive) { onDispose { dive.close() } }
    SpatialView(
        attachments = {
            AttachmentPanel("shoreHint") {
                Text(text="光团会指引你的方向",color=Color.White,fontSize=52.sp,fontWeight=FontWeight.Medium,fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,letterSpacing=2.sp)
            }
            AttachmentPanel("swimHint") {
                Text(text=dive.caption,color=Color.White,fontSize=52.sp,fontWeight=FontWeight.Medium,fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,letterSpacing=2.sp)
            }
            AttachmentPanel("dialogue24"){
                Text(text=dive.words,color=Color.White,fontSize=52.sp,fontWeight=FontWeight.Medium,fontFamily=androidx.compose.ui.text.font.FontFamily.Serif,letterSpacing=2.sp)
            }
            AttachmentPanel("shoreEnter") {
                GoldButton("探索星潭"){dive.enter()}
            }
            AttachmentPanel("returnMenu"){
                androidx.compose.foundation.layout.Row{
                    GoldButton("退出游戏"){dive.exit()}
                    androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(18.dp))
                    GoldButton("重头体验",replay)
                }
            }
        },
        initial = { content, attachments ->
            try {
                // Switch LookDev / Full mode cleanly via app-private mode.txt:
                //   adb shell "echo lookdev_water > /sdcard/Android/data/com.yidianmofa.starpool.underwater/files/mode.txt"
                val modeFile = File(context.getExternalFilesDir(null), "mode.txt")
                val modeStr = if (modeFile.exists()) modeFile.readText().trim() else "v3_full"
                val mode = SceneModeV3.fromKey(modeStr)
                activeMode = mode
                Log.i(TAG, "Initializing Underwater World V3 in mode=$mode (file=${modeFile.absolutePath})")

                val bundle = withContext(Dispatchers.IO) {
                    AssetBundle.load(WorldSeedV3.BUNDLE_URI)
                }

                when (mode) {
                    SceneModeV3.LOOKDEV_WATER -> {
                        LookDevStageV3.buildWaterLookDev({ content.addEntity(it) }, bundle)
                    }

                    SceneModeV3.LOOKDEV_SAND_OFF -> {
                        LookDevStageV3.buildSandLookDev({ content.addEntity(it) }, bundle, causticsEnabled = false)
                    }

                    SceneModeV3.LOOKDEV_SAND_ON -> {
                        LookDevStageV3.buildSandLookDev({ content.addEntity(it) }, bundle, causticsEnabled = true)
                    }

                    SceneModeV3.LOOKDEV_SEAGRASS -> {
                        LookDevStageV3.buildSeagrassLookDev({ content.addEntity(it) }, bundle)
                    }

                    SceneModeV3.LOOKDEV_ROCK -> {
                        LookDevStageV3.buildRockLookDev({ content.addEntity(it) }, bundle)
                    }

                    SceneModeV3.LOOKDEV_FISH -> {
                        LookDevStageV3.buildFishLookDev({ content.addEntity(it) }, bundle)
                    }

                    SceneModeV3.LOOKDEV_JELLYFISH -> {
                        lookDevJelly = LookDevStageV3.buildJellyfishLookDev({ content.addEntity(it) }, bundle)
                    }

                    SceneModeV3.V3_FULL -> {
                        dive.mount { content.addEntity(it) }
                        dive.menu(attachments.entity("returnMenu")){content.addEntity(it)}
                        dive.dialoguePanel(attachments.entity("dialogue24")){content.addEntity(it)}
                        dive.prepareCave(attachments.entity("shoreEnter"),attachments.entity("shoreHint"),attachments.entity("swimHint")) { content.addEntity(it) }
                        val place: (Entity) -> Unit = { dive.world.addChild(it) }
                        EnvironmentBuilderV3.buildBaseLightingAndSky(place, bundle)
                        EnvironmentBuilderV3.addWaterSurface({dive.ocean.addChild(it)},bundle)
                        dive.loadWater { content.addEntity(it) }
                        EnvironmentBuilderV3.addSeabed(place, bundle, causticsEnabled = true)
                        val banks = withContext(Dispatchers.IO) {
                            Entity.load("asset://models/abyss_banks.glb")
                        }
                        place(banks)
                        EnvironmentBuilderV3.addGodRays(place, bundle)

                        medusae.forEach { jelly -> jelly.spawnHero(place, bundle) }
                        fishSystemV3.spawnSchool(place, bundle, count = 64)
                        MarineParticlesBuilder.build { dive.ocean.addChild(it) }
                    }
                }

                bundle.close()
                sceneReady = true
                Log.i(TAG, "Underwater World V3 mode=$mode loaded successfully")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize Underwater World V3 scene", t)
            }
        }
    )

    LaunchedEffect(sceneReady, activeMode) {
        if (!sceneReady) return@LaunchedEffect
        val startNs = System.nanoTime()
        var lastNs = startNs
        while (true) {
            val nowNs = System.nanoTime()
            val t = ((nowNs - startNs) / 1e9).toFloat()
            val dt = ((nowNs - lastNs) / 1e9).toFloat()
            lastNs = nowNs

            when (activeMode) {
                SceneModeV3.LOOKDEV_JELLYFISH -> {
                    lookDevJelly?.let { j ->
                        val cycle = t * 1.65f
                        val bob = 0.055f * sin(cycle - 0.65f) + 0.018f * max(0f, sin(cycle))
                        j.components.get<TransformComponent>()?.apply {
                            setPosition(Vector3(-0.08f, 1.56f + bob, -1.78f))
                            setQuaternion(EulerAngles(32f + 4f * sin(t * 0.5f), 14f + 8f * sin(t * 0.3f), -14f).toQuat())
                        }
                    }
                }

                SceneModeV3.V3_FULL -> {
                    val hands = dive.frame(t,dt.coerceIn(.001f,.05f))
                    if(dive.ended)break
                    if(!dive.swimming){delay(14L);continue}
                    fishSystemV3.update(dt, t, dive.pinches.filterNotNull(),dive.viewer,dive.gaze,dive.processionTime,dive.figureDepth)
                    val busy=BooleanArray(2)
                    medusae.forEach { it.retain(dive.pinches,busy) }
                    medusae.forEach { it.update(t,hands,dt.coerceIn(.001f,.05f),dive.pinches,busy) }
                    busy.copyInto(dive.occupied)
                }

                else -> Unit
            }
            delay(14L)
        }
    }
}

@Composable
private fun GoldButton(title:String,action:()->Unit){
                Button(onClick={action()},size=ButtonDefaults.Regular,
                    colors=ButtonDefaults.buttonColors(containerColor=Color(0xE6292524),contentColor=Color(0xFFFFE1A0)),
                    shape=CircleShape,contentPadding=PaddingValues(horizontal=30.dp,vertical=14.dp)){
                    Text(text="✧  $title",color=Color(0xFFFFE1A0),fontSize=22.sp,letterSpacing=1.5.sp)
                }
}
