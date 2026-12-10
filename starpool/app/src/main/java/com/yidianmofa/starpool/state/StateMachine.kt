package com.yidianmofa.starpool.state

import android.util.Log
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.config.Tuning
import com.yidianmofa.starpool.content.HealingSequence
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "STARP"

/**
 * 星潭沉眠主状态机：
 * - 所有状态流转强制写 Log.i("STARP", ...)
 * - 每个过渡态内置超时保护，防止卡死
 * - 拥抱阶段支持松手冻结、再抱续播
 */
class StateMachine(
    private val onStateEnter: (ExperienceState, ExperienceState) -> Unit = { _, _ -> },
    private val onHealingStageStart: (Int) -> Unit = {},
) {
    private val _uiState = MutableStateFlow(StarPoolUiState())
    val uiState: StateFlow<StarPoolUiState> = _uiState.asStateFlow()

    @Volatile
    var current: ExperienceState = ExperienceState.BOOT
        private set

    var stateElapsedSec: Float = 0f
        private set

    // --- 供 72Hz ECS 实时读取的平滑表现参数 ---
    var worldFadeAlpha: Float = 0f          // 0=完全真实房间 VST，1=完全沉浸水彩水下
        private set
    var shoreFadeAlpha: Float = 0f          // 岸边洞口与潭面渐显
        private set
    var bloomIntensity: Float = 0f          // 亮启光华强度 0..1
        private set
    var residualParticleAlpha: Float = 0f   // 回归后残留在真实房间的暖金花瓣透明度
        private set
    var worldProgress: Float = 0f           // 0..1 溯游进度
        private set
    var healingStageIndex: Int = 0
        private set
    var healingStageElapsed: Float = 0f
        private set

    private var calibrationHoldSec: Float = 0f
    private var pinchHoldSec: Float = 0f
    private var lastUiPushSec: Float = 0f
    private var triggeredHealingIndex: Int = -1

    fun confirmBootAndPermissions(handGranted: Boolean, spatialGranted: Boolean, rayFallback: Boolean = false) {
        if (current != ExperienceState.BOOT) return
        if (!handGranted && !rayFallback) {
            _uiState.update { it.copy(handPermissionDenied = true) }
            Log.w(TAG, "BOOT held: hand tracking permission denied")
            return
        }
        _uiState.update {
            it.copy(
                handPermissionDenied = false,
                rayFallbackMode = rayFallback,
            )
        }
        if (!spatialGranted) {
            Log.i(TAG, "SPATIAL_DATA denied -> using FALLBACK RoomProfile")
            updateRoomProfile(RoomProfile(mode = ScanMode.FALLBACK))
        }
        transitionTo(ExperienceState.SCANNING, "permissions_ok")
    }

    fun enableRayFallbackMode() {
        _uiState.update { it.copy(handPermissionDenied = false, rayFallbackMode = true) }
        if (current == ExperienceState.BOOT) {
            transitionTo(ExperienceState.SCANNING, "ray_fallback_enabled")
        }
    }

    fun updateRoomProfile(profile: RoomProfile) {
        _uiState.update { it.copy(roomProfile = profile) }
    }

    fun updateScanProgress(ratio: Float) {
        val clamped = MathExt.clamp01(ratio)
        _uiState.update { it.copy(scanProgress = clamped) }
        if (current == ExperienceState.SCANNING && clamped >= Tuning.SCAN_TARGET_RATIO) {
            transitionTo(ExperienceState.HAND_CALIBRATION, "scan_ratio_reached")
        }
    }

    fun updateHandHint(hint: String?) {
        if (_uiState.value.handSoftHint != hint) {
            _uiState.update { it.copy(handSoftHint = hint) }
        }
    }

    fun onValidSwimStroke() {
        val nextCount = _uiState.value.validStrokeCount + 1
        _uiState.update { it.copy(validStrokeCount = nextCount) }
        if (current == ExperienceState.FLOATING && nextCount >= Tuning.STROKES_TO_SUMMON_ORB) {
            transitionTo(ExperienceState.GUIDED, "swim_strokes_reached_$nextCount")
        }
    }

    fun updateCourseProgress(progress: Float) {
        val p = MathExt.clamp01(progress)
        worldProgress = p
        val zone = when {
            p < 0.35f -> WaterZone.SHALLOW
            p < 0.70f -> WaterZone.DEEP
            else -> WaterZone.SANCTUARY
        }
        if (zone != _uiState.value.waterZone || kotlin.math.abs(p - _uiState.value.courseProgress) > 0.01f) {
            _uiState.update { it.copy(courseProgress = p, waterZone = zone) }
        }
        if (current == ExperienceState.GUIDED && p >= 0.995f) {
            transitionTo(ExperienceState.ARRIVAL, "course_complete")
        }
    }

    /** 72Hz 主步进：推进所有时序动画、手势条件与超时保护 */
    fun tick(
        dt: Float,
        handsStable: Boolean,
        bothPinching: Boolean,
        aimFallbackTrigger: Boolean,
        isEmbracing: Boolean,
        hasRealPlanes: Boolean,
    ) {
        stateElapsedSec += dt
        lastUiPushSec += dt

        when (current) {
            ExperienceState.BOOT -> {
                worldFadeAlpha = 0f
                shoreFadeAlpha = 0f
                if (!_uiState.value.handPermissionDenied && stateElapsedSec >= Tuning.SAFETY_NOTICE_SEC) {
                    transitionTo(ExperienceState.SCANNING, "safety_notice_auto_dismiss")
                }
            }

            ExperienceState.SCANNING -> {
                worldFadeAlpha = 0f
                shoreFadeAlpha = MathExt.smoothstep(stateElapsedSec / 2.2f) * 0.45f
                val maxDur = if (hasRealPlanes) Tuning.SCAN_MAX_DURATION_SEC else Tuning.SCAN_FALLBACK_SEC
                val syntheticProgress = MathExt.clamp01(stateElapsedSec / maxDur)
                if (!hasRealPlanes && lastUiPushSec > 0.1f) {
                    _uiState.update { it.copy(scanProgress = maxOf(it.scanProgress, syntheticProgress)) }
                }
                if (stateElapsedSec >= maxDur) {
                    transitionTo(ExperienceState.HAND_CALIBRATION, "scan_timeout_complete")
                }
            }

            ExperienceState.HAND_CALIBRATION -> {
                worldFadeAlpha = 0f
                shoreFadeAlpha = MathExt.lerp(shoreFadeAlpha, 0.85f, dt * 2.5f)
                val ready = handsStable || _uiState.value.rayFallbackMode || aimFallbackTrigger
                if (ready) {
                    calibrationHoldSec += dt
                    if (calibrationHoldSec >= Tuning.HAND_CALIBRATION_HOLD_SEC) {
                        transitionTo(ExperienceState.SHORE, "hands_calibrated")
                    }
                } else {
                    calibrationHoldSec = 0f
                    // 模拟器无手部输入时超时 8s 自动进入岸边待机，避免开发阻塞
                    if (stateElapsedSec >= 8.0f) {
                        transitionTo(ExperienceState.SHORE, "calibration_grace_fallback")
                    }
                }
            }

            ExperienceState.SHORE -> {
                worldFadeAlpha = 0f
                shoreFadeAlpha = MathExt.lerp(shoreFadeAlpha, 1.0f, dt * 2.5f)
                if (bothPinching || aimFallbackTrigger) {
                    pinchHoldSec += dt
                    if (pinchHoldSec >= Tuning.PINCH_HOLD_SEC) {
                        transitionTo(ExperienceState.DIVING, "pinch_dive")
                    }
                } else {
                    pinchHoldSec = 0f
                }
            }

            ExperienceState.DIVING -> {
                val t = MathExt.smoothstep(stateElapsedSec / Tuning.DIVE_DURATION_SEC)
                worldFadeAlpha = t
                shoreFadeAlpha = 1f - t
                if (stateElapsedSec >= Tuning.DIVE_DURATION_SEC || stateElapsedSec >= Tuning.DIVE_TIMEOUT_SEC) {
                    worldFadeAlpha = 1f
                    shoreFadeAlpha = 0f
                    transitionTo(ExperienceState.FLOATING, "dive_finished")
                }
            }

            ExperienceState.FLOATING -> {
                worldFadeAlpha = 1f
                shoreFadeAlpha = 0f
                val preCue = stateElapsedSec >= (Tuning.FLOAT_BEFORE_ORB_SEC - Tuning.ORB_PRE_CUE_SEC)
                if (preCue != _uiState.value.orbPreCueActive) {
                    _uiState.update { it.copy(orbPreCueActive = preCue) }
                }
                if (stateElapsedSec >= Tuning.FLOAT_BEFORE_ORB_SEC) {
                    transitionTo(ExperienceState.GUIDED, "float_60s_reached")
                }
            }

            ExperienceState.GUIDED -> {
                worldFadeAlpha = 1f
                shoreFadeAlpha = 0f
            }

            ExperienceState.ARRIVAL -> {
                worldFadeAlpha = 1f
                if (isEmbracing || aimFallbackTrigger) {
                    _uiState.update { it.copy(embracePaused = false) }
                    transitionTo(ExperienceState.EMBRACING, "embrace_detected")
                }
            }

            ExperienceState.EMBRACING -> {
                worldFadeAlpha = 1f
                // 允许射线模式保持拥抱，真手模式检测收回 -> 冻结当前阶段回 ARRIVAL 可续
                if (!isEmbracing && !_uiState.value.rayFallbackMode && !aimFallbackTrigger) {
                    _uiState.update {
                        it.copy(
                            embracePaused = true,
                            healingAlpha = 0f,
                            healingText = null,
                        )
                    }
                    transitionTo(ExperienceState.ARRIVAL, "embrace_released_paused_at_$healingStageIndex")
                    return
                }

                val lines = HealingSequence.lines
                if (healingStageIndex >= lines.size) {
                    transitionTo(ExperienceState.BLOOM, "healing_sequence_complete")
                    return
                }

                if (triggeredHealingIndex != healingStageIndex) {
                    triggeredHealingIndex = healingStageIndex
                    onHealingStageStart(healingStageIndex)
                    Log.i(TAG, "Healing stage ${healingStageIndex + 1}/5: ${lines[healingStageIndex].text}")
                }

                val line = lines[healingStageIndex]
                healingStageElapsed += dt
                val total = HealingSequence.totalLineDuration(line)
                val alpha = when {
                    healingStageElapsed < HealingSequence.FADE_IN_SEC ->
                        MathExt.smoothstep(healingStageElapsed / HealingSequence.FADE_IN_SEC)
                    healingStageElapsed < HealingSequence.FADE_IN_SEC + line.holdSec -> 1f
                    else ->
                        1f - MathExt.smoothstep((healingStageElapsed - HealingSequence.FADE_IN_SEC - line.holdSec) / HealingSequence.FADE_OUT_SEC)
                }

                bloomIntensity = MathExt.clamp01((healingStageIndex + healingStageElapsed / total) / lines.size) * 0.45f

                if (lastUiPushSec > 0.04f || _uiState.value.healingLineIndex != healingStageIndex) {
                    _uiState.update {
                        it.copy(
                            healingLineIndex = healingStageIndex,
                            healingText = line.text,
                            healingAlpha = alpha * 0.80f, // 严格 80% 透明度
                        )
                    }
                }

                if (healingStageElapsed >= total) {
                    healingStageIndex++
                    healingStageElapsed = 0f
                    if (healingStageIndex >= lines.size) {
                        _uiState.update { it.copy(healingText = null, healingAlpha = 0f) }
                        transitionTo(ExperienceState.BLOOM, "healing_5_stages_done")
                    }
                }
            }

            ExperienceState.BLOOM -> {
                val totalBloom = Tuning.BLOOM_DISPERSE_SEC + Tuning.BLOOM_PEAK_SEC
                val t = MathExt.smoothstep(stateElapsedSec / totalBloom)
                worldFadeAlpha = 1f
                bloomIntensity = MathExt.lerp(0.45f, 1.0f, t)
                if (stateElapsedSec >= totalBloom) {
                    transitionTo(ExperienceState.RETURNING, "bloom_peak_reached")
                }
            }

            ExperienceState.RETURNING -> {
                val t = MathExt.smoothstep(stateElapsedSec / Tuning.FADE_TO_REALITY_SEC)
                worldFadeAlpha = 1f - t
                bloomIntensity = 1f - t
                residualParticleAlpha = 0.25f * (1f - MathExt.clamp01((stateElapsedSec - Tuning.FADE_TO_REALITY_SEC) / Tuning.RESIDUAL_PARTICLE_SEC))
                if (stateElapsedSec >= Tuning.FADE_TO_REALITY_SEC) {
                    worldFadeAlpha = 0f
                    bloomIntensity = 0f
                    _uiState.update { it.copy(showReturnPrompt = true) }
                    transitionTo(ExperienceState.ENDED, "returned_to_reality")
                }
            }

            ExperienceState.ENDED -> {
                worldFadeAlpha = 0f
                shoreFadeAlpha = 0f
                val residualT = MathExt.clamp01(stateElapsedSec / Tuning.RESIDUAL_PARTICLE_SEC)
                residualParticleAlpha = 0.20f * (1f - residualT)
                if (stateElapsedSec >= Tuning.ENDED_HOLD_SEC && !_uiState.value.showEndCard) {
                    _uiState.update { it.copy(showReturnPrompt = false, showEndCard = true) }
                }
            }
        }

        if (lastUiPushSec > 0.1f) {
            lastUiPushSec = 0f
        }
    }

    /** 演示/开发用一步步推进（方便真机或模拟器快速验收 12 状态） */
    fun demoAdvanceNext() {
        val next = when (current) {
            ExperienceState.BOOT -> ExperienceState.SCANNING
            ExperienceState.SCANNING -> ExperienceState.HAND_CALIBRATION
            ExperienceState.HAND_CALIBRATION -> ExperienceState.SHORE
            ExperienceState.SHORE -> ExperienceState.DIVING
            ExperienceState.DIVING -> ExperienceState.FLOATING
            ExperienceState.FLOATING -> ExperienceState.GUIDED
            ExperienceState.GUIDED -> {
                updateCourseProgress(1f)
                return
            }
            ExperienceState.ARRIVAL -> {
                // 演示跳过拥抱检测直接进入疗愈并开启自动保持
                _uiState.update { it.copy(rayFallbackMode = true, embracePaused = false) }
                ExperienceState.EMBRACING
            }
            ExperienceState.EMBRACING -> ExperienceState.BLOOM
            ExperienceState.BLOOM -> ExperienceState.RETURNING
            ExperienceState.RETURNING -> ExperienceState.ENDED
            ExperienceState.ENDED -> {
                resetExperience()
                return
            }
        }
        transitionTo(next, "demo_advance")
    }

    fun toggleDebugBar() {
        _uiState.update { it.copy(showDebugBar = !it.showDebugBar) }
    }

    fun set3dgsMode(enabled: Boolean) {
        _uiState.update { it.copy(is3dgsMode = enabled) }
    }

    fun resetExperience() {
        val prev = current
        current = ExperienceState.SHORE
        stateElapsedSec = 0f
        worldFadeAlpha = 0f
        shoreFadeAlpha = 1f
        bloomIntensity = 0f
        residualParticleAlpha = 0f
        worldProgress = 0f
        healingStageIndex = 0
        healingStageElapsed = 0f
        triggeredHealingIndex = -1
        pinchHoldSec = 0f
        calibrationHoldSec = 0f
        _uiState.update {
            it.copy(
                state = ExperienceState.SHORE,
                courseProgress = 0f,
                waterZone = WaterZone.SHALLOW,
                validStrokeCount = 0,
                orbPreCueActive = false,
                healingLineIndex = -1,
                healingText = null,
                healingAlpha = 0f,
                embracePaused = false,
                showReturnPrompt = false,
                showEndCard = false,
            )
        }
        Log.i(TAG, "$prev -> SHORE (replay_reset)")
        onStateEnter(prev, ExperienceState.SHORE)
    }

    private fun transitionTo(next: ExperienceState, reason: String) {
        if (current == next) return
        val prev = current
        current = next
        stateElapsedSec = 0f
        pinchHoldSec = 0f
        calibrationHoldSec = 0f
        _uiState.update { it.copy(state = next) }
        Log.i(TAG, "$prev -> $next ($reason)")
        onStateEnter(prev, next)
    }
}
