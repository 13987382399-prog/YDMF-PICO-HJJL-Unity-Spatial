package com.yidianmofa.starpool.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import com.yidianmofa.starpool.config.MathExt
import com.yidianmofa.starpool.state.ExperienceState
import com.yidianmofa.starpool.state.SwimIntensity
import kotlin.math.abs

private const val TAG = "STARP_AUDIO"

/**
 * 零卡顿三层疗愈音频管理器（48kHz 立体声）：
 * - 修复原 72Hz 高频调用 MediaPlayer.setVolume() 与双轨同时空转导致的模拟器音频卡顿：
 *   1. BGM 使用 48kHz 立体声 AAC (.m4a) + USAGE_MEDIA 深缓冲
 *   2. 静音轨自动 pause()，仅在交叉淡化窗口按 ≤10Hz 限频更新音量，稳态时 0 次 Binder IPC
 *   3. 交互与疗愈音效使用 SoundPool 48kHz 立体声低延迟触发
 */
class AudioManager(private val context: Context) {
    private val soundPool: SoundPool
    private val sfxMap = HashMap<String, Int>()

    private var bgmCave: MediaPlayer? = null
    private var bgmUnderwater: MediaPlayer? = null

    private var targetUnderwaterMix: Float = 0f
    private var currentUnderwaterMix: Float = 0f
    private var lastAppliedCaveVol: Float = -1f
    private var lastAppliedWaterVol: Float = -1f
    private var crossfadeAccumSec: Float = 0f
    private var masterMute: Boolean = false
    private var lastSwimSfxMs: Long = 0L

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        preloadSfx()
        initBgm()
    }

    private fun preloadSfx() {
        val files = listOf(
            "sfx_01_dive.wav",
            "sfx_02_swim_light.wav",
            "sfx_03_swim_strong.wav",
            "sfx_04_orb_pulse.wav",
            "sfx_05_embrace_resonance.wav",
            "sfx_06_heal_1.wav",
            "sfx_06_heal_2.wav",
            "sfx_06_heal_3.wav",
            "sfx_06_heal_4.wav",
            "sfx_06_heal_5.wav",
            "sfx_07_bloom.wav",
            "sfx_08_return.wav",
        )
        for (file in files) {
            runCatching {
                context.assets.openFd("audio/$file").use { afd ->
                    sfxMap[file] = soundPool.load(afd, 1)
                }
            }.onFailure {
                Log.w(TAG, "Failed to load sfx $file: ${it.message}")
            }
        }
    }

    private fun initBgm() {
        bgmCave = createLoopingPlayer("audio/bgm_01_cave.m4a")
        bgmUnderwater = createLoopingPlayer("audio/bgm_02_underwater.m4a")
        // 仅启动当前需要的岸边轨，水下轨待入潭时再启动，杜绝双解码争抢
        bgmCave?.setVolume(0.68f, 0.68f)
        bgmUnderwater?.setVolume(0f, 0f)
        lastAppliedCaveVol = 0.68f
        lastAppliedWaterVol = 0f
        runCatching { bgmCave?.start() }
    }

    private fun createLoopingPlayer(assetPath: String): MediaPlayer? =
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            context.assets.openFd(assetPath).use { afd ->
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            }
            mp.isLooping = true
            mp.prepare()
            mp
        }.onFailure {
            Log.w(TAG, "Failed to create BGM $assetPath: ${it.message}")
        }.getOrNull()

    fun onStateChanged(newState: ExperienceState) {
        when (newState) {
            ExperienceState.BOOT, ExperienceState.SCANNING,
            ExperienceState.HAND_CALIBRATION, ExperienceState.SHORE -> {
                targetUnderwaterMix = 0f
            }
            ExperienceState.DIVING -> {
                targetUnderwaterMix = 1f
                playSfx("sfx_01_dive.wav", 0.85f)
            }
            ExperienceState.FLOATING, ExperienceState.GUIDED, ExperienceState.ARRIVAL -> {
                targetUnderwaterMix = 1f
            }
            ExperienceState.EMBRACING -> {
                targetUnderwaterMix = 1.0f
            }
            ExperienceState.BLOOM -> {
                targetUnderwaterMix = 1.0f
                playSfx("sfx_07_bloom.wav", 0.88f)
            }
            ExperienceState.RETURNING -> {
                targetUnderwaterMix = 0f
                playSfx("sfx_08_return.wav", 0.82f)
            }
            ExperienceState.ENDED -> {
                targetUnderwaterMix = 0f
            }
        }
    }

    /** 限频 10Hz + 稳态零调用，彻底杜绝 72Hz Binder IPC 引起的音频卡顿 */
    fun tickCrossfade(dt: Float) {
        if (masterMute) return
        if (abs(currentUnderwaterMix - targetUnderwaterMix) < 0.004f) {
            currentUnderwaterMix = targetUnderwaterMix
            return
        }

        crossfadeAccumSec += dt
        if (crossfadeAccumSec < 0.10f) return
        val stepDt = crossfadeAccumSec
        crossfadeAccumSec = 0f

        currentUnderwaterMix = MathExt.lerp(currentUnderwaterMix, targetUnderwaterMix, (stepDt * 1.4f).coerceAtMost(1f))
        if (abs(currentUnderwaterMix - targetUnderwaterMix) < 0.01f) {
            currentUnderwaterMix = targetUnderwaterMix
        }

        val caveVol = ((1f - currentUnderwaterMix) * 0.68f).coerceIn(0f, 1f)
        val waterVol = (currentUnderwaterMix * 0.72f).coerceIn(0f, 1f)

        applyPlayerVolume(bgmCave, caveVol, lastAppliedCaveVol) { lastAppliedCaveVol = it }
        applyPlayerVolume(bgmUnderwater, waterVol, lastAppliedWaterVol) { lastAppliedWaterVol = it }
    }

    private inline fun applyPlayerVolume(
        player: MediaPlayer?,
        desiredVol: Float,
        lastVol: Float,
        updateLast: (Float) -> Unit,
    ) {
        if (player == null) return
        if (abs(desiredVol - lastVol) < 0.02f && (desiredVol > 0.01f || !player.isPlaying)) return
        runCatching {
            if (desiredVol <= 0.01f) {
                if (player.isPlaying) {
                    player.setVolume(0f, 0f)
                    player.pause()
                }
                updateLast(0f)
            } else {
                player.setVolume(desiredVol, desiredVol)
                if (!player.isPlaying) {
                    player.start()
                }
                updateLast(desiredVol)
            }
        }
    }

    fun playSwim(intensity: SwimIntensity) {
        val now = System.currentTimeMillis()
        if (now - lastSwimSfxMs < 420L) return
        lastSwimSfxMs = now
        when (intensity) {
            SwimIntensity.LIGHT -> playSfx("sfx_02_swim_light.wav", 0.55f)
            SwimIntensity.MEDIUM -> playSfx("sfx_02_swim_light.wav", 0.75f)
            SwimIntensity.STRONG -> playSfx("sfx_03_swim_strong.wav", 0.88f)
            SwimIntensity.NONE -> Unit
        }
    }

    fun playOrbPulse() {
        playSfx("sfx_04_orb_pulse.wav", 0.48f)
    }

    fun playBoundaryBlocked() {
        playSfx("sfx_02_swim_light.wav", 0.35f, rate = 0.82f)
    }

    fun playHealingStage(stageIndex: Int) {
        val file = when (stageIndex) {
            0 -> "sfx_05_embrace_resonance.wav"
            1 -> "sfx_06_heal_2.wav"
            2 -> "sfx_06_heal_3.wav"
            3 -> "sfx_06_heal_4.wav"
            else -> "sfx_06_heal_5.wav"
        }
        playSfx(file, 0.86f)
    }

    private fun playSfx(file: String, volume: Float, rate: Float = 1.0f) {
        if (masterMute) return
        val id = sfxMap[file] ?: return
        soundPool.play(id, volume, volume, 1, 0, rate)
    }

    fun pause() {
        masterMute = true
        runCatching { if (bgmCave?.isPlaying == true) bgmCave?.pause() }
        runCatching { if (bgmUnderwater?.isPlaying == true) bgmUnderwater?.pause() }
    }

    fun resume() {
        masterMute = false
        runCatching {
            if (currentUnderwaterMix < 0.98f && bgmCave?.isPlaying == false) bgmCave?.start()
            if (currentUnderwaterMix > 0.02f && bgmUnderwater?.isPlaying == false) bgmUnderwater?.start()
        }
    }

    fun release() {
        runCatching { bgmCave?.release() }
        runCatching { bgmUnderwater?.release() }
        runCatching { soundPool.release() }
        bgmCave = null
        bgmUnderwater = null
    }
}
