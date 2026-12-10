package com.yidianmofa.starpool.content

/**
 * 五阶疗愈文案（严格遵守开发文档 4.8.2 文案纪律）：
 * - 全部为陈述句、允许式表达
 * - 禁止出现“你应该”“必须”“加油”“坚持”
 * - 单句不超过 12 字
 * - 同时只显示一句，绝不叠加
 * - 透明度 80%，不做任何边框、卡片、背景块
 */
data class HealingLine(
    val index: Int,
    val stageName: String,
    val text: String,
    val holdSec: Float,
    val sfxFile: String,
    val pitchShift: Float,
)

object HealingSequence {
    const val FADE_IN_SEC = 0.5f
    const val FADE_OUT_SEC = 0.5f

    val lines: List<HealingLine> = listOf(
        HealingLine(
            index = 0,
            stageName = "锚定安全",
            text = "此刻，你是安全的",
            holdSec = 3.5f,
            sfxFile = "sfx_05_embrace_resonance.wav",
            pitchShift = 1.00f,
        ),
        HealingLine(
            index = 1,
            stageName = "卸下疲惫",
            text = "所有疲惫，都可卸下",
            holdSec = 3.5f,
            sfxFile = "sfx_06_heal_2.wav",
            pitchShift = 1.00f,
        ),
        HealingLine(
            index = 2,
            stageName = "情绪安放",
            text = "不愉快的，都留在这里",
            holdSec = 3.5f,
            sfxFile = "sfx_06_heal_3.wav",
            pitchShift = 1.12f,
        ),
        HealingLine(
            index = 3,
            stageName = "自我肯定",
            text = "你已经做得很好了",
            holdSec = 4.0f,
            sfxFile = "sfx_06_heal_4.wav",
            pitchShift = 1.26f,
        ),
        HealingLine(
            index = 4,
            stageName = "温柔赋能",
            text = "带着温柔，继续前行",
            holdSec = 3.0f,
            sfxFile = "sfx_06_heal_5.wav",
            pitchShift = 1.41f,
        ),
    )

    fun totalLineDuration(line: HealingLine): Float = FADE_IN_SEC + line.holdSec + FADE_OUT_SEC
}
