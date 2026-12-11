package com.yidianmofa.starpool.underwater.content

import android.util.Log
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
    val context = LocalContext.current
    val fishSystemV3 = remember { FishSchoolSystemV3() }
    val jellySystemV3 = remember { HeroJellyfishSystemV3() }
    var activeMode by remember { mutableStateOf(SceneModeV3.V3_FULL) }
    var sceneReady by remember { mutableStateOf(false) }
    var lookDevJelly by remember { mutableStateOf<Entity?>(null) }

    SpatialView(
        initial = { content, _ ->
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
                        // Full Underwater World V3 integrated composition (TASK 06):
                        // Foreground framing seagrass + eroded rocks, ONE hero midground jellyfish,
                        // cohesive orange-gold/silver fish accents, decoupled warm caustics & open negative space!
                        EnvironmentBuilderV3.buildBaseLightingAndSky({ content.addEntity(it) }, bundle)
                        EnvironmentBuilderV3.addWaterSurface({ content.addEntity(it) }, bundle)
                        EnvironmentBuilderV3.addSeabed({ content.addEntity(it) }, bundle, causticsEnabled = true)
                        EnvironmentBuilderV3.addRocks({ content.addEntity(it) }, bundle, causticsEnabled = true)
                        EnvironmentBuilderV3.addSeagrassForest({ content.addEntity(it) }, bundle, causticsEnabled = true)
                        EnvironmentBuilderV3.addGodRays({ content.addEntity(it) }, bundle)

                        jellySystemV3.spawnHero({ content.addEntity(it) }, bundle)
                        fishSystemV3.spawnSchool({ content.addEntity(it) }, bundle, count = 10)
                        MarineParticlesBuilder.build { content.addEntity(it) }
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
                    fishSystemV3.update(dt, t)
                    jellySystemV3.update(t)
                }

                else -> Unit
            }
            delay(14L)
        }
    }
}
