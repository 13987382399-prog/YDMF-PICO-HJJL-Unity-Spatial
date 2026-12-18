package com.yidianmofa.starpool.underwater.content

import android.util.Log
import com.yidianmofa.starpool.underwater.v3.Act
import com.yidianmofa.starpool.underwater.v3.DeepRoute
import com.yidianmofa.starpool.underwater.v3.MoonLife
import com.yidianmofa.starpool.underwater.v3.GuideVoice
import com.yidianmofa.starpool.underwater.v3.SevenActs
import com.yidianmofa.starpool.underwater.v3.PalmLights
import com.yidianmofa.starpool.underwater.R
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.Shadow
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
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.ToggleButton
import com.pico.spatial.ui.design.ToggleButtonDefaults
import com.pico.spatial.ui.foundation.content.AttachmentPanelStyle
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.Material
import com.yidianmofa.starpool.underwater.v2.MarineParticlesBuilder
import com.yidianmofa.starpool.underwater.v2.ReefBubbles
import com.yidianmofa.starpool.underwater.v3.BackgroundJelliesV3
import com.yidianmofa.starpool.underwater.v3.ChapterVeilV3
import com.yidianmofa.starpool.underwater.v3.DepthTransitionV3
import com.yidianmofa.starpool.underwater.v3.Drift09
import com.yidianmofa.starpool.underwater.v3.EndingAudioV3
import com.yidianmofa.starpool.underwater.v3.EndingEvent
import com.yidianmofa.starpool.underwater.v3.EndingPhase
import com.yidianmofa.starpool.underwater.v3.EndingSequenceV3
import com.yidianmofa.starpool.underwater.v3.EndingStageV3
import com.yidianmofa.starpool.underwater.v3.EnvironmentBuilderV3
import com.yidianmofa.starpool.underwater.v3.FishSchoolSystemV3
import com.yidianmofa.starpool.underwater.v3.ForwardButtonGateV3
import com.yidianmofa.starpool.underwater.v3.GuideGlowV3
import com.yidianmofa.starpool.underwater.v3.HandStrokeInputV3
import com.yidianmofa.starpool.underwater.v3.HeroJellyfishSystemV3
import com.yidianmofa.starpool.underwater.v3.JellyEncounterV3
import com.yidianmofa.starpool.underwater.v3.JellyRipples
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
private const val ENDING_PANEL_ID = "starpool_ending"
private const val REQ_HAND_PERMISSION = 4101
private const val ORB_X = 0.05f
private const val ORB_Y = 1.76f
private const val ORB_Z = -3.45f
private val poolSerif = FontFamily(Font(R.font.pool_serif))
private const val TITLE_TEXT = "星潭沉眠"
private const val TITLE_SUBTITLE = "深呼吸，跟随那缕微光"
private const val TITLE_SEC = 6.0f

/** 开场标题的透明度：1 秒淡入，停留，最后 1 秒淡出 */
private fun titleAlphaAt(t: Float): Float {
    fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }
    return if (t >= TITLE_SEC) 0f else minOf(smooth(t / 1.0f), 1f - smooth((t - (TITLE_SEC - 1.0f)) / 1.0f))
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun HomeStage() {
    val context = LocalContext.current

    // Unified dual-chapter session; Scene 1 loads immediately while Scene 2 streams in asynchronously
    val session = remember {
        StarPoolSession().apply {
            beginBackgroundDeepLoad()
            configureJourney(EndingSequenceV3.ARRIVE_Z)
        }
    }

    // Scene 1: Astra R28 Shallow Reef
    val fishSystemV3 = remember { FishSchoolSystemV3() }
    val shallowReefShoal = remember { ReefShoalV3() }
    val jellySystemV3 = remember { HeroJellyfishSystemV3() }
    val backgroundJellies = remember { BackgroundJelliesV3() }
    val reefBubbles = remember { ReefBubbles() }

    // Scene 2: Sea03 Living Ocean
    val moon = remember { MoonLife() }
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
    var feedbackWhisper by remember { mutableStateOf<String?>(null) }

    val shallowWorld = remember { Entity() }
    val deepWorld = remember { Entity() }
    // Reveal one group per tick during the opaque hold. All are children of the swim transform.
    val deepLayers = remember { List(3) { Entity().apply { enabled = false } } }

    // 七幕共用浅滩和深海。首次回到水面后保存探索权限。
    val transition = remember { DepthTransitionV3() }
    val story = remember { SevenActs().apply { start(false, session) } }
    val palms = remember { PalmLights() }
    val prefs = remember { context.getSharedPreferences("star_pool", 0) }
    var unlocked by remember { mutableStateOf(prefs.getBoolean("complete", false)) }
    var free by remember { mutableStateOf(false) }
    var chapterTitle by remember { mutableStateOf("") }
    var headingAlpha by remember { mutableStateOf(0f) }
    var whisperAlpha by remember { mutableStateOf(0f) }
    val buttonGate = remember { ForwardButtonGateV3() }
    val ripples = remember { JellyRipples() }
    val guideGlow = remember { GuideGlowV3() }
    var dockControls by remember { mutableStateOf(true) }
    var dockForward by remember { mutableStateOf(true) }
    val ending = remember { EndingSequenceV3() }
    val chapterVeil = remember { ChapterVeilV3() }
    val endingStage = remember { EndingStageV3() }
    val voice = remember { GuideVoice(context.applicationContext) }
    DisposableEffect(voice) { onDispose { voice.release() } }
    val endingAudio = remember { EndingAudioV3(context.applicationContext) }
    val endingTapFlag = remember { booleanArrayOf(false) }
    var endingTapEntity by remember { mutableStateOf<Entity?>(null) }
    var endingPanelEntity by remember { mutableStateOf<Entity?>(null) }
    var endingLine by remember { mutableStateOf<String?>(null) }
    var endingLineAlpha by remember { mutableStateOf(0f) }
    var endTitleAlpha by remember { mutableStateOf(0f) }
    var replayVisible by remember { mutableStateOf(false) }
    var titleAlpha by remember { mutableStateOf(0f) }
    DisposableEffect(endingAudio) { onDispose { endingAudio.release() } }
    val beginMode: (Boolean) -> Unit = { explore ->
        if (unlocked && !transition.active && (ending.showReplay || !ending.locksInput)) {
            ending.reset()
            session.restart(if (explore) "explore" else "replay")
            story.start(explore, session)
            free = explore
            palms.reset()
            moon.reset()
            ripples.clear()
            voice.stop()
            shallowWorld.components.get<TransformComponent>()?.setPosition(Vector3(0f, 0f, 0f))
            activeChapter = session.chapter
            SwimSessionV3.active = session.activeSwim
            Log.i("StarPool", "mode free=$explore")
        }
    }
    val replayFromEnding: () -> Unit = { if (ending.showReplay) beginMode(false) }
    DisposableEffect(Unit) {
        StarPoolHub.onReplayKey = replayFromEnding
        StarPoolHub.onExploreKey = { beginMode(!free) }
        onDispose {
            StarPoolHub.onReplayKey = null
            StarPoolHub.onExploreKey = null
        }
    }

    // 双手划水：有权限且追踪可用时生效；否则保持原有输入方式
    val handInput = remember { HandStrokeInputV3() }
    DisposableEffect(handInput) { onDispose { handInput.stop() } }
    LaunchedEffect(Unit) {
        if (HandStrokeInputV3.ENABLED &&
            context.checkSelfPermission(HandStrokeInputV3.PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            runCatching {
                context.findActivity()?.requestPermissions(arrayOf(HandStrokeInputV3.PERMISSION), REQ_HAND_PERMISSION)
            }.onFailure { Log.w(TAG, "hand permission request failed: ${it.message}") }
        }
    }

    fun touchMoon(ray: Boolean) {
        if (!transition.active && moon.touch(ray)) {
            story.linger()
            val ns = System.nanoTime()
            session.triggerEcoPulse(ns, "moon")
            session.postFeedback(if (ray) "月光鳐从身边掠过" else "星砂鱼游到了身边", ns, "moon")
        }
    }
    val onJellyTap: () -> Unit = {
        if (!transition.active) {
            val nowNs = System.nanoTime()
            val shallow = session.chapter == StarPoolChapter.SHALLOW_REEF
            encounter.trigger(nowNs)
            ripples.trigger(session.chapter)
            session.triggerEcoPulse(nowNs, if (shallow) "shallow_jelly_tap" else "deep_jelly_tap")
            pulseTick++
        }
    }

    DisposableEffect(sceneReady, activeMode, session) {
        if (sceneReady && activeMode == SceneModeV3.V3_FULL) {
            StarPoolHub.active = session
            StarPoolHub.onJellyTap = onJellyTap
            SwimSessionV3.active = session.activeSwim
            StarPoolHub.onQuickInteract = { ch ->
                val nowNs = System.nanoTime()
                if (ch == StarPoolChapter.SHALLOW_REEF) {
                    palms.scatter()
                    encounter.trigger(nowNs)
                    session.triggerEcoPulse(nowNs, "shallow_fish")
                    pulseTick++
                    session.postFeedback("✦ 浅滩鱼群受惊泛起微光", nowNs, "shallow_scatter")
                    Log.i("StarPoolInteract", "shallow fish+jelly ripple triggered")
                } else if (moon.focus != null) {
                    touchMoon(moon.focus == true)
                } else if (session.deepReady) {
                    val swim = session.deepSwim
                    val action = oceanLife.interactNearestBoid(-swim.sceneX, 1.63f-swim.sceneY, -swim.z)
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
            StarPoolHub.onJellyTap = null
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
                    fishSystemV3.leadFish to {
                        val nowNs = System.nanoTime()
                        palms.scatter()
                        session.triggerEcoPulse(nowNs, "lead_fish_tap")
                        session.postFeedback("鱼群散开了，等一等它们", nowNs, "lead_fish_tap")
                    },
                    shallowHeroJelly to onJellyTap,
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
            for ((entity,ray) in moon.targets) targets.add(entity to { touchMoon(ray) })
            targets.add(endingTapEntity to { endingTapFlag[0] = true })
            targets.add(deepHeroJelly to onJellyTap)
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
                    endingAudio.sing(OceanAudio15.isMuted())
                    session.postFeedback("✦ 座头鲸低鸣回响深渊", nowNs, "whale_tap")
                },
            )
            for ((boidId, entity) in deepBoidEntities) {
                targets.add(
                    entity to {
                        val nowNs = System.nanoTime()
                        val swim = session.deepSwim
                        val action = oceanLife.interactBoid(boidId, -swim.sceneX, 1.63f-swim.sceneY, -swim.z)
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
                size = IntSize(1720, 360),
                alignment = AttachmentPanelComponent.Alignment.CENTER,
            ) {
                if (activeMode == SceneModeV3.V3_FULL && sceneReady) {
                    StarPoolDockUi(
                        muted = isMuted,
                        showControls = dockControls,
                        showForward = dockForward,
                        whisperText = feedbackWhisper,
                        whisperAlpha = whisperAlpha,
                        free = free,
                        unlocked = unlocked,
                        deep = activeChapter == StarPoolChapter.DEEP_OCEAN,
                        onMode = { beginMode(!free) },
                        onSwitch = { session.toggleChapter("explore") },
                        onBack = { session.stepSwim(0, -1) },
                        onSwimForward = {
                            if (session.stepSwim(0, 1)) {
                                activeChapter = session.chapter
                                SwimSessionV3.active = session.activeSwim
                            } else if (session.pendingDeepSwitch && !deepReady) {
                                feedbackWhisper = "正在潜入深海..."
                            }
                            val s = session.activeSwim
                            Log.i("ReefSwim", "input=HUD_FORWARD chapter=${session.chapter} targetWorld=${s.targetX},${s.targetZ}")
                        },
                        onToggleMute = {
                            val nowMuted = OceanAudio15.toggleMute()
                            session.setMutedState(nowMuted)
                            isMuted = nowMuted
                        },
                    )
                }
            }
            AttachmentPanel(
                id = ENDING_PANEL_ID,
                style = AttachmentPanelStyle(
                    backgroundMaterial = Material.None,
                    cornerRadius = 32.dp,
                ),
                size = IntSize(2140, 540),
                alignment = AttachmentPanelComponent.Alignment.CENTER,
            ) {
                if (activeMode == SceneModeV3.V3_FULL && sceneReady) {
                    StarPoolEndingUi(
                        line = endingLine,
                        lineAlpha = endingLineAlpha,
                        endTitleAlpha = endTitleAlpha,
                        showReplay = replayVisible,
                        titleAlpha = titleAlpha,
                        onReplay = replayFromEnding,
                        chapter = chapterTitle,
                        chapterAlpha = headingAlpha,
                        onExplore = { beginMode(true) },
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
                            fishSystemV3.leadFish?.enableSpatialTap(0.15f, 0f, "lead_fish")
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
                                setPosition(Vector3(ORB_X, ORB_Y, ORB_Z))
                                setScaleVector(Vector3(1.15f, 1.15f, 1.15f))
                            }
                            if (orb.enableSpatialTap(0.55f, 0f, "shallow_portal")) {
                                shallowPortalOrb = orb
                            }
                            shallowWorld.addChild(orb)
                            guideGlow.build { shallowWorld.addChild(it) }
                            r28Bundle.close()
                        }

                        // Prepare disabled deepWorld container cleanly under root before first frame
                        deepWorld.enabled = false
                        for (layer in deepLayers) deepWorld.addChild(layer)
                        content.addEntity(deepWorld)
                        shallowWorld.enabled = true

                        attachments.entity(DOCK_PANEL_ID)?.let { dock ->
                            dock.components.get<TransformComponent>()?.apply {
                                setPosition(Vector3(0f, 1.34f, -1.58f))
                                setQuaternion(EulerAngles(-10f, 0f, 0f).toQuat())
                                setScaleVector(Vector3(1.42f, 1.42f, 1.42f))
                            }
                            dock.enabled = session.hudVisible
                            content.addEntity(dock)
                            dockEntity = dock
                        }
                        chapterVeil.build { content.addEntity(it) }
                        palms.build { content.addEntity(it) }
                        ripples.build { content.addEntity(it) }
                        attachments.entity(ENDING_PANEL_ID)?.let { panel ->
                            panel.components.get<TransformComponent>()?.apply {
                                setPosition(Vector3(0f, 1.39f, -1.40f))
                                setQuaternion(EulerAngles(-8f, 0f, 0f).toQuat())
                                setScaleVector(Vector3(1.30f, 1.30f, 1.30f))
                            }
                            panel.enabled = false
                            content.addEntity(panel)
                            endingPanelEntity = panel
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
                val (reef, shoals, wildlife) = deepLayers
                shallows.spawn({ shoals.addChild(it) }, sea03Bundle)
                leePocket.spawn({ shoals.addChild(it) }, sea03Bundle)
                flanks.spawn({ shoals.addChild(it) }, sea03Bundle)
                oceanLife.spawn({ wildlife.addChild(it) }, sea03Bundle, { reef.addChild(it) })
                moon.spawn { deepWorld.addChild(it) }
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
            if (endingStage.build { deepWorld.addChild(it) }) {
                endingTapEntity = endingStage.tapTarget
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
        var dockShown = session.hudVisible
        var shownChapter = session.chapter
        var nextLayer = deepLayers.size
        var appliedOffsetY = 0f
        var lastStrokes = session.strokeCount
        var previousAct: Act? = null
        var previousWhisper: String? = null
        var whisperAge = 0f
        var endingPanelShown = false
        var captionLow = false
        var dockLowering = 0f

        var handRetrySec = 1.5f
        // Sample update cadence independently of the headset compositor.
        var sampleNs = startNs
        var loops = 0
        var worstMs = 0
        var slowLoops = 0
        var workNs = 0L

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
                    if (!transition.active || story.act != Act.ARRIVAL) story.tick(dt, session, ending)
                    if (story.act != previousAct) {
                        previousAct = story.act
                        if (story.act == Act.WHALE) endingAudio.sing(OceanAudio15.isMuted())
                        chapterTitle = story.act.title
                        Log.i("StarPool", "act=$previousAct elapsed=$t")
                    }
                    val currentChapter = session.chapter
                    if (currentChapter != lastAppliedChapter) {
                        // 两幕是同一片海的上下两层：去深水是下沉变暗，回浅滩是上浮变亮
                        val dir = if (currentChapter == StarPoolChapter.DEEP_OCEAN) {
                            DepthTransitionV3.Direction.SINK
                        } else {
                            DepthTransitionV3.Direction.RISE
                        }
                        transition.start(dir)
                        chapterVeil.tint(dir)
                        SwimSessionV3.active = session.activeSwim
                        activeChapter = currentChapter
                        lastAppliedChapter = currentChapter
                        wasDeepIdle = false
                        Log.i("StarPool", "StarPool chapter=$currentChapter via=${session.lastSwitchReason} transition=$dir")
                    }
                    var worldDirty = false
                    if (transition.active) {
                        if (transition.tick(dt)) {
                            val enterDeep = (lastAppliedChapter == StarPoolChapter.DEEP_OCEAN) && deepReady
                            shallowWorld.enabled = !enterDeep
                            deepWorld.enabled = enterDeep
                            nextLayer = if (enterDeep) 0 else deepLayers.size
                            if (!enterDeep) for (layer in deepLayers) layer.enabled = false
                            shownChapter = if (enterDeep) StarPoolChapter.DEEP_OCEAN else StarPoolChapter.SHALLOW_REEF
                            if (enterDeep) {
                                moon.reset()
                                oceanLife.cueWhalePass()
                                endingAudio.sing(OceanAudio15.isMuted())
                            }
                            worldDirty = true
                            Log.i("StarPool", "StarPool shown=$shownChapter")
                        } else if (nextLayer < deepLayers.size) {
                            deepLayers[nextLayer++].enabled = true
                        }
                        chapterVeil.set(transition.veil)
                    }
                    if (appliedOffsetY != transition.offsetY) {
                        appliedOffsetY = transition.offsetY
                        worldDirty = true
                    }

                    if (hudVisible != session.hudVisible) {
                        hudVisible = session.hudVisible
                    }
                    // 开场先只有标题，标题淡出后底栏才出现
                    val opening = story.act == Act.ARRIVAL && story.time < TITLE_SEC && !transition.active
                    titleAlpha = if (opening) (titleAlphaAt(story.time) * 24f).toInt() / 24f else 0f
                    headingAlpha = if (opening) 0f else (story.headingAlpha * 24f).toInt() / 24f
                    val titleShowing = opening || headingAlpha > 0f
                    val drifting = transition.active || !story.swims
                    val lower = if (currentChapter == StarPoolChapter.DEEP_OCEAN)
                        DeepRoute.ease(session.deepSwim.z / 1.35f) +
                            .65f * DeepRoute.ease((session.deepSwim.z - 9f) / 3f) else 0f
                    if (lower != dockLowering) {
                        dockLowering = lower
                        dockEntity?.components?.get<TransformComponent>()?.setPosition(
                            Vector3(0f, 1.34f - .21f * lower, -1.58f)
                        )
                    }
                    val dockWanted = session.hudVisible && !ending.locksInput && !titleShowing && !transition.active
                    val controlsNow = !transition.active && !(story.act == Act.LIGHT && story.time >= 46f)
                    if (dockControls != controlsNow) dockControls = controlsNow
                    if (dockShown != dockWanted) {
                        dockShown = dockWanted
                        dockEntity?.enabled = dockWanted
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

                    // 双手划水：权限弹窗关闭后才会启动成功，所以定时重试
                    if (HandStrokeInputV3.ENABLED) {
                        if (!handInput.started) {
                            handRetrySec += dt
                            if (handRetrySec >= 1.5f) {
                                handRetrySec = 0f
                                handInput.tryStart(context)
                            }
                        } else {
                            val stroked = handInput.poll(dt)
                            val crossed = session.handStroke(handInput.pushMeters, handInput.pulling, stroked)
                            buttonGate.tick(dt, handInput.handsVisible, stroked, canSwim = !drifting && !titleShowing && !ending.locksInput)
                            if (stroked) {
                                val s = session.activeSwim
                                Log.i("ReefSwim", "input=HAND_STROKE act=${story.act} locked=${session.inputLocked} crossed=$crossed chapter=${session.chapter} targetWorld=${s.targetX},${s.targetZ}")
                            }
                        }
                    }
                    endingAudio.panSong(dt, handInput.soundPan(oceanLife.whaleX, oceanLife.whaleZ), OceanAudio15.isMuted())
                    val usingHands = handInput.started && buttonGate.usingHands
                    val forwardNow = !drifting && (!usingHands || buttonGate.showButton) && (if (currentChapter == StarPoolChapter.DEEP_OCEAN)
                        session.deepSwim.targetZ < session.deepForwardLimit - 0.01f
                    else free || session.shallowSwim.targetZ < session.shallowLimit)
                    if (dockForward != forwardNow) dockForward = forwardNow

                    // 任何输入方式前进一下，都给一声轻微的划水声
                    if (session.strokeCount != lastStrokes) {
                        lastStrokes = session.strokeCount
                        endingAudio.playSwim(OceanAudio15.isMuted())
                        if (session.earlySwim) palms.strokeFlash()
                    }

                    val cue = story.cue
                    val feedback = session.activeFeedback(nowNs)
                    voice.update(dt, story, handInput.started, forwardNow, ending)
                    val whisperNow = feedback ?: voice.subtitle ?: if (currentChapter == StarPoolChapter.DEEP_OCEAN) moon.hint else null
                    if (previousWhisper != whisperNow) {
                        previousWhisper = whisperNow
                        feedbackWhisper = whisperNow
                        whisperAge = 0f
                    }
                    whisperAge += dt
                    val remaining = if (cue != null && feedback == null && voice.subtitle != null) cue.at + cue.duration - story.time else 1f
                    whisperAlpha = (minOf(whisperAge, remaining).coerceIn(0f, 0.65f) * 32f).toInt() / 21f
                    if (palms.update(handInput.leftPalm, handInput.rightPalm, story, dt, t, transition.veil)) {
                        session.triggerEcoPulse(nowNs, "palm_light")
                    }

                    val ecoPulse = session.ecoPulseEnvelope(nowNs)
                    val tapResp = maxOf(encounter.response(nowNs), ecoPulse)

                    if (shownChapter == StarPoolChapter.SHALLOW_REEF || !deepReady) {
                        val swim = session.shallowSwim
                        val moved = swim.advance(dt)
                        if (moved || worldDirty) {
                            shallowWorld.components.get<TransformComponent>()
                                ?.setPosition(Vector3(swim.x, transition.offsetY, swim.z))
                            if (moved && swim.idle && (free || swim.z >= 2.39f)) Log.i("ReefSwim", "settledWorld=${swim.x},${swim.z}")
                        }
                        fishSystemV3.guide(story, palms, swim, dt, t)
                        fishSystemV3.update(dt, t)
                        shallowReefShoal.update(dt, swim)
                        jellySystemV3.update(t, tapResp, story.jelly, story.breath, swim.z)
                        if (palms.touches(jellySystemV3.position, swim, t)) {
                            onJellyTap()
                        }
                        if (ripples.active) ripples.update(dt, shownChapter, jellySystemV3.position, swim,
                            transition.offsetY, 1f - 0.57f * story.jelly)
                        backgroundJellies.update(t)
                        reefBubbles.update(t)
                        val beacon = when (story.act) {
                            Act.ARRIVAL -> 0.24f
                            Act.BREATH -> 0.24f * (1f-story.jelly)
                            Act.FISH -> 0.24f + 0.76f * ((story.time-29f)/9f).coerceIn(0f,1f)
                            Act.RETURN -> 0.3f
                            else -> 1f
                        }
                        val orbX = ORB_X + 0.04f * sin(t * 0.65f)
                        val orbY = ORB_Y + 0.055f * sin(t * 1.1f) + 0.06f * ecoPulse
                        shallowPortalOrb?.components?.get<TransformComponent>()?.apply {
                            setPosition(Vector3(orbX, orbY, ORB_Z))
                            val s = 0.01f + beacon * (1.5f + 0.14f * sin(t * 1.4f) + 0.25f * ecoPulse)
                            setScaleVector(Vector3(s, s, s))
                        }
                        guideGlow.update(orbX, orbY, ORB_Z, t, (swim.z / session.shallowPortalZ).coerceIn(0f, 1f), beacon)
                        OceanAudio15.advance(dt, 0f, tapResp, isDeepChapter = currentChapter == StarPoolChapter.DEEP_OCEAN)
                    } else {
                        val swim = session.deepSwim
                        val moved = swim.advance(dt)
                        moon.update(swim,dt)
                        if (moved || worldDirty) {
                            deepWorld.components.get<TransformComponent>()
                                ?.setPosition(Vector3(swim.sceneX, swim.sceneY + transition.offsetY, swim.z))
                            if (swim.idle && !wasDeepIdle) {
                                Log.i("ReefSwim", "settledWorld=${swim.x},${swim.z}")
                            }
                            wasDeepIdle = swim.idle
                        }
                        shallows.update(t, swim)
                        leePocket.update(t, swim.z)
                        flanks.update(t, swim.sceneX, swim.z)
                        oceanLife.update(t, swim.sceneX, swim.z, tapResp, ecoPulse)
                        if (ripples.active) ripples.update(dt, shownChapter, oceanLife.jellyCenter, swim,
                            swim.sceneY + transition.offsetY, 1.12f)
                        OceanAudio15.advance(dt, swim.z, tapResp, isDeepChapter = currentChapter == StarPoolChapter.DEEP_OCEAN)
                    }

                    // ---- 结尾流程 ----
                    val inDeep = (story.act == Act.LIGHT || free) && currentChapter == StarPoolChapter.DEEP_OCEAN && deepReady
                    val tappedBeing = endingTapFlag[0]
                    endingTapFlag[0] = false
                    val endingEvent = ending.tick(dt, inDeep, session.deepSwim.z, tappedBeing,
                        allowHealing = story.allowHealing)
                    if (endingEvent == EndingEvent.ENDED && !unlocked) {
                        prefs.edit().putBoolean("complete", true).apply()
                        unlocked = true
                    }
                    if (endingEvent == EndingEvent.RISE_STARTED) session.surface()
                    session.inputLocked = ending.locksInput || transition.locksInput || !story.swims ||
                        session.chapter != lastAppliedChapter
                    if (endingEvent != null) {
                        endingAudio.onEvent(endingEvent, ending.lineIndex, OceanAudio15.isMuted())
                        Log.i("StarPoolEnding", "event=$endingEvent phase=${ending.phase} line=${ending.lineIndex} swimZ=${session.deepSwim.z}")
                    }
                    endingStage.apply(ending, t)

                    val duringVision = ending.phase == EndingPhase.HEALING || ending.phase == EndingPhase.RISING
                    if (captionLow != duringVision) {
                        captionLow = duringVision
                        endingPanelEntity?.components?.get<TransformComponent>()?.setPosition(
                            Vector3(0f, if (duringVision) .94f else 1.39f, -1.40f)
                        )
                    }
                    val panelWanted = ending.locksInput || titleShowing
                    if (endingPanelShown != panelWanted) {
                        endingPanelShown = panelWanted
                        endingPanelEntity?.enabled = panelWanted
                    }
                    val lineNow = if (story.act == Act.RETURN && cue != null) cue.text else ending.lineText
                    if (endingLine != lineNow) endingLine = lineNow
                    val alphaNow = if (story.act == Act.RETURN && cue != null) whisperAlpha else (ending.lineAlpha * 20f).toInt() / 20f
                    if (endingLineAlpha != alphaNow) endingLineAlpha = alphaNow
                    val endTitleNow = (ending.endTitleAlpha * 20f).toInt() / 20f
                    if (endTitleAlpha != endTitleNow) endTitleAlpha = endTitleNow
                    val replayNow = ending.showReplay
                    if (replayVisible != replayNow) replayVisible = replayNow
                }

                else -> Unit
            }

            val endNs = System.nanoTime()
            val gapMs = (dt * 1000f).toInt()
            worstMs = maxOf(worstMs, gapMs)
            if (gapMs >= 33) slowLoops++
            workNs += endNs - nowNs
            loops++
            if (endNs - sampleNs >= 2_000_000_000L) {
                Log.i("Sea03", "tick $shownChapter veil=${transition.active} n=$loops worstMs=$worstMs slow33=$slowLoops avgWorkUs=${workNs / loops / 1000}")
                sampleNs = endNs
                loops = 0
                worstMs = 0
                slowLoops = 0
                workNs = 0L
            }
            // Count work towards the update budget. Always yield to input and Compose.
            val workMs = (endNs - nowNs) / 1_000_000L
            delay((17L - workMs).coerceIn(4L, 14L))
        }
    }
}

@Composable
private fun StarPoolDockUi(
    muted: Boolean,
    showControls: Boolean,
    showForward: Boolean,
    whisperText: String?,
    whisperAlpha: Float,
    free: Boolean,
    unlocked: Boolean,
    deep: Boolean,
    onMode: () -> Unit,
    onSwitch: () -> Unit,
    onBack: () -> Unit,
    onSwimForward: () -> Unit,
    onToggleMute: () -> Unit,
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { handleStarPoolKeyEvent(it.nativeKeyEvent) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.height(76.dp).alpha(whisperAlpha), contentAlignment = Alignment.Center) {
                if (whisperText != null) {
                    Box(Modifier.width(920.dp).height(76.dp).background(Brush.horizontalGradient(
                        listOf(Color.Transparent, Color(0x99022232), Color(0xB8021A2B), Color(0x99022232), Color.Transparent)
                    )), contentAlignment = Alignment.Center) {
                        Text(whisperText, color = Color(0xFFFFF9E8), style = segStyle.copy(
                            fontFamily = poolSerif, fontSize = 32.sp, letterSpacing = 2.sp,
                            shadow = Shadow(Color(0xFF021828), Offset(0f, 2f), 7f)))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 漂浮和过渡时只留提示文字，不放按钮
            if (!showControls) {
                Spacer(Modifier.height(56.dp))
                return@Column
            }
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
                    if (unlocked) {
                        TideButton(if (free) "重温旅程" else "自由探索", onMode)
                        if (free) {
                            TideButton(if (deep) "回浅滩" else "去深海", onSwitch)
                            TideButton("后退", onBack)
                        }
                    }
                    if (showForward) {
                        Button(
                            onClick = onSwimForward,
                            size = ButtonDefaults.buttonSize(width = 92.dp, height = 42.dp),
                            shape = RoundedCornerShape(21.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0x4ADBF6FF),
                                contentColor = Color.White,
                            ),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ForwardIcon(modifier = Modifier.size(16.dp), tint = Color.White)
                                Text("前行", style = segStyle, color = Color.White)
                            }
                        }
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

                }
            }
        }
    }
}

@Composable
private fun StarPoolEndingUi(
    line: String?,
    lineAlpha: Float,
    endTitleAlpha: Float,
    showReplay: Boolean,
    titleAlpha: Float,
    onReplay: () -> Unit,
    onExplore: () -> Unit,
    chapter: String,
    chapterAlpha: Float,
) {
    // 这个面板也可能拿到键盘焦点，和底栏一样把按键转给统一的处理函数
    val panelView = LocalView.current
    DisposableEffect(panelView) {
        val listener = android.view.View.OnUnhandledKeyEventListener { _, event ->
            handleStarPoolKeyEvent(event)
        }
        panelView.addOnUnhandledKeyEventListener(listener)
        onDispose {
            panelView.removeOnUnhandledKeyEventListener(listener)
        }
    }
    PicoTheme {
        val textShadowStyle = PicoTheme.typography.titleMedium.copy(fontFamily = poolSerif, letterSpacing = 4.sp)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { handleStarPoolKeyEvent(it.nativeKeyEvent) },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when {
                endTitleAlpha > 0f -> {
                    val a = endTitleAlpha.coerceIn(0f, 1f)
                    Text(
                        text = EndingSequenceV3.END_TITLE,
                        style = textShadowStyle.copy(
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(Color(0xFF04202C).copy(alpha = a), Offset(0f, 2f), 22f),
                        ),
                        color = Color.White.copy(alpha = a),
                    )
                    Spacer(Modifier.height(22.dp))
                    // 按钮没出来前先占住位置，标题不会跳
                    if (!showReplay) Spacer(Modifier.height(52.dp)) else Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        TideButton("再来一次", onReplay)
                        TideButton("自由探索", onExplore)
                    }
                }
                chapterAlpha > 0f -> {
                    Column(Modifier.alpha(chapterAlpha), horizontalAlignment = Alignment.CenterHorizontally) {
                        StarRule()
                        Text(chapter, color = Color(0xFFFFF4D2), style = textShadowStyle.copy(
                            fontSize = 54.sp, letterSpacing = 10.sp,
                            shadow = Shadow(Color(0xFF052137), Offset(0f, 3f), 14f)))
                    }
                }
                titleAlpha > 0f -> {
                    val a = titleAlpha.coerceIn(0f, 1f)
                    StarRule(a)
                    Text(
                        text = TITLE_TEXT,
                        style = textShadowStyle.copy(
                            fontSize = 70.sp, letterSpacing = 12.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(Color(0xFF04202C).copy(alpha = a), Offset(0f, 2f), 24f),
                        ),
                        color = Color.White.copy(alpha = a),
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = TITLE_SUBTITLE,
                        style = textShadowStyle.copy(
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(Color(0xFF04202C).copy(alpha = a), Offset(0f, 2f), 16f),
                        ),
                        color = Color(0xFFEAF8FF).copy(alpha = a * 0.92f),
                    )
                }
                line != null -> {
                    val a = (lineAlpha * 0.95f).coerceIn(0f, 1f)
                    Text(
                        text = line,
                        modifier = Modifier.background(Brush.horizontalGradient(
                            listOf(Color.Transparent, Color(0xBF021728).copy(alpha=0.74f*a), Color(0xBF021728).copy(alpha=0.74f*a), Color.Transparent)
                        )).padding(horizontal = 68.dp, vertical = 10.dp),
                        style = textShadowStyle.copy(
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Medium,
                            shadow = Shadow(Color(0xFF04202C).copy(alpha = a), Offset(0f, 2f), 22f),
                        ),
                        color = Color.White.copy(alpha = a),
                    )
                }
            }
        }
    }
}

@Composable
private fun ForwardIcon(modifier: Modifier, tint: Color) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = w * 0.14f
        val chevron = Path().apply {
            moveTo(w * 0.18f, h * 0.62f)
            lineTo(w * 0.50f, h * 0.26f)
            lineTo(w * 0.82f, h * 0.62f)
        }
        drawPath(path = chevron, color = tint, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
private fun TideButton(label: String, action: () -> Unit) {
    Button(onClick = action, size = ButtonDefaults.buttonSize(width = 150.dp, height = 48.dp),
        shape = RoundedCornerShape(24.dp), contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xB51A485B), contentColor = Color.White)) {
        Text(label, color = Color(0xFFFFEDBD), style = PicoTheme.typography.titleMedium.copy(
            fontFamily = poolSerif, fontSize = 22.sp, letterSpacing = 2.sp))
    }
}

@Composable
private fun StarRule(opacity: Float = 1f) {
    Canvas(Modifier.width(410.dp).height(42.dp).alpha(opacity)) {
        val gold = Color(0xFFFFDF95)
        val c = center
        val r = size.height * 0.44f
        for (side in listOf(-1f, 1f)) {
            val start = Offset(c.x + side * r * 1.7f, c.y)
            val end = Offset(c.x + side * c.x, c.y)
            drawLine(Brush.linearGradient(listOf(gold, Color.Transparent), start, end), start, end, 1.5.dp.toPx())
            drawCircle(gold, 2.dp.toPx(), Offset(c.x + side * r * 1.3f, c.y))
        }
        drawPath(Path().apply {
            moveTo(c.x, c.y-r)
            lineTo(c.x+r*.23f, c.y-r*.21f)
            lineTo(c.x+r, c.y)
            lineTo(c.x+r*.23f, c.y+r*.21f)
            lineTo(c.x, c.y+r)
            lineTo(c.x-r*.23f, c.y+r*.21f)
            lineTo(c.x-r, c.y)
            lineTo(c.x-r*.23f, c.y-r*.21f)
            close()
        }, gold)
    }
}
