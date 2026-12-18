package com.yidianmofa.starpool.underwater.v3

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log

/** Each line is indexed by its subtitle. Alternate input prompts are selected once per cue. */
internal class GuideVoice(context: Context) {
    private data class Clip(val id: Int, val seconds: Float)
    private val pool = runCatching {
        SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        ).build()
    }.getOrNull()
    private val clips = mutableMapOf<String, Clip>()
    private var current = 0
    private var remaining = 0f
    private val schedule = NarrationSchedule()
    val subtitle get() = schedule.subtitle

    init {
        pool?.let { player ->
            val assets = context.assets
            runCatching {
                assets.open("guide/lines.tsv").bufferedReader().useLines { lines ->
                    lines.forEach { row ->
                        val (name, duration, text) = row.split('\t')
                        assets.openFd("guide/$name.wav").use { file ->
                            clips[text] = Clip(player.load(file, 1), duration.toFloat())
                        }
                    }
                }
                Log.i("StarPool", "guide loaded=${clips.size}")
            }.onFailure { Log.w("StarPool", "voice assets unavailable", it) }
        }
    }

    fun update(dt: Float, story: SevenActs, hands: Boolean, forward: Boolean, ending: EndingSequenceV3) {
        val line = schedule.next(story, hands, forward, ending)
        remaining -= dt
        if (story.act == Act.FREE || !OceanAudio15.canNarrate) stop()
        if (line != null && OceanAudio15.canNarrate) {
            val clip = clips[line]
            if (clip == null) {
                Log.w("StarPool", "Missing narration: $line")
            } else {
                current = pool?.play(clip.id, 1f, 1f, 1, 0, 1f) ?: 0
                remaining = clip.seconds
                Log.i("StarPool", "guide=${clip.id} stream=$current text=$line")
            }
        }
        OceanAudio15.narrating = remaining > 0f && current != 0
    }

    fun stop() {
        if (current != 0) pool?.stop(current)
        remaining = 0f
        current = 0
        OceanAudio15.narrating = false
    }

    fun release() {
        stop()
        pool?.release()
    }
}
