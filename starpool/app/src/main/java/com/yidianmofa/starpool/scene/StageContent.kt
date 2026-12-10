package com.yidianmofa.starpool.scene

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pico.spatial.core.container.SpatialViewContent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.LookAtComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.event.SceneEvents
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.IconButton
import com.pico.spatial.ui.design.IconButtonDefaults
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.yidianmofa.starpool.audio.AudioManager
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.interaction.EmbraceDetector
import com.yidianmofa.starpool.interaction.OrbGuide
import com.yidianmofa.starpool.interaction.SwimEngine
import com.yidianmofa.starpool.perception.HandTracking
import com.yidianmofa.starpool.perception.RoomScan
import com.yidianmofa.starpool.state.ExperienceState
import com.yidianmofa.starpool.state.StarPoolUiState
import com.yidianmofa.starpool.state.StateMachine
import com.yidianmofa.starpool.state.SwimIntensity
import com.yidianmofa.starpool.state.WaterZone
import kotlinx.coroutines.launch

private const val TAG = "STARP_STAGE"
private const val PERM_HAND = "com.picovr.permission.HAND_TRACKING"
private const val PERM_SPATIAL = "com.picovr.permission.SPATIAL_DATA"
private const val REQ_PERMISSIONS = 1001
private const val HUD_ATTACHMENT_ID = "starpool_hud"
private const val DEBUG_BROADCAST_ACTION = "com.yidianmofa.starpool.DEMO_CMD"

/**
 * 星潭沉眠主舞台控制器（单 StageStyle.Mixed 容器）：
 * - 统一装配 Gloria 水彩 3D 场景、生物、光球、光之人形、原生粒子与空间音频
 * - 通过 SceneEvents.Update 以 72Hz 驱动手部追踪 -> 划水/拥抱 -> 状态机 -> 视觉渲染
 * - 通过放大后的 AttachmentPanel 挂载清晰可读的 2m 悬浮字幕与模拟器友好交互按钮
 */
@Composable
fun StageContent() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navigator = LocalSpatialNavigator.current
    val coroutineScope = rememberCoroutineScope()

    val controller = remember(context) { StarPoolController(context.applicationContext) }
    val uiState by controller.stateMachine.uiState.collectAsState()

    LaunchedEffect(Unit) {
        val activity = context.findActivity()
        val handOk = ContextCompat.checkSelfPermission(context, PERM_HAND) == PackageManager.PERMISSION_GRANTED
        val spatialOk = ContextCompat.checkSelfPermission(context, PERM_SPATIAL) == PackageManager.PERMISSION_GRANTED
        if ((!handOk || !spatialOk) && activity != null) {
            val missing = buildList {
                if (!handOk) add(PERM_HAND)
                if (!spatialOk) add(PERM_SPATIAL)
            }.toTypedArray()
            runCatching { ActivityCompat.requestPermissions(activity, missing, REQ_PERMISSIONS) }
        }
        controller.startPerception(spatialPermissionGranted = spatialOk)
    }

    // 注册便捷模拟器联调广播（adb shell am broadcast -a com.yidianmofa.starpool.DEMO_CMD --es cmd next|swim|reset）
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.getStringExtra("cmd")) {
                    "next" -> controller.demoNextStep()
                    "swim" -> controller.demoSwimPulse()
                    "reset" -> controller.resetExperience()
                    "toggle_debug" -> controller.stateMachine.toggleDebugBar()
                    "toggle_3dgs" -> controller.toggle3dgsMode()
                }
            }
        }
        val filter = IntentFilter(DEBUG_BROADCAST_ACTION)
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> controller.onPause()
                Lifecycle.Event.ON_RESUME -> {
                    val handOk = ContextCompat.checkSelfPermission(context, PERM_HAND) == PackageManager.PERMISSION_GRANTED
                    val spatialOk = ContextCompat.checkSelfPermission(context, PERM_SPATIAL) == PackageManager.PERMISSION_GRANTED
                    controller.onResume(handOk, spatialOk)
                }
                Lifecycle.Event.ON_DESTROY -> controller.release()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }

    SpatialView(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        attachments = {
            AttachmentPanel(HUD_ATTACHMENT_ID) {
                StarPoolHudOverlay(
                    uiState = uiState,
                    onRequestPermissionRetry = {
                        val activity = context.findActivity()
                        if (activity != null) {
                            ActivityCompat.requestPermissions(activity, arrayOf(PERM_HAND, PERM_SPATIAL), REQ_PERMISSIONS)
                        }
                    },
                    onEnableRayFallback = { controller.stateMachine.enableRayFallbackMode() },
                    onConfirmSafety = {
                        val spatialOk = ContextCompat.checkSelfPermission(context, PERM_SPATIAL) == PackageManager.PERMISSION_GRANTED
                        controller.stateMachine.confirmBootAndPermissions(
                            handGranted = true,
                            spatialGranted = spatialOk,
                        )
                    },
                    onDemoNext = { controller.demoNextStep() },
                    onDemoSwim = { controller.demoSwimPulse() },
                    onToggleDebug = { controller.stateMachine.toggleDebugBar() },
                    onToggle3dgs = { controller.toggle3dgsMode() },
                    onReplay = { controller.resetExperience() },
                    onCloseApp = {
                        coroutineScope.launch {
                            runCatching { navigator.closeStage() }
                            context.findActivity()?.finish()
                        }
                    },
                )
            }
        },
    ) { content, attachments ->
        controller.attachScene(content, attachments.entity(HUD_ATTACHMENT_ID))
    }
}

private class StarPoolController(private val appContext: Context) {
    val sceneRoot = Entity().apply { setName("StarPoolRoot") }
    private val hudAnchor = Entity().apply {
        setName("HudAnchor")
        components[TransformComponent::class.java]?.setPosition(Vector3(0f, 0f, -1.9f))
        components[LookAtComponent::class.java] = LookAtComponent()
        components[LookAtComponent::class.java]?.apply {
            setViewerAsTarget()
            alignLocalUpToWorldUp = true
        }
    }

    private val audioManager = AudioManager(appContext)
    private val assetLoader = AssetLoader(appContext)
    private val handTracking = HandTracking(sceneRoot)
    private val swimEngine = SwimEngine()
    private val embraceDetector = EmbraceDetector()

    private val world = WatercolorWorld(sceneRoot)
    private val gaussianSplatWorld = GaussianSplatWorld(appContext)
    private val creatures = Creatures(world.worldRoot, sceneRoot)
    private val lightBeing = LightBeing(world.worldRoot)
    private val orbGuide = OrbGuide(sceneRoot)
    private val waterFx = WaterFx(sceneRoot)

    private lateinit var roomScan: RoomScan
    val stateMachine: StateMachine

    private var sceneAttached = false
    private var hudFollowPos = Vector3(0f, 0f, -1.9f)

    init {
        stateMachine = StateMachine(
            onStateEnter = { _, next ->
                audioManager.onStateChanged(next)
                if (next == ExperienceState.DIVING) {
                    waterFx.triggerDiveSplash(handTracking.hmdPosition)
                }
            },
            onHealingStageStart = { stageIndex ->
                audioManager.playHealingStage(stageIndex)
            },
        )
        roomScan = RoomScan(
            sceneRoot = sceneRoot,
            onProfileUpdated = { profile ->
                stateMachine.updateRoomProfile(profile)
                world.alignToFloor(profile.floorY)
            },
            onScanRatioUpdated = { ratio ->
                stateMachine.updateScanProgress(ratio)
            },
        )
        roomScan.attachToScene()
        handTracking.attachToScene()
        sceneRoot.addChild(hudAnchor)
        world.alignToFloor(Tuning.FALLBACK_FLOOR_Y)
    }

    suspend fun attachScene(
        content: SpatialViewContent,
        hudPanelEntity: Entity?,
    ) {
        if (sceneAttached) return
        sceneAttached = true

        hudPanelEntity?.let { panel ->
            panel.components[TransformComponent::class.java]?.apply {
                setPosition(Vector3.ZERO)
                // 位于用户前方 1.22m，遵循 PICO OS 6 与 visionOS 空间 UI 舒适视距与锐利字号
                setScaleVector(Vector3(1.62f))
            }
            hudAnchor.addChild(panel)
        }
        content.addEntity(sceneRoot)
        gaussianSplatWorld.attachToContent(content)

        world.tryAttachTripoCave(assetLoader)

        content.subscribe(SceneEvents.Update::class.java) { event ->
            val dt = event.deltaTime.coerceIn(0.001f, 0.05f)
            tickFrame(dt)
        }
        Log.i(TAG, "StarPool 3D watercolor scene attached & 72Hz loop started")
    }

    fun startPerception(spatialPermissionGranted: Boolean) {
        handTracking.start()
        roomScan.start(spatialPermissionGranted)
    }

    private fun tickFrame(dt: Float) {
        val state = stateMachine.current
        val showHands = state in setOf(
            ExperienceState.HAND_CALIBRATION,
            ExperienceState.SHORE,
            ExperienceState.DIVING,
            ExperienceState.FLOATING,
            ExperienceState.GUIDED,
            ExperienceState.ARRIVAL,
            ExperienceState.EMBRACING,
        )
        val sample = handTracking.sample(dt, showHandsVisual = showHands)
        val floorY = roomScan.currentProfile.floorY

        val needHands = state in setOf(
            ExperienceState.HAND_CALIBRATION,
            ExperienceState.SHORE,
            ExperienceState.FLOATING,
            ExperienceState.GUIDED,
            ExperienceState.ARRIVAL,
            ExperienceState.EMBRACING,
        )
        stateMachine.updateHandHint(if (needHands && !stateMachine.uiState.value.rayFallbackMode) handTracking.softHint else null)

        val bothPinching = sample.leftPinchReady && sample.rightPinchReady &&
            sample.leftPinchValue > Tuning.PINCH_THRESHOLD &&
            sample.rightPinchValue > Tuning.PINCH_THRESHOLD

        val canSwim = state == ExperienceState.FLOATING || state == ExperienceState.GUIDED
        val swimResult = if (canSwim) {
            swimEngine.tick(
                dt = dt,
                sample = sample,
                camForward = handTracking.hmdForward,
                canAdvanceCourse = state == ExperienceState.GUIDED,
                zone = stateMachine.uiState.value.waterZone,
                pausedByHandLoss = handTracking.handsPausedSwimming,
                rayFallbackImpulse = stateMachine.uiState.value.rayFallbackMode && sample.aimTriggerActive,
            )
        } else {
            null
        }

        if (swimResult != null) {
            if (swimResult.strokeTriggered) {
                stateMachine.onValidSwimStroke()
                audioManager.playSwim(swimResult.intensity)
                waterFx.spawnSwimBubbles(swimResult.intensity, swimResult.activeHandPos)
                if (state == ExperienceState.GUIDED) {
                    orbGuide.triggerSwimPulse()
                    audioManager.playOrbPulse()
                }
            }
            if (swimResult.hitBoundary) {
                audioManager.playBoundaryBlocked()
                waterFx.spawnSwimBubbles(SwimIntensity.LIGHT, swimResult.activeHandPos)
            }
            if (state == ExperienceState.GUIDED) {
                world.updateCoursePosition(swimResult.traveledMeters)
                stateMachine.updateCourseProgress(swimResult.progress)
            }
        }

        val isEmbracing = if (state == ExperienceState.ARRIVAL || state == ExperienceState.EMBRACING) {
            embraceDetector.tick(dt, sample, floorY, handTracking.hmdForward)
        } else {
            embraceDetector.reset()
            false
        }

        stateMachine.tick(
            dt = dt,
            handsStable = sample.handsVisibleCount >= 2,
            bothPinching = bothPinching,
            aimFallbackTrigger = sample.aimTriggerActive,
            isEmbracing = isEmbracing,
            hasRealPlanes = roomScan.hasRealPlanes,
        )

        val wireAlpha = when (stateMachine.current) {
            ExperienceState.SCANNING -> 1f
            ExperienceState.HAND_CALIBRATION -> (1f - stateMachine.stateElapsedSec).coerceIn(0f, 1f)
            else -> 0f
        }
        roomScan.setWireframeVisibility(wireAlpha)

        val worldAlpha = stateMachine.worldFadeAlpha
        val progress = stateMachine.worldProgress
        val preCue = stateMachine.uiState.value.orbPreCueActive

        gaussianSplatWorld.tick(
            dt = dt,
            state = stateMachine.current,
            courseProgress = progress,
            shoreFadeAlpha = stateMachine.shoreFadeAlpha,
            worldFadeAlpha = worldAlpha,
            healingStageIndex = stateMachine.healingStageIndex,
            bloomIntensity = stateMachine.bloomIntensity,
            hmdPos = handTracking.hmdPosition,
            hmdForward = handTracking.hmdForward,
        )
        val use3dgsShore = gaussianSplatWorld.isShore3dgsActive()
        val use3dgsUnderwater = gaussianSplatWorld.isUnderwater3dgsActive()

        world.tick(
            dt = dt,
            worldFadeAlpha = worldAlpha,
            shoreFadeAlpha = stateMachine.shoreFadeAlpha,
            courseProgress = progress,
            bloomIntensity = stateMachine.bloomIntensity,
            swimVelocity = swimResult?.velocity ?: 0f,
            use3dgsShore = use3dgsShore,
            use3dgsUnderwater = use3dgsUnderwater,
        )
        if (!use3dgsUnderwater) {
            creatures.tick(
                dt = dt,
                worldFadeAlpha = worldAlpha,
                worldOffsetZ = swimEngine.traveledMeters,
                floorY = floorY,
                sample = sample,
                preCueTurnForward = preCue,
            )
            lightBeing.tick(
                dt = dt,
                state = stateMachine.current,
                worldFadeAlpha = worldAlpha,
                courseProgress = progress,
                healingStageIndex = stateMachine.healingStageIndex,
                bloomIntensity = stateMachine.bloomIntensity,
            )
        }
        orbGuide.tick(
            dt = dt,
            state = stateMachine.current,
            preCueActive = preCue,
            courseProgress = progress,
            floorY = floorY,
        )
        waterFx.tick(
            dt = dt,
            state = stateMachine.current,
            worldFadeAlpha = worldAlpha,
            courseProgress = progress,
            residualParticleAlpha = stateMachine.residualParticleAlpha,
            preCueFlowForward = preCue,
        )
        audioManager.tickCrossfade(dt)

        // 遵循 visionOS / PICO OS 6 视场分层（相对当前视线中心 desiredHud.y 偏移，不受头显俯仰角影响）：
        // - 模态欢迎/结束卡片居中略下 (-4°)，舒适聚焦
        // - 体验中操作胶囊稳定沉在视野下三分之一 (-15° ~ -17°)，让山洞、水母、光球与光之人形 100% 居中无遮挡
        val hudDist = when (stateMachine.current) {
            ExperienceState.BOOT, ExperienceState.ENDED -> 1.25f
            else -> 1.22f
        }
        val hudDropFromGaze = when {
            stateMachine.uiState.value.handPermissionDenied -> 0.04f
            stateMachine.current == ExperienceState.BOOT -> 0.04f
            stateMachine.current == ExperienceState.ENDED && stateMachine.uiState.value.showEndCard -> 0.04f
            stateMachine.current == ExperienceState.SCANNING ||
                stateMachine.current == ExperienceState.HAND_CALIBRATION ||
                stateMachine.current == ExperienceState.RETURNING -> 0.24f
            stateMachine.current == ExperienceState.EMBRACING -> 0.32f
            else -> 0.44f // SHORE / FLOATING / GUIDED / ARRIVAL 沉于视野下四分之一黄金区，彻底不遮挡主体
        }
        val desiredHud = MathExt.vecAdd(
            handTracking.hmdPosition,
            MathExt.vecScale(handTracking.hmdForward, hudDist),
        )
        hudFollowPos = Vector3(
            MathExt.lerp(hudFollowPos.x, desiredHud.x, dt * 3.8f),
            MathExt.lerp(hudFollowPos.y, desiredHud.y - hudDropFromGaze, dt * 3.8f),
            MathExt.lerp(hudFollowPos.z, desiredHud.z, dt * 3.8f),
        )
        hudAnchor.components[TransformComponent::class.java]?.setPosition(hudFollowPos)
    }

    fun demoNextStep() {
        val before = stateMachine.current
        stateMachine.demoAdvanceNext()
        if (before == ExperienceState.GUIDED) {
            swimEngine.injectDemoStroke(Tuning.COURSE_LENGTH)
            world.updateCoursePosition(swimEngine.traveledMeters)
        }
    }

    fun demoSwimPulse() {
        val state = stateMachine.current
        if (state == ExperienceState.FLOATING) {
            stateMachine.onValidSwimStroke()
            audioManager.playSwim(SwimIntensity.MEDIUM)
            waterFx.spawnSwimBubbles(SwimIntensity.MEDIUM, null)
        } else if (state == ExperienceState.GUIDED) {
            swimEngine.injectDemoStroke(5.5f)
            world.updateCoursePosition(swimEngine.traveledMeters)
            stateMachine.updateCourseProgress(swimEngine.traveledMeters / Tuning.COURSE_LENGTH)
            orbGuide.triggerSwimPulse()
            audioManager.playSwim(SwimIntensity.MEDIUM)
            audioManager.playOrbPulse()
            waterFx.spawnSwimBubbles(SwimIntensity.MEDIUM, null)
        }
    }

    fun toggle3dgsMode() {
        val enabled = gaussianSplatWorld.toggle3dgsMode()
        stateMachine.set3dgsMode(enabled)
    }

    fun resetExperience() {
        swimEngine.reset()
        embraceDetector.reset()
        creatures.reset()
        orbGuide.reset()
        lightBeing.reset()
        gaussianSplatWorld.reset(handTracking.hmdPosition, handTracking.hmdForward)
        world.updateCoursePosition(0f)
        stateMachine.resetExperience()
    }

    fun onPause() {
        audioManager.pause()
    }

    fun onResume(handOk: Boolean, spatialOk: Boolean) {
        audioManager.resume()
        if (stateMachine.current == ExperienceState.BOOT && handOk) {
            stateMachine.confirmBootAndPermissions(handGranted = true, spatialGranted = spatialOk)
        }
    }

    fun release() {
        roomScan.stop()
        handTracking.stop()
        audioManager.release()
        gaussianSplatWorld.release()
    }
}

// --- 空间玻璃美学色板（融合 PICO OS 6 Spatial UI + visionOS Glass HIG + Gloria 水彩语境） ---
private val GlassBgBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0xC20D232E),
        Color(0xD8081720),
    ),
)
private val GlassRimBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x70FFFFFF),
        Color(0x1EFFFFFF),
        Color(0x389BE4D8),
    ),
)
private val SubtleGlassBg = Color(0x960B1E28)
private val SubtleGlassRim = Color(0x36FFFFFF)
private val PrimaryGoldContainer = Color(0xFFF3D59B)
private val PrimaryGoldInk = Color(0xFF0E2129)
private val SecondaryGlassContainer = Color(0x28FFFFFF)
private val IvoryText = Color(0xFFFFF8EC)
private val HealingTextColor = Color(0xFFFFF5E6)
private val SoftAquaAccent = Color(0xFFAEEADF)
private val WarmGoldAccent = Color(0xFFF5D89C)
private val MutedHintText = Color(0xCCEEF7F4)
private val AmbientTextShadow = Shadow(
    color = Color(0xBD04141D),
    offset = Offset(0f, 3f),
    blurRadius = 16f,
)

@Composable
private fun StarPoolHudOverlay(
    uiState: StarPoolUiState,
    onRequestPermissionRetry: () -> Unit,
    onEnableRayFallback: () -> Unit,
    onConfirmSafety: () -> Unit,
    onDemoNext: () -> Unit,
    onDemoSwim: () -> Unit,
    onToggleDebug: () -> Unit,
    onToggle3dgs: () -> Unit,
    onReplay: () -> Unit,
    onCloseApp: () -> Unit,
) {
    PicoTheme {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .wrapContentSize()
                .background(Color.Transparent)
                .padding(8.dp),
        ) {
            // --- 核心视觉交互区：每一幕严格遵循「单一明确行动按钮」原则，杜绝选项干扰 ---
            when {
                uiState.handPermissionDenied -> {
                    SpatialGlassCard {
                        Text(
                            text = "手部追踪权限",
                            color = WarmGoldAccent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 2.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "需要手部追踪来感知水波与微光",
                            color = IvoryText,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(22.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            PrimaryActionPill("重新授权", onRequestPermissionRetry)
                            SecondaryGlassPill("改用射线模式", onEnableRayFallback)
                        }
                    }
                }

                uiState.state == ExperienceState.BOOT -> {
                    SpatialGlassCard(horizontalPadding = 40.dp, verticalPadding = 30.dp) {
                        Text(
                            text = "空间水彩疗愈体验",
                            color = SoftAquaAccent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "星潭沉眠",
                            color = IvoryText,
                            fontSize = 40.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 5.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .width(56.dp)
                                .height(1.5.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color.Transparent, WarmGoldAccent.copy(alpha = 0.75f), Color.Transparent),
                                    ),
                                ),
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "请确认周围 2 米内空旷安全\n接下来请随呼吸放慢节奏，用双手感知水流",
                            color = MutedHintText,
                            fontSize = 20.sp,
                            lineHeight = 30.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        PrimaryActionPill("开启旅程  →", onConfirmSafety)
                    }
                }

                uiState.state == ExperienceState.SCANNING -> {
                    AmbientStatusCapsule(
                        title = "正在唤醒周围空间",
                        progress = uiState.scanProgress,
                    )
                }

                uiState.state == ExperienceState.HAND_CALIBRATION -> {
                    AmbientStatusCapsule(
                        title = "轻轻抬起双手，唤醒指尖微光",
                        progress = null,
                    )
                }

                // 第一幕 · 山洞岸边：底部精致悬浮胶囊 + 唯一明确的主行动按钮「潜入星潭」
                uiState.state == ExperienceState.SHORE -> {
                    SpatialActionOrnament(
                        eyebrow = "第一幕 · 星潭岸边",
                        subtitle = "双手轻捏，或点击右侧潜入水中",
                        progress = null,
                        progressLabel = null,
                        ctaLabel = "潜入星潭  →",
                        onCtaClick = onDemoNext,
                    )
                }

                // 入水过渡与全场景亮启：零 UI 干扰，完全沉浸
                uiState.state == ExperienceState.DIVING || uiState.state == ExperienceState.BLOOM -> Unit

                // 第二幕 · 水下漂浮 / 光球溯游：visionOS 底部悬浮 Ornament + 唯一主行动「轻划前行」
                uiState.state == ExperienceState.FLOATING -> {
                    val strokeFraction = (uiState.validStrokeCount / Tuning.STROKES_TO_SUMMON_ORB.toFloat()).coerceIn(0f, 1f)
                    SpatialActionOrnament(
                        eyebrow = "第二幕 · 浅潭初见",
                        subtitle = "在水中轻柔划动手掌，唤醒引导光球",
                        progress = strokeFraction,
                        progressLabel = "${uiState.validStrokeCount}/${Tuning.STROKES_TO_SUMMON_ORB}",
                        ctaLabel = "轻划前行  ›",
                        onCtaClick = onDemoSwim,
                    )
                }

                uiState.state == ExperienceState.GUIDED -> {
                    val zoneTitle = when (uiState.waterZone) {
                        WaterZone.SHALLOW -> "浅潭微光"
                        WaterZone.DEEP -> "深水溯游"
                        WaterZone.SANCTUARY -> "秘境渐近"
                    }
                    SpatialActionOrnament(
                        eyebrow = "跟随光球 · $zoneTitle",
                        subtitle = null,
                        progress = uiState.courseProgress,
                        progressLabel = "${(uiState.courseProgress * 100).toInt()}%",
                        ctaLabel = "轻划前行  ›",
                        onCtaClick = onDemoSwim,
                    )
                }

                // 第三幕 · 抵达光之秘境：唯一主行动「拥抱微光」
                uiState.state == ExperienceState.ARRIVAL -> {
                    SpatialActionOrnament(
                        eyebrow = "第三幕 · 光之秘境",
                        subtitle = if (uiState.embracePaused) "随时可以再次张开双臂，继续拥抱它" else "张开双臂，轻轻拥抱面前的光",
                        progress = null,
                        progressLabel = null,
                        ctaLabel = if (uiState.embracePaused) "继续拥抱" else "拥抱微光",
                        onCtaClick = onDemoNext,
                    )
                }

                // 五阶疗愈字幕：严守 §4.8.2 — 仅单句 80% #FFF5E6、无边框无卡片无按钮条干扰
                uiState.state == ExperienceState.EMBRACING && uiState.healingText != null -> {
                    Text(
                        text = uiState.healingText,
                        color = HealingTextColor,
                        fontSize = 50.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 4.sp,
                        textAlign = TextAlign.Center,
                        style = TextStyle(shadow = AmbientTextShadow),
                        modifier = Modifier
                            .padding(horizontal = 24.dp, vertical = 10.dp)
                            .alpha(uiState.healingAlpha),
                    )
                }

                uiState.showReturnPrompt -> {
                    Text(
                        text = "你已回到这里",
                        color = HealingTextColor.copy(alpha = 0.90f),
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = 3.sp,
                        textAlign = TextAlign.Center,
                        style = TextStyle(shadow = AmbientTextShadow),
                    )
                }

                uiState.showEndCard -> {
                    SpatialGlassCard(horizontalPadding = 40.dp, verticalPadding = 30.dp) {
                        Text(
                            text = "星潭归途",
                            color = SoftAquaAccent,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "愿这份温柔伴你左右",
                            color = IvoryText,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = 2.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            PrimaryActionPill("再次潜入", onReplay)
                            SecondaryGlassPill("结束体验", onCloseApp)
                        }
                    }
                }
            }

            // --- 低调折叠式辅助控制（默认完全收起，仅在可交互幕显示一颗轻量圆形「···」图标，绝不喧宾夺主） ---
            val allowAuxTrigger = uiState.state in setOf(
                ExperienceState.SHORE,
                ExperienceState.FLOATING,
                ExperienceState.GUIDED,
                ExperienceState.ARRIVAL,
            )
            if (uiState.showDebugBar) {
                PresenterAuxBar(
                    is3dgsMode = uiState.is3dgsMode,
                    onNext = onDemoNext,
                    onToggle3dgs = onToggle3dgs,
                    onReplay = onReplay,
                    onCollapse = onToggleDebug,
                )
            } else if (allowAuxTrigger) {
                IconButton(
                    onClick = onToggleDebug,
                    size = IconButtonDefaults.iconButtonSize(36.dp),
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = Color(0xAD091B24),
                        contentColor = IvoryText.copy(alpha = 0.88f),
                    ),
                    shape = CircleShape,
                    modifier = Modifier
                        .alpha(0.78f)
                        .border(1.dp, Color(0x48FFFFFF), CircleShape),
                ) {
                    Text(
                        text = "···",
                        color = IvoryText.copy(alpha = 0.92f),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

/** 空间磨砂玻璃主卡片（visionOS / PICO OS 6 顶部高光描边 + 深海半透明材质） */
@Composable
private fun SpatialGlassCard(
    horizontalPadding: Dp = 32.dp,
    verticalPadding: Dp = 26.dp,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(32.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .background(GlassBgBrush, shape)
            .border(1.2.dp, GlassRimBrush, shape)
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
    ) {
        content()
    }
}

/** 极简环境状态胶囊（扫描/手部校准期间：发光脉冲点 + 细进度条，零多余按钮） */
@Composable
private fun AmbientStatusCapsule(
    title: String,
    progress: Float?,
) {
    val shape = CircleShape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .clip(shape)
            .background(GlassBgBrush, shape)
            .border(1.dp, GlassRimBrush, shape)
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(SoftAquaAccent),
        )
        Text(
            text = title,
            color = IvoryText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 1.sp,
        )
        if (progress != null) {
            GlassProgressTrack(progress = progress, width = 96.dp)
        }
    }
}

/**
 * 底部悬浮空间行动胶囊（遵循 visionOS Bottom Ornament + PICO OS 6 Augment 规范）：
 * - 左侧简洁传达当前幕次/轻提示/进度
 * - 右侧仅呈现 1 颗高对比度暖金珍珠主行动按钮，一眼明确「此刻该做什么」
 */
@Composable
private fun SpatialActionOrnament(
    eyebrow: String,
    subtitle: String?,
    progress: Float?,
    progressLabel: String?,
    ctaLabel: String,
    onCtaClick: () -> Unit,
) {
    val shape = CircleShape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .clip(shape)
            .background(GlassBgBrush, shape)
            .border(1.2.dp, GlassRimBrush, shape)
            .padding(start = 26.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(WarmGoldAccent),
                )
                Text(
                    text = eyebrow,
                    color = IvoryText,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.2.sp,
                )
                if (progressLabel != null) {
                    Text(
                        text = progressLabel,
                        color = SoftAquaAccent,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            if (progress != null) {
                GlassProgressTrack(progress = progress, width = 188.dp)
            } else if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = MutedHintText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.5.sp,
                )
            }
        }

        // 玻璃细分隔线
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(34.dp)
                .background(Color(0x2EFFFFFF)),
        )

        PrimaryActionPill(label = ctaLabel, onClick = onCtaClick)
    }
}

/** 极细发光水域进度轨 */
@Composable
private fun GlassProgressTrack(progress: Float, width: Dp) {
    val clamped = progress.coerceIn(0f, 1f)
    val fillFraction = if (clamped <= 0f) 0f else clamped.coerceAtLeast(0.06f)
    Box(
        modifier = Modifier
            .width(width)
            .height(5.dp)
            .clip(CircleShape)
            .background(Color(0x2CFFFFFF)),
    ) {
        if (fillFraction > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fillFraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(SoftAquaAccent, WarmGoldAccent),
                        ),
                    ),
            )
        }
    }
}

/** 唯一主行动按钮（基于 PICO 原生 Button，内置凝视悬停高光与圆胶囊形态） */
@Composable
private fun PrimaryActionPill(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        size = ButtonDefaults.Regular,
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimaryGoldContainer,
            contentColor = PrimaryGoldInk,
        ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 13.dp),
    ) {
        Text(
            text = label,
            color = PrimaryGoldInk,
            fontSize = 21.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 1.5.sp,
        )
    }
}

/** 次级半透明玻璃按钮（明确降权，绝不与主行动按钮竞争视觉重心） */
@Composable
private fun SecondaryGlassPill(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        size = ButtonDefaults.Regular,
        colors = ButtonDefaults.buttonColors(
            containerColor = SecondaryGlassContainer,
            contentColor = IvoryText,
        ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 13.dp),
        modifier = Modifier.border(1.dp, SubtleGlassRim, CircleShape),
    ) {
        Text(
            text = label,
            color = IvoryText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Normal,
            letterSpacing = 1.sp,
        )
    }
}

/** 折叠式演示/评审工具抽屉（仅用户主动点开「···」才展开） */
@Composable
private fun PresenterAuxBar(
    is3dgsMode: Boolean,
    onNext: () -> Unit,
    onToggle3dgs: () -> Unit,
    onReplay: () -> Unit,
    onCollapse: () -> Unit,
) {
    val shape = CircleShape
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(shape)
            .background(SubtleGlassBg, shape)
            .border(1.dp, SubtleGlassRim, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        AuxCompactButton("跳至下一幕", onNext)
        AuxCompactButton(if (is3dgsMode) "切回 2D" else "启用 3DGS", onToggle3dgs)
        AuxCompactButton("重播", onReplay)
        AuxCompactButton("收起", onCollapse)
    }
}

@Composable
private fun AuxCompactButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        size = ButtonDefaults.Small,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color(0x22FFFFFF),
            contentColor = IvoryText.copy(alpha = 0.90f),
        ),
        shape = CircleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = IvoryText.copy(alpha = 0.92f),
            fontSize = 16.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
