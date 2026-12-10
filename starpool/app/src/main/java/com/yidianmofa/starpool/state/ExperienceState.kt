package com.yidianmofa.starpool.state

import com.pico.spatial.core.math.Vector3
import com.yidianmofa.starpool.config.Tuning

/**
 * 唯一真相源：所有表现、场景、交互与音频模块仅由 ExperienceState 单向驱动。
 */
enum class ExperienceState {
    BOOT,               // 启动、安全提示、权限申请
    SCANNING,           // 环视扫描房间（荧光网格实体化）
    HAND_CALIBRATION,   // 抬手确认（指尖粒子亮起）
    SHORE,              // 水彩山洞岸边待机，等待双手捏合入潭
    DIVING,             // 入水转场（2s，水彩穹顶淡入 + 气泡涌动）
    FLOATING,           // 水下自由漂浮（60s 内或 3 次有效划水）
    GUIDED,             // 光球出现，三段水域溯游中
    ARRIVAL,            // 抵达光之人形前，等待拥抱
    EMBRACING,          // 拥抱中，播放五阶疗愈序列
    BLOOM,              // 全场景亮启，人形化为光粒扩散
    RETURNING,          // 水彩穹顶淡出，彩色透视回归真实房间
    ENDED,              // 结束（停留 2s -> 极简退出/重来选项）
}

enum class ScanMode {
    REAL,
    PARTIAL,
    FALLBACK,
}

enum class WaterZone {
    SHALLOW,    // 0% - 35%  浅潭
    DEEP,       // 35% - 70% 深潭
    SANCTUARY,  // 70% - 100% 秘境
}

enum class SwimIntensity {
    NONE,
    LIGHT,
    MEDIUM,
    STRONG,
}

data class RoomProfile(
    val floorY: Float = Tuning.FALLBACK_FLOOR_Y,
    val radius: Float = Tuning.DEFAULT_RADIUS,
    val swimDepth: Float = Tuning.SWIM_DEPTH,
    val mode: ScanMode = ScanMode.FALLBACK,
)

data class SwimSample(
    val leftPalm: Vector3? = null,
    val rightPalm: Vector3? = null,
    val leftWrist: Vector3? = null,
    val rightWrist: Vector3? = null,
    val leftPalmForward: Vector3? = null,
    val rightPalmForward: Vector3? = null,
    val leftPalmUpDot: Float = 0f,
    val rightPalmUpDot: Float = 0f,
    val leftPinchValue: Float = 0f,
    val rightPinchValue: Float = 0f,
    val leftPinchReady: Boolean = false,
    val rightPinchReady: Boolean = false,
    val aimTriggerActive: Boolean = false,
    val handsVisibleCount: Int = 0,
    val timestampNanos: Long = 0L,
)

data class StarPoolUiState(
    val state: ExperienceState = ExperienceState.BOOT,
    val roomProfile: RoomProfile = RoomProfile(),
    val scanProgress: Float = 0f,
    val courseProgress: Float = 0f,
    val waterZone: WaterZone = WaterZone.SHALLOW,
    val validStrokeCount: Int = 0,
    val orbPreCueActive: Boolean = false,
    val healingLineIndex: Int = -1,
    val healingText: String? = null,
    val healingAlpha: Float = 0f,
    val embracePaused: Boolean = false,
    val handSoftHint: String? = null,
    val handPermissionDenied: Boolean = false,
    val rayFallbackMode: Boolean = false,
    val showReturnPrompt: Boolean = false,
    val showEndCard: Boolean = false,
    val showDebugBar: Boolean = false,
    val is3dgsMode: Boolean = true,
)
