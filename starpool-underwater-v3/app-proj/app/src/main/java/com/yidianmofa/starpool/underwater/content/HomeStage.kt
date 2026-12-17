package com.yidianmofa.starpool.underwater.content

import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.AssetBundle
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.ShaderGraphMaterial
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.SegmentControl
import com.pico.spatial.ui.design.SegmentControlDefaults
import com.pico.spatial.ui.design.SegmentItem
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.design.ToggleButtonDefaults
import com.pico.spatial.ui.design.VerticalDivider
import com.pico.spatial.ui.foundation.content.AttachmentPanelStyle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.Material
import com.yidianmofa.starpool.underwater.v2.MarineParticlesBuilder
import com.yidianmofa.starpool.underwater.v2.ReefBubbles
import com.yidianmofa.starpool.underwater.v3.BackgroundJelliesV3
import com.yidianmofa.starpool.underwater.v3.Drift09
import com.yidianmofa.starpool.underwater.v3.EnvironmentBuilderV3
import com.yidianmofa.starpool.underwater.v3.FishSchoolSystemV3
import com.yidianmofa.starpool.underwater.v3.HeroJellyfishSystemV3
import com.yidianmofa.starpool.underwater.v3.JellyEncounterV3
import com.yidianmofa.starpool.underwater.v3.LookDevStageV3
import com.yidianmofa.starpool.underwater.v3.OceanAudio15
import com.yidianmofa.starpool.underwater.v3.OceanLife15
import com.yidianmofa.starpool.underwater.v3.Painted09
import com.yidianmofa.starpool.underwater.v3.ReefShoalV3
import com.yidianmofa.starpool.underwater.v3.Refuge07
import com.yidianmofa.starpool.underwater.v3.SceneModeV3
import com.yidianmofa.starpool.underwater.v3.SilverRun03
import com.yidianmofa.starpool.underwater.v3.StarPoolChapter
import com.yidianmofa.starpool.underwater.v3.StarPoolHub
import com.yidianmofa.starpool.underwater.v3.StarPoolSession
import com.yidianmofa.starpool.underwater.v3.SwimSessionV3
import com.yidianmofa.starpool.underwater.v3.WorldSeedV3
import com.yidianmofa.starpool.underwater.v3.applyMaterialTreeV3
import com.yidianmofa.starpool.underwater.v3.enableJellyBellTap
import com.yidianmofa.starpool.underwater.v3.enableSpatialTap
import com.yidianmofa.starpool.underwater.v3.handleStarPoolKeyEvent
import com.yidianmofa.starpool.underwater.v3.jellyBellTap
import com.yidianmofa.starpool.underwater.v3.starPoolSpatialTaps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.sin

private const val TAG = "UnderwaterV3"
private const val BUNDLE_R28_URI = "asset://underwater-r28.bundle"
private const val DOCK_PANEL_ID = "starpool_dock"

@Composable
fun HomeStage() {
    val context = LocalContext.current

    // Unified dual-chapter session; Scene 1 loads immediately while Scene 2 streams in asynchronously
    val session = remember { StarPoolSession().apply { beginBackgroundDeepLoad() } }

    // Scene 1: Astra R28 Shallow Reef
    val fishSystemV3 = remember { FishSchoolSystemV3() }
    val shallowReefShoal = remember { ReefShoalV3() }
    val jellySystemV3 = remember { HeroJellyfishSystemV3() }
    val backgroundJellies = remember { BackgroundJelliesV3() }
    val reefBubbles = remember { ReefBubbles() }

    // Scene 2: Sea03 Living Ocean
    val oceanLife = remember { OceanLife15() }
    val flanks = remember { Painted09() }
    val leePocket = remember { Refuge07() }
    val shallows = remember { SilverRun03() }

    val encounter = remember { JellyEncounterV3() }
    var activeMode by remember { mutableStateOf(SceneModeV3.V3_FULL) }
    var sceneReady by remember { mutableStateOf(false) }
    var deepReady by remember { mutableStateOf(false) }
    var lookDevJelly by remember { mutableStateOf<Entity?>(null) }

    var shallowHeroJelly by remember { mutableStateOf<Entity?>(null) }
    var shallowPortalOrb by remember { mutableStateOf<Entity?>(null) }
    var deepHeroJelly by remember { mutableStateOf<Entity?>(null) }
    var deepTurtleEntity by remember { mutableStateOf<Entity?>(null) }
    var deepMantaEntity by remember { mutableStateOf<Entity?>(null) }
    var deepWhaleEntity by remember { mutableStateOf<Entity?>(null) }
    var deepBoidEntities by remember { mutableStateOf<List<Pair<Int, Entity>>>(emptyList()) }
    var dockEntity by remember { mutableStateOf<Entity?>(null) }

    // Compose-observable mirrors for the Spatial frosted glass dock & whisper badge
    var activeChapter by remember { mutableStateOf(session.chapter) }
    var isMuted by remember { mutableStateOf(OceanAudio15.isMuted()) }
    var hudVisible by remember { mutableStateOf(session.hudVisible) }
    var pulseTick by remember { mutableIntStateOf(0) }
    var pulseGlowing by remember { mutableStateOf(false) }
    var feedbackWhisper by remember { mutableStateOf<String?>(null) }

    val shallowWorld = remember { Entity() }
    val deepWorld = remember { Entity() }

    DisposableEffect(sceneReady, activeMode, session) {
        if (sceneReady && activeMode == SceneModeV3.V3_FULL) {
            StarPoolHub.active = session
            SwimSessionV3.active = session.activeSwim
            StarPoolHub.onQuickInteract = { ch ->
                val nowNs = System.nanoTime()
                if (ch == StarPoolChapter.SHALLOW_REEF) {
                    encounter.trigger(nowNs)
                    session.triggerEcoPulse(nowNs, "shallow_fish")
                    pulseTick++
                    session.postFeedback("✦ 浅滩鱼群受惊泛起微光", nowNs, "shallow_scatter")
                    Log.i("StarPoolInteract", "shallow fish+jelly ripple triggered")
                } else if (deepReady) {
                    val swim = session.deepSwim
                    val action = oceanLife.interactNearestBoid(swim.x, 1.63f, swim.z)
                    val msg = when (action) {
                        "caught" -> "✦ 温柔捧住银鱼 · 轻触或拖拽伴游"
                        "released" -> "✦ 银鱼欢快摆尾回到鱼群"
                        else -> "✦ 鱼群惊散四散游开"
                    }
                    session.postFeedback(msg, nowNs, "fish_$action")
                } else {
                    session.postFeedback("正在潜入深海...", nowNs, "preload_wait")
                }
            }
            OceanAudio15.attach(context, session)
            if (OceanAudio15.isMuted() != session.muted) {
                session.setMutedState(OceanAudio15.isMuted())
                isMuted = OceanAudio15.isMuted()
            }
        }
        onDispose {
            StarPoolHub.onQuickInteract = null
            OceanAudio15.detach(session)
            if (StarPoolHub.active === session) StarPoolHub.active = null
            if (SwimSessionV3.active === session.shallowSwim || SwimSessionV3.active === session.deepSwim) {
                SwimSessionV3.active = null
            }
        }
    }

    val spatialTapModifier = if (sceneReady && activeMode == SceneModeV3.V3_FULL) {
        if (activeChapter == StarPoolChapter.SHALLOW_REEF) {
            Modifier.starPoolSpatialTaps(
                context = context,
                key = StarPoolChapter.SHALLOW_REEF,
                targets = listOf(
                    shallowHeroJelly to {
                        val nowNs = System.nanoTime()
                        encounter.trigger(nowNs)
                        session.triggerEcoPulse(nowNs, "shallow_jelly_tap")
                        session.postFeedback("✦ 水母轻颤荡开星澜", nowNs, "jelly_tap")
                        pulseTick++
                    },
                    shallowPortalOrb to {
                        if (session.switchTo(StarPoolChapter.DEEP_OCEAN, "portal_tap")) {
                            activeChapter = session.chapter
                            SwimSessionV3.active = session.activeSwim
                        } else if (!deepReady) {
                            feedbackWhisper = "正在潜入深海..."
                        }
                    },
                ),
            )
        } else {
            val targets = ArrayList<Pair<Entity?, () -> Unit>>(16)
            targets.add(
                deepHeroJelly to {
                    val nowNs = System.nanoTime()
                    encounter.trigger(nowNs)
                    session.triggerEcoPulse(nowNs, "deep_jelly_tap")
                    session.postFeedback("✦ 深海月光水母共鸣", nowNs, "deep_jelly_tap")
                    pulseTick++
                },
            )
            targets.add(
                deepTurtleEntity to {
                    val nowNs = System.nanoTime()
                    oceanLife.triggerTurtleCuriosity()
                    session.triggerEcoPulse(nowNs, "turtle_tap")
                    session.postFeedback("✦ 绿海龟好奇游近问候", nowNs, "turtle_tap")
                    pulseTick++
                },
            )
            targets.add(
                deepMantaEntity to {
                    val nowNs = System.nanoTime()
                    oceanLife.triggerMantaSwoop()
                    session.postFeedback("✦ 蝠鲼优雅振翅俯冲掠过", nowNs, "manta_tap")
                },
            )
            targets.add(
                deepWhaleEntity to {
                    val nowNs = System.nanoTime()
                    oceanLife.triggerWhaleSong()
                    session.postFeedback("✦ 座头鲸低鸣回响深渊", nowNs, "whale_tap")
                },
            )
            for ((boidId, entity) in deepBoidEntities) {
                targets.add(
                    entity to {
                        val nowNs = System.nanoTime()
                        val swim = session.deepSwim
                        val action = oceanLife.interactBoid(boidId, swim.x, 1.63f, swim.z)
                        val msg = when (action) {
                            "caught" -> "✦ 温柔捧住银鱼 · 拖拽伴游，再触放生"
                            "released" -> "✦ 银鱼欢快摆尾回到鱼群"
                            else -> "✦ 鱼群受惊散开游远"
                        }
                        session.postFeedback(msg, nowNs, "fish_$action")
                    },
                )
            }
            Modifier.starPoolSpatialTaps(
                context = context,
                key = deepBoidEntities.size,
                targets = targets,
                onDragDelta = { dx, dy, dz ->
                    if (oceanLife.isFishCaught()) {
                        oceanLife.dragCaught(dx, dy, dz)
                    }
                },
            )
        }
    } else {
        Modifier
    }

    SpatialView(
        modifier = spatialTapModifier,
        attachments = {
            AttachmentPanel(
                id = DOCK_PANEL_ID,
                style = AttachmentPanelStyle(
                    backgroundMaterial = Material.None,
                    cornerRadius = 32.dp,
                ),
                size = IntSize(1160, 184),
                alignment = AttachmentPanelComponent.Alignment.CENTER,
            ) {
                if (activeMode == SceneModeV3.V3_FULL && sceneReady) {
                    StarPoolDockUi(
                        activeChapter = activeChapter,
                        muted = isMuted,
                        pulseActive = pulseGlowing,
                        whisperText = feedbackWhisper,
                        onSelectChapter = { ch ->
                            if (session.switchTo(ch, "hud_button")) {
                                activeChapter = ch
                                SwimSessionV3.active = session.activeSwim
                            } else if (ch == StarPoolChapter.DEEP_OCEAN && !deepReady) {
                                feedbackWhisper = "正在潜入深海..."
                            }
                        },
                        onTriggerPulse = {
                            val nowNs = System.nanoTime()
                            encounter.trigger(nowNs)
                            session.triggerEcoPulse(nowNs, "hud_pulse")
                            session.postFeedback("✦ 灵光涟漪唤醒万物", nowNs, "hud_pulse")
                            pulseTick++
                        },
                        onToggleMute = {
                            val nowMuted = OceanAudio15.toggleMute()
                            session.setMutedState(nowMuted)
                            isMuted = nowMuted
                        },
                        onHideHud = {
                            val vis = session.toggleHud()
                            hudVisible = vis
                            dockEntity?.enabled = vis
                        },
                    )
                }
            }
        },
        initial = { content, attachments ->
            try {
                val t0Ns = System.nanoTime()
                val modeFile = File(context.getExternalFilesDir(null), "mode.txt")
                val modeStr = if (modeFile.exists()) modeFile.readText().trim() else "v3_full"
                val mode = SceneModeV3.fromKey(modeStr)
                activeMode = mode
                Log.i(TAG, "Initializing StarPool Unified V3 in mode=$mode (file=${modeFile.absolutePath})")

                when (mode) {
                    SceneModeV3.LOOKDEV_WATER -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildWaterLookDev({ content.addEntity(it) }, b)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_SAND_OFF -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildSandLookDev({ content.addEntity(it) }, b, causticsEnabled = false)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_SAND_ON -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildSandLookDev({ content.addEntity(it) }, b, causticsEnabled = true)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_SEAGRASS -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildSeagrassLookDev({ content.addEntity(it) }, b)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_ROCK -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildRockLookDev({ content.addEntity(it) }, b)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_FISH -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        LookDevStageV3.buildFishLookDev({ content.addEntity(it) }, b)
                        b.close()
                    }
                    SceneModeV3.LOOKDEV_JELLYFISH -> {
                        val b = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
                        lookDevJelly = LookDevStageV3.buildJellyfishLookDev({ content.addEntity(it) }, b)
                        b.close()
                    }

                    SceneModeV3.V3_FULL -> {
                        coroutineScope {
                            // Fast initial launch: decode Scene 1 (Shallow Reef) concurrently and enter immediately
                            val r28Bundle = withContext(Dispatchers.IO) { AssetBundle.load(BUNDLE_R28_URI) }
                            content.addEntity(shallowWorld)
                            val orbDef = async(Dispatchers.IO) { Entity.load("asset://models/s03_lure.glb") }
                            EnvironmentBuilderV3.buildEnvironmentFast(
                                { shallowWorld.addChild(it) },
                                r28Bundle,
                                causticsEnabled = true,
                                depthBanksEnabled = true,
                                sea03 = false,
                            )
                            jellySystemV3.spawnHero({ hero ->
                                if (hero.enableJellyBellTap()) shallowHeroJelly = hero
                                shallowWorld.addChild(hero)
                            }, r28Bundle)
                            backgroundJellies.spawn({ shallowWorld.addChild(it) }, r28Bundle)
                            fishSystemV3.spawnSchool({ shallowWorld.addChild(it) }, r28Bundle, count = 10)
                            shallowReefShoal.spawn({ shallowWorld.addChild(it) }, r28Bundle)
                            MarineParticlesBuilder.build { shallowWorld.addChild(it) }
                            reefBubbles.spawn { shallowWorld.addChild(it) }

                            val portalMat = ShaderGraphMaterial.loadFromAssetBundle(r28Bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
                                setBlendingMode(BlendingMode.ADD)
                                setDepthWrite(false)
                                setCullingMode(MaterialCullingMode.NONE)
                            }
                            val orb = orbDef.await()
                            applyMaterialTreeV3(orb, portalMat)
                            orb.components.get<TransformComponent>()?.apply {
                                setPosition(Vector3(0.05f, 1.76f, -3.45f))
                                setScaleVector(Vector3(1.15f, 1.15f, 1.15f))
                            }
                            if (orb.enableSpatialTap(0.55f, 0f, "shallow_portal")) {
                                shallowPortalOrb = orb
                            }
                            shallowWorld.addChild(orb)
                            r28Bundle.close()
                        }

                        // Prepare disabled deepWorld container cleanly under root before first frame
                        deepWorld.enabled = false
                        content.addEntity(deepWorld)
                        shallowWorld.enabled = true

                        attachments.entity(DOCK_PANEL_ID)?.let { dock ->
                            dock.components.get<TransformComponent>()?.apply {
                                setPosition(Vector3(0f, 1.30f, -1.58f))
                                setQuaternion(EulerAngles(-10f, 0f, 0f).toQuat())
                                setScaleVector(Vector3(1.42f, 1.42f, 1.42f))
                            }
                            dock.enabled = session.hudVisible
                            content.addEntity(dock)
                            dockEntity = dock
                        }

                        val shallowMs = (System.nanoTime() - t0Ns) / 1_000_000L
                        Log.i("StarPool", "StarPool shallow ready in ${shallowMs}ms")
                    }
                }

                sceneReady = true
                Log.i(TAG, "Underwater World V3 mode=$mode loaded successfully")
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize StarPool Unified scene", t)
            }
        },
    )

    // Silent background preload of Scene 2 (Sea03 Living Ocean) right after Scene 1 displays
    LaunchedEffect(sceneReady, activeMode) {
        if (!sceneReady || activeMode != SceneModeV3.V3_FULL || deepReady) return@LaunchedEffect
        try {
            val deepT0 = System.nanoTime()
            val sea03Bundle = withContext(Dispatchers.IO) { AssetBundle.load(WorldSeedV3.BUNDLE_URI) }
            coroutineScope {
                EnvironmentBuilderV3.buildEnvironmentFast(
                    { deepWorld.addChild(it) },
                    sea03Bundle,
                    causticsEnabled = true,
                    depthBanksEnabled = false,
                    sea03 = true,
                )
                shallows.spawn({ deepWorld.addChild(it) }, sea03Bundle)
                leePocket.spawn({ deepWorld.addChild(it) }, sea03Bundle)
                flanks.spawn({ deepWorld.addChild(it) }, sea03Bundle)
                oceanLife.spawn({ deepWorld.addChild(it) }, sea03Bundle)
                val shallowWisp = withContext(Dispatchers.IO) { Entity.load("asset://models/s03_wisp_shallow.glb") }
                val shallowWispMat = ShaderGraphMaterial.loadFromAssetBundle(sea03Bundle, WorldSeedV3.MAT_GOD_RAYS).apply {
                    setBlendingMode(BlendingMode.ADD)
                    setDepthWrite(false)
                    setCullingMode(MaterialCullingMode.NONE)
                }
                applyMaterialTreeV3(shallowWisp, shallowWispMat)
                shallowWorld.addChild(shallowWisp)
                Log.i("Sea03", "Wisp ready: shallow=1")
            }
            deepHeroJelly = oceanLife.heroJellyEntity
            deepTurtleEntity = oceanLife.heroTurtleEntity
            deepMantaEntity = oceanLife.heroMantaEntity
            deepWhaleEntity = oceanLife.heroWhaleEntity
            deepBoidEntities = oceanLife.boidEntities
            sea03Bundle.close()

            deepReady = true
            session.markDeepReady()
            val deepMs = (System.nanoTime() - deepT0) / 1_000_000L
            Log.i("StarPool", "StarPool unified ready: chapters=2 active=${session.chapter} deepLoadMs=${deepMs}")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to preload Deep Ocean chapter", t)
        }
    }

    LaunchedEffect(sceneReady, activeMode) {
        if (!sceneReady) return@LaunchedEffect
        val startNs = System.nanoTime()
        var lastNs = startNs
        var lastAppliedChapter = session.chapter
        var lastLoggedPulse = session.pulseCount
        var wasDeepIdle = false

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
                    val currentChapter = session.chapter
                    if (currentChapter != lastAppliedChapter) {
                        val enterDeep = (currentChapter == StarPoolChapter.DEEP_OCEAN) && deepReady
                        shallowWorld.enabled = !enterDeep
                        deepWorld.enabled = enterDeep
                        SwimSessionV3.active = session.activeSwim
                        activeChapter = currentChapter
                        lastAppliedChapter = currentChapter
                        wasDeepIdle = false
                        Log.i("StarPool", "StarPool chapter=$currentChapter via=${session.lastSwitchReason}")
                    }

                    if (hudVisible != session.hudVisible) {
                        hudVisible = session.hudVisible
                        dockEntity?.enabled = hudVisible
                    }
                    if (isMuted != OceanAudio15.isMuted()) {
                        isMuted = OceanAudio15.isMuted()
                        session.setMutedState(isMuted)
                    }
                    if (session.consumeAudioCue()) {
                        OceanAudio15.playCue("session:${session.lastSwitchReason}:${session.lastInteractKind}:${session.lastPulseReason}")
                    }
                    if (session.pulseCount != lastLoggedPulse) {
                        lastLoggedPulse = session.pulseCount
                        pulseTick++
                    }

                    val whisperNow = session.activeFeedback(nowNs)
                    if (feedbackWhisper != whisperNow) {
                        feedbackWhisper = whisperNow
                    }

                    val ecoPulse = session.ecoPulseEnvelope(nowNs)
                    val glowingNow = ecoPulse > 0.08f
                    if (pulseGlowing != glowingNow) {
                        pulseGlowing = glowingNow
                    }
                    val tapResp = maxOf(encounter.response(nowNs), ecoPulse)

                    if (currentChapter == StarPoolChapter.SHALLOW_REEF || !deepReady) {
                        val swim = session.shallowSwim
                        if (swim.advance(dt)) {
                            shallowWorld.components.get<TransformComponent>()?.setPosition(Vector3(swim.x, 0f, swim.z))
                            if (swim.idle) Log.i("ReefSwim", "settledWorld=${swim.x},${swim.z}")
                        }
                        fishSystemV3.update(dt, t)
                        shallowReefShoal.update(dt, swim)
                        jellySystemV3.update(t, tapResp)
                        backgroundJellies.update(t)
                        reefBubbles.update(t)
                        shallowPortalOrb?.components?.get<TransformComponent>()?.apply {
                            setPosition(
                                Vector3(
                                    0.05f + 0.04f * sin(t * 0.65f),
                                    1.76f + 0.055f * sin(t * 1.1f) + 0.06f * ecoPulse,
                                    -3.45f,
                                ),
                            )
                            val s = 1.15f + 0.14f * sin(t * 1.4f) + 0.25f * ecoPulse
                            setScaleVector(Vector3(s, s, s))
                        }
                        OceanAudio15.advance(dt, swim.z, tapResp, isDeepChapter = false)
                    } else {
                        val swim = session.deepSwim
                        val moved = swim.advance(dt)
                        if (moved) {
                            deepWorld.components.get<TransformComponent>()
                                ?.setPosition(Vector3(swim.x, -0.115f * swim.z, swim.z))
                            if (swim.idle && !wasDeepIdle) {
                                Log.i("ReefSwim", "settledWorld=${swim.x},${swim.z}")
                            }
                            wasDeepIdle = swim.idle
                        }
                        shallows.update(t, swim)
                        leePocket.update(t, swim.z)
                        flanks.update(t, swim.x, swim.z)
                        oceanLife.update(t, swim.x, swim.z, tapResp, ecoPulse)
                        OceanAudio15.advance(dt, swim.z, tapResp, isDeepChapter = true)
                    }
                }

                else -> Unit
            }
            delay(14L)
        }
    }
}

@Composable
private fun StarPoolDockUi(
    activeChapter: StarPoolChapter,
    muted: Boolean,
    pulseActive: Boolean,
    whisperText: String?,
    onSelectChapter: (StarPoolChapter) -> Unit,
    onTriggerPulse: () -> Unit,
    onToggleMute: () -> Unit,
    onHideHud: () -> Unit,
) {
    val dockView = LocalView.current
    DisposableEffect(dockView) {
        val listener = android.view.View.OnUnhandledKeyEventListener { _, event ->
            handleStarPoolKeyEvent(event)
        }
        dockView.addOnUnhandledKeyEventListener(listener)
        onDispose {
            dockView.removeOnUnhandledKeyEventListener(listener)
        }
    }
    PicoTheme {
        val segStyle = PicoTheme.typography.titleMedium.copy(
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
        )
        val capsuleShape = RoundedCornerShape(28.dp)
        val whisperShape = RoundedCornerShape(14.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { handleStarPoolKeyEvent(it.nativeKeyEvent) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
        ) {
            if (whisperText != null) {
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(whisperShape)
                        .background(Color(0x70071624))
                        .border(0.6.dp, Color(0x55D6F4FF), whisperShape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = whisperText,
                        color = Color(0xFFEAF8FF),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            } else {
                Spacer(Modifier.height(28.dp))
            }

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .wrapContentSize()
                    .height(56.dp)
                    .clip(capsuleShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x66122B3F), Color(0x88061421)),
                        ),
                    )
                    .border(
                        0.75.dp,
                        Brush.verticalGradient(
                            listOf(Color(0x8CE0F8FF), Color(0x2268BAD4)),
                        ),
                        capsuleShape,
                    )
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(244.dp)
                            .height(42.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        SegmentControl(
                            backgroundColor = Color(0x2E020A12),
                            contentPadding = 3.dp,
                            itemSpace = 4.dp,
                            cornerRadius = 21.dp,
                        ) {
                            val segColors = SegmentControlDefaults.colors(
                                itemBackgroundColor = Color.Transparent,
                                itemContentColor = Color(0xC2D4EAF2),
                                selectedItemBackgroundColor = Color(0x4ADBF6FF),
                                selectedItemContentColor = Color.White,
                            )
                            SegmentItem(
                                selected = activeChapter == StarPoolChapter.SHALLOW_REEF,
                                onClick = { onSelectChapter(StarPoolChapter.SHALLOW_REEF) },
                                textStyle = segStyle,
                                colors = segColors,
                                title = { Text("浅滩微光", style = segStyle) },
                            )
                            SegmentItem(
                                selected = activeChapter == StarPoolChapter.DEEP_OCEAN,
                                onClick = { onSelectChapter(StarPoolChapter.DEEP_OCEAN) },
                                textStyle = segStyle,
                                colors = segColors,
                                title = { Text("深水溯游", style = segStyle) },
                            )
                        }
                    }

                    VerticalDivider(
                        modifier = Modifier.height(22.dp),
                        thickness = 0.8.dp,
                        color = Color(0x42DAF5FF),
                    )

                    Button(
                        onClick = onTriggerPulse,
                        size = ButtonDefaults.buttonSize(width = 42.dp, height = 42.dp),
                        shape = RoundedCornerShape(21.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (pulseActive) Color(0x99E0A43B) else Color(0x28FFFFFF),
                            contentColor = Color.White,
                        ),
                    ) {
                        RippleIcon(
                            modifier = Modifier.size(20.dp),
                            tint = if (pulseActive) Color(0xFFFFF4D2) else Color(0xFFE6F8FF),
                        )
                    }

                    ToggleButton(
                        checked = !muted,
                        onCheckedChange = { onToggleMute() },
                        size = ToggleButtonDefaults.toggleButtonSize(width = 42.dp, height = 42.dp),
                        shape = RoundedCornerShape(21.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ToggleButtonDefaults.toggleButtonColors(
                            checkedContainerColor = Color(0x36FFFFFF),
                            checkedContentColor = Color.White,
                            uncheckedContainerColor = Color(0x1E08131E),
                            uncheckedContentColor = Color(0x99B2CCD6),
                        ),
                    ) {
                        AudioWaveIcon(
                            modifier = Modifier.size(20.dp),
                            muted = muted,
                            tint = if (muted) Color(0x99B2CCD6) else Color(0xFFE6F8FF),
                        )
                    }

                    Button(
                        onClick = onHideHud,
                        size = ButtonDefaults.buttonSize(width = 42.dp, height = 42.dp),
                        shape = RoundedCornerShape(21.dp),
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0x22FFFFFF),
                            contentColor = Color(0xDDE6F8FF),
                        ),
                    ) {
                        HideHudIcon(
                            modifier = Modifier.size(20.dp),
                            tint = Color(0xDDE6F8FF),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RippleIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier = modifier) {
        val c = Offset(size.width * 0.5f, size.height * 0.5f)
        val rOuter = size.minDimension * 0.44f
        val rInner = size.minDimension * 0.24f
        val sw = size.minDimension * 0.085f
        drawCircle(color = tint, radius = size.minDimension * 0.09f, center = c)
        drawCircle(color = tint, radius = rInner, center = c, style = Stroke(width = sw))
        drawCircle(color = tint.copy(alpha = 0.65f), radius = rOuter, center = c, style = Stroke(width = sw * 0.85f))
    }
}

@Composable
private fun AudioWaveIcon(modifier: Modifier, muted: Boolean, tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.095f
        val spk = Path().apply {
            moveTo(w * 0.18f, h * 0.40f)
            lineTo(w * 0.34f, h * 0.40f)
            lineTo(w * 0.52f, h * 0.24f)
            lineTo(w * 0.52f, h * 0.76f)
            lineTo(w * 0.34f, h * 0.60f)
            lineTo(w * 0.18f, h * 0.60f)
            close()
        }
        drawPath(path = spk, color = tint, style = Stroke(width = sw, join = StrokeJoin.Round))
        if (!muted) {
            drawArc(
                color = tint,
                startAngle = -42f,
                sweepAngle = 84f,
                useCenter = false,
                topLeft = Offset(w * 0.46f, h * 0.30f),
                size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.40f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
            drawArc(
                color = tint.copy(alpha = 0.72f),
                startAngle = -48f,
                sweepAngle = 96f,
                useCenter = false,
                topLeft = Offset(w * 0.56f, h * 0.18f),
                size = androidx.compose.ui.geometry.Size(w * 0.34f, h * 0.64f),
                style = Stroke(width = sw, cap = StrokeCap.Round),
            )
        } else {
            drawLine(
                color = tint,
                start = Offset(w * 0.64f, h * 0.36f),
                end = Offset(w * 0.84f, h * 0.64f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = tint,
                start = Offset(w * 0.84f, h * 0.36f),
                end = Offset(w * 0.64f, h * 0.64f),
                strokeWidth = sw,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun HideHudIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.09f
        val eye = Path().apply {
            moveTo(w * 0.12f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.16f, w * 0.88f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.84f, w * 0.12f, h * 0.50f)
        }
        drawPath(path = eye, color = tint, style = Stroke(width = sw, join = StrokeJoin.Round))
        drawCircle(color = tint, radius = w * 0.10f, center = Offset(w * 0.50f, h * 0.50f))
        drawLine(
            color = tint,
            start = Offset(w * 0.20f, h * 0.80f),
            end = Offset(w * 0.80f, h * 0.20f),
            strokeWidth = sw,
            cap = StrokeCap.Round,
        )
    }
}
