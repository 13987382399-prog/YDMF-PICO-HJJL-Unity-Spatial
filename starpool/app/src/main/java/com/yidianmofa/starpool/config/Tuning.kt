package com.yidianmofa.starpool.config

import com.pico.spatial.core.math.Color4

/**
 * 全部可调参数集中在一处，禁止散落在业务代码里。
 * 视觉色值已按 Gloria 2026-12-10 定稿水彩重绘 01 校准（明亮日光水彩绘本风）。
 */
object Tuning {
    // --- 划水引擎参数 ---
    const val SWIM_EMA_ALPHA = 0.35f          // 手部速度平滑系数
    const val SWIM_GAIN = 0.58f               // 手势速度 -> 推进速度换算增益
    const val MAX_SPEED = 1.10f               // 推进上限 (m/s)，严格防眩晕
    const val DAMPING = 2.40f                 // 松手减速阻尼 (/s)
    const val SWIM_THRESHOLD = 0.12f          // 启动阈值 (m/s)，防误触
    const val SWIM_MEDIUM_THRESHOLD = 0.40f   // 中划阈值
    const val SWIM_STRONG_THRESHOLD = 0.75f   // 猛划阈值
    const val STROKE_COOLDOWN_SEC = 0.55f     // 有效划水计数冷却

    // --- 空间扫描与场景归一化 ---
    const val FALLBACK_FLOOR_Y = -1.55f       // 兜底地面相对视高
    const val DEFAULT_RADIUS = 3.50f          // 默认活动圆柱半径 (m)
    const val MAX_ROOM_RADIUS = 4.00f         // 最大房间限制半径 (m)
    const val SWIM_DEPTH = 1.40f              // 潭水中层深度 (m)
    const val SCAN_TARGET_RATIO = 0.85f       // 扫描完成覆盖率目标
    const val SCAN_MAX_DURATION_SEC = 25.0f   // 真实房间扫描最长等待
    const val SCAN_FALLBACK_SEC = 4.0f        // 无平面数据/模拟器兜底扫描时长
    const val SAFETY_NOTICE_SEC = 3.5f        // 启动安全提示自动淡出时间

    // --- 手部校准与手势阈值 ---
    const val HAND_CALIBRATION_HOLD_SEC = 0.50f
    const val PINCH_THRESHOLD = 0.90f
    const val PINCH_HOLD_SEC = 0.10f
    const val HAND_SINGLE_DROP_GRACE_SEC = 0.15f
    const val HAND_SOFT_HINT_DELAY_SEC = 0.50f
    const val HAND_PAUSE_SWIM_SEC = 3.00f

    // --- 入水、漂浮与溯游 ---
    const val DIVE_DURATION_SEC = 2.0f
    const val DIVE_TIMEOUT_SEC = 5.0f
    const val FLOAT_BEFORE_ORB_SEC = 60.0f
    const val ORB_PRE_CUE_SEC = 5.0f
    const val STROKES_TO_SUMMON_ORB = 3
    const val COURSE_LENGTH = 22.0f           // 溯游总长度 (m)
    const val ORB_FORWARD_DISTANCE = 3.5f     // 光球恒定前方距离 (m)

    // --- 生物参数 ---
    const val JELLYFISH_COUNT = 14            // 浅潭 4 / 深潭 7 / 秘境 3
    const val JELLY_SENSE_RADIUS = 0.35f
    const val JELLY_IDLE_SPEED = 0.15f
    const val JELLY_FLEE_SPEED = 0.90f
    const val JELLY_FLEE_DURATION_SEC = 1.2f
    const val JELLY_PALM_STILL_SEC = 3.0f     // 掌心朝上静止 3s 吸引最近水母彩蛋
    const val FISH_SCHOOL_COUNT = 3
    const val FISH_PER_SCHOOL = 12
    const val FISH_CRUISE_SPEED = 0.35f
    const val FISH_SENSE_RADIUS = 0.60f
    const val FISH_FLEE_DURATION_SEC = 0.8f
    const val CREATURE_CULL_DISTANCE = 10.0f

    // --- 拥抱判定 ---
    const val EMBRACE_MIN_SPAN = 0.30f
    const val EMBRACE_MAX_SPAN = 0.85f
    const val EMBRACE_MIN_HEIGHT = 1.05f
    const val EMBRACE_MAX_HEIGHT = 1.65f
    const val EMBRACE_DEBOUNCE_FRAMES = 9
    const val EMBRACE_HOLD_SEC = 0.30f
    const val LIGHT_BEING_DISTANCE = 1.25f    // 抵达时人形与用户距离 (m)
    const val LIGHT_BEING_HEIGHT = 1.80f

    // --- 结束与回归 ---
    const val BLOOM_DISPERSE_SEC = 1.2f
    const val BLOOM_PEAK_SEC = 0.6f
    const val FADE_TO_REALITY_SEC = 1.8f
    const val RESIDUAL_PARTICLE_SEC = 2.0f
    const val ENDED_HOLD_SEC = 2.0f

    // --- 水彩三段水域色彩（叠乘至 07 无缝水彩天空球，保持明亮温暖，绝无压抑暗黑感） ---
    // P1 浅潭 (02-入水初见)：透亮晴日碧水 + 暖金沙底
    val TINT_SHALLOW = Color4(1.00f, 1.00f, 0.98f, 1.0f)
    // P2 深潭 (03-深水溯游)：清透蓝青（保持清晰看见鱼群）
    val TINT_DEEP = Color4(0.68f, 0.86f, 0.96f, 1.0f)
    // P3 秘境 (04-秘境相拥)：暖翠绿 + 柔金日光
    val TINT_SANCTUARY = Color4(1.00f, 1.00f, 0.88f, 1.0f)
    // 亮启峰值：温暖日光绽放
    val TINT_BLOOM = Color4(1.00f, 0.97f, 0.84f, 1.0f)

    // 暖金人形 & 光球
    val COLOR_LIGHT_BEING = Color4(1.00f, 0.843f, 0.604f, 0.88f) // #FFD79A
    val COLOR_WARM_ORB = Color4(1.00f, 0.910f, 0.690f, 1.00f)    // #FFE8B0
    val COLOR_SCAN_WIRE = Color4(0.49f, 0.88f, 0.79f, 0.55f)
    val COLOR_HAND_GLOW = Color4(0.65f, 0.92f, 0.96f, 0.68f)

    // 水阻力系数（浅 / 深 / 秘境）
    const val DRAG_SHALLOW = 1.00f
    const val DRAG_DEEP = 1.25f
    const val DRAG_SANCTUARY = 0.90f
}
