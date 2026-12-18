package com.yidianmofa.starpool.underwater.v3

import kotlin.math.cos

internal enum class Act(val title: String) {
    ARRIVAL("初见星潭"), BREATH("水母之息"), FISH("鱼群同行"), DESCENT("潜入深蓝"),
    WHALE("与鲸共眠"), LIGHT("被接住"), RETURN("回到光里"), FREE("")
}

internal data class Whisper(val at: Float, val text: String, val duration: Float = 7f)

internal class SevenActs {
    var act = Act.ARRIVAL
        private set
    var time = 0f
        private set
    val swims get() = when (act) {
        Act.ARRIVAL, Act.BREATH, Act.FISH -> true
        Act.DESCENT -> time < 30f
        Act.LIGHT -> time < 46f
        Act.FREE -> true
        else -> false
    }
    val breath get() = if (act == Act.BREATH)
        (0.5f - 0.5f * cos(((time - 12f).coerceIn(0f, BREATH_ROUNDS * 10f) % 10f) * 0.62831853f)) else 0f
    val jelly get() = if (act == Act.BREATH) fade(time / 8f) * fade((BREATH_SEC - time) / 5f) else 0f
    val gathering get() = act == Act.LIGHT && time in 48f..68f
    val allowHealing get() = act == Act.LIGHT && time >= 68f
    private var rest = 0f
    fun linger() { if (act == Act.LIGHT && time < 46f) rest = 4f }
    val cue get() = script[act]?.lastOrNull { time >= it.at && time < it.at + it.duration }
    fun prompt(hands: Boolean, forward: Boolean): String? {
        val line = cue ?: return null
        return when {
            act == Act.FISH && line.at == 35f && !forward ->
                if (hands) "双手向后划水，跟着它游一会儿" else "跟着鱼群，让水带你向前"
            hands -> line.text
            act == Act.ARRIVAL && line.at == 34f -> "看着气泡，慢慢浮向水面"
            act == Act.FISH && line.at == 16f -> "静静地等它游近"
            act == Act.FISH && line.at == 25f -> "轻点小鱼，看看它的回应"
            act == Act.FISH && line.at == 35f -> "轻点「前行」，跟着它游一会儿"
            act == Act.LIGHT && line.at == 48f -> "看，星光正在慢慢聚拢"
            act == Act.LIGHT && line.at == 58f -> "让这束光，带走疲惫"
            else -> line.text
        }
    }
    val headingAlpha get() = if (act == Act.FREE || act == Act.RETURN) 0f
        else fade(time) * fade(5f - time)
    private fun fade(n: Float): Float {
        val x = n.coerceIn(0f, 1f)
        return x*x*(3f-2f*x)
    }
    fun start(free: Boolean, session: StarPoolSession) {
        act = if (free) Act.FREE else Act.ARRIVAL
        time = 0f
        rest = 0f
        session.guided = !free
        session.earlySwim = !free
        session.inputLocked = !free
    }
    fun tick(dt: Float, session: StarPoolSession, ending: EndingSequenceV3) {
        if (!dt.isFinite() || dt <= 0f) return
        val h = dt.coerceAtMost(0.1f)
        time += h
        fun next(a: Act) { act = a; time = 0f }
        when (act) {
            Act.ARRIVAL -> if (time >= 45f) next(Act.BREATH)
            Act.BREATH -> if (time >= BREATH_SEC) next(Act.FISH)
            Act.FISH -> {
                if (time >= 49f) session.shallowSwim.push(h * 0.10f, 2.4f)
                if (time >= 70f) next(Act.DESCENT)
            }
            Act.DESCENT -> {
                if (time >= 30f) {
                    if (!session.deepReady) time = 30f else session.descend()
                }
                if (time >= 45f && session.chapter == StarPoolChapter.DEEP_OCEAN) next(Act.WHALE)
            }
            Act.WHALE -> if (time >= 60f) next(Act.LIGHT)
            Act.LIGHT -> {
                val swim = session.deepSwim
                // Hold the gathering until the actual position reaches the end, even after a long pause.
                if (swim.z < DeepRoute.END - 0.05f) {
                    time = minOf(time,45.99f)
                    if (rest > 0f) rest -= h
                    else if (time >= 6f) swim.push(h * 0.30f, DeepRoute.END)
                } else time = maxOf(time,46f)
                if (ending.phase == EndingPhase.RISING) next(Act.RETURN)
            }
            else -> Unit
        }
        session.earlySwim = act == Act.ARRIVAL || act == Act.BREATH || (act == Act.FISH && time < 34f)
    }

    companion object {
        const val BREATH_ROUNDS = 2
        const val BREATH_SEC = 20f + BREATH_ROUNDS * 10f
        val script = mapOf(
            Act.ARRIVAL to listOf(
                Whisper(7f, "欢迎来到星潭"),
                Whisper(15f, "慢慢地，放松你的肩膀"),
                Whisper(24f, "看看四周，找一束你喜欢的光"),
                Whisper(34f, "抬起手，轻轻拨一拨水流")
            ),
            Act.BREATH to buildList {
                add(Whisper(5f, "看，水母正慢慢舒展开来", 6f))
                repeat(BREATH_ROUNDS) {
                    add(Whisper(12f + it*10, "轻轻吸气", 4f))
                    add(Whisper(17f + it*10, "慢慢呼气", 4f))
                }
                add(Whisper(BREATH_SEC - 8.5f, "轻触水母，送它一圈星光", 6f))
            },
            Act.FISH to listOf(
                Whisper(6f, "一位小小的朋友，游到了你身边"),
                Whisper(16f, "把手停在水里，等它靠近"),
                Whisper(25f, "慢慢移动手掌，看看它会去哪里"),
                Whisper(35f, "双手向后划水，或轻点「前行」", 10f),
                Whisper(50f, "跟着鱼群，也可以让水带着你走"),
                Whisper(61f, "看，前方有一缕暖光")
            ),
            Act.DESCENT to listOf(
                Whisper(6f, "我们要去一个更安静的地方"),
                Whisper(16f, "让双手歇一会儿"),
                Whisper(25f, "把自己交给这片海", 5f)
            ),
            Act.WHALE to listOf(
                Whisper(6f, "抬头看，远处有一道巨大的身影"),
                Whisper(15f, "跟着它，放慢呼吸"),
                Whisper(25f, "这一刻，什么都不用做"),
                Whisper(53f, "远处的微光，在等你", 6f)
            ),
            Act.LIGHT to listOf(
                Whisper(5f, "轻轻向前游，靠近那束光"),
                Whisper(48f, "慢慢合拢双手，捧起一点星光"),
                Whisper(58f, "摊开双手，让它飘向远方", 8f)
            ),
            Act.RETURN to listOf(Whisper(10.2f, "阳光，重新落在身上", 3.8f))
        )
    }
}

/** Keep the chosen variant for a whole cue, even if tracking changes mid-sentence. */
internal class NarrationSchedule {
    private var lastCue: Whisper? = null
    private var lastLine: String? = null
    var subtitle: String? = null
        private set

    fun next(story: SevenActs, hands: Boolean, forward: Boolean, ending: EndingSequenceV3): String? {
        val cue = story.cue
        if (cue !== lastCue) {
            lastCue = cue
            subtitle = story.prompt(hands, forward)
        }
        val line = when {
            story.act == Act.FREE -> null
            ending.phase == EndingPhase.ENDED -> EndingSequenceV3.END_TITLE.takeIf { ending.endTitleAlpha >= 0.95f }
            ending.lineText != null && (ending.phase != EndingPhase.RISING || story.time < 5f) -> ending.lineText
            else -> subtitle
        }
        if (line == lastLine) return null
        lastLine = line
        return line
    }
}
