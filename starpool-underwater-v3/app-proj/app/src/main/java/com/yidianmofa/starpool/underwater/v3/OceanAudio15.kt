package com.yidianmofa.starpool.underwater.v3

import android.app.Activity
import android.app.Application
import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import android.util.Log
import com.yidianmofa.starpool.underwater.R
import kotlin.math.abs
import kotlin.math.sin

/**
 * Module A3: Decoupled underwater ambient & spatial cue audio controller for Sea03.
 * Bound strictly to active Spatial foreground lifecycle; fails gracefully on audio-less headless targets.
 */
internal object OceanAudio15 : Application.ActivityLifecycleCallbacks {
    private var shallowBgm: MediaPlayer? = null
    private var ambient: MediaPlayer? = null
    private var cue: MediaPlayer? = null
    private var foreground = true
    val canNarrate get() = foreground && !muted
    var narrating = false
    private var muted = false
    private var failed = false
    private var active = false
    private var gain = 0f
    private var chapterBlend = 0f
    private var lastShallowGain = -1f
    private var lastDeepGain = -1f
    private var clock = 0f
    private var tapWasActive = false
    private var deepCueArmed = true
    private var cueCount = 0
    private var owner: Any? = null

    fun computeChapterCrossfade(blend: Float): Pair<Float, Float> {
        val b = blend.coerceIn(0f, 1f)
        val angle = b * (Math.PI.toFloat() * 0.5f)
        return kotlin.math.cos(angle) to sin(angle)
    }

    fun computeOpticalFocusSoftness(distanceMeters: Float): Float {
        if (!distanceMeters.isFinite()) return 1f
        val u = ((distanceMeters - 3.8f) / (15.8f - 3.8f)).coerceIn(0f, 1f)
        return u * u * (3f - 2f * u)
    }

    private inline fun safely(op: () -> Unit) {
        if (failed) return
        try {
            op()
        } catch (e: Exception) {
            failed = true
            Log.w("Sea03", "Sea03Audio unavailable; preserving silent spatial exploration", e)
            releasePlayers()
        }
    }

    private fun releasePlayers() {
        runCatching { shallowBgm?.release() }
        runCatching { ambient?.release() }
        runCatching { cue?.release() }
        shallowBgm = null
        ambient = null
        cue = null
        gain = 0f
        lastShallowGain = -1f
        lastDeepGain = -1f
        active = false
    }

    fun attach(context: Context, token: Any) {
        releasePlayers()
        failed = false
        owner = token
        foreground = true
        tapWasActive = false
        deepCueArmed = true
        chapterBlend = 0f
        safely {
            val appCtx = context.applicationContext
            val shallowLoop = MediaPlayer.create(appCtx, R.raw.sea03_shallow_bgm)
            val loop = MediaPlayer.create(appCtx, R.raw.sea03_ambient)
            val arrival = MediaPlayer.create(appCtx, R.raw.sea03_cue)
            if (loop == null && shallowLoop == null) {
                Log.w("Sea03", "Sea03Audio MediaPlayers returned null; staying silent")
                arrival?.release()
                return@safely
            }
            shallowLoop?.apply {
                isLooping = true
                setVolume(0f, 0f)
            }
            loop?.apply {
                isLooping = true
                setVolume(0f, 0f)
            }
            shallowBgm = shallowLoop
            ambient = loop
            arrival?.setVolume(0.62f, 0.62f)
            cue = arrival
            Log.i("Sea03", "Sea03Audio ready shallowMs=${shallowLoop?.duration ?: 0} ambientMs=${loop?.duration ?: 0} cueMs=${arrival?.duration ?: 0}")
            sync()
        }
    }

    fun detach(token: Any) {
        if (owner === token) {
            owner = null
            releasePlayers()
        }
    }

    private fun sync() = safely {
        if ((ambient != null || shallowBgm != null) && foreground && !muted) {
            if (!active) {
                gain = 0f
                lastShallowGain = -1f
                lastDeepGain = -1f
                shallowBgm?.setVolume(0f, 0f)
                ambient?.setVolume(0f, 0f)
                shallowBgm?.start()
                ambient?.start()
                active = true
            }
        } else {
            if (active) {
                shallowBgm?.pause()
                ambient?.pause()
                active = false
            }
            cue?.let {
                if (it.isPlaying) {
                    it.pause()
                    it.seekTo(0)
                }
            }
        }
    }

    fun isMuted(): Boolean = muted

    fun toggleMute(): Boolean {
        muted = !muted
        sync()
        Log.i("Sea03", "Sea03Audio muted=$muted")
        return muted
    }

    fun playCue(reason: String) {
        if (muted || failed) return
        safely {
            cue?.let { player ->
                if (player.isPlaying) player.seekTo(0)
                player.start()
                cueCount++
                Log.i("Sea03", "Sea03Audio cue #$cueCount (reason=$reason)")
            }
        }
    }

    fun advance(dt: Float, swimZ: Float, jellyTapResponse: Float, isDeepChapter: Boolean = true) {
        if (!active || !dt.isFinite() || dt <= 0f) return
        safely {
            val h = dt.coerceAtMost(0.05f)
            clock += h
            val depthNorm = (swimZ / 4.2f).coerceIn(0f, 1f)
            val swell = 0.04f * sin(clock * 0.45f)
            val baseGain = if (isDeepChapter) 0.58f - 0.10f * depthNorm else 0.46f
            val targetGain = (baseGain + swell).coerceIn(0.32f, 0.68f) * if (narrating) 0.38f else 1f
            gain += (targetGain - gain) * h * 1.65f
            val targetBlend = if (isDeepChapter) 1f else 0f
            chapterBlend += (targetBlend - chapterBlend) * (h * 0.55f).coerceAtMost(1f)
            val (wShallow, wDeep) = computeChapterCrossfade(chapterBlend)
            val shallowVol = gain * wShallow
            val deepVol = if (shallowBgm == null) gain else gain * wDeep
            if (abs(shallowVol - lastShallowGain) > 0.005f || lastShallowGain < 0f) {
                shallowBgm?.setVolume(shallowVol, shallowVol)
                lastShallowGain = shallowVol
            }
            if (abs(deepVol - lastDeepGain) > 0.005f || lastDeepGain < 0f) {
                ambient?.setVolume(deepVol, deepVol)
                lastDeepGain = deepVol
            }

            if (isDeepChapter) {
                if (swimZ < 0.8f) deepCueArmed = true
                val deepCrossing = deepCueArmed && swimZ >= 2.2f
                if (deepCrossing) deepCueArmed = false

                val tapActive = jellyTapResponse > 0.35f
                val tapRising = tapActive && !tapWasActive
                tapWasActive = tapActive

                if (deepCrossing || tapRising) {
                    playCue(if (deepCrossing) "deep=true" else "tap=true")
                }
            }
        }
    }

    override fun onActivityResumed(a: Activity) {
        foreground = true
        lastShallowGain = -1f
        lastDeepGain = -1f
        sync()
    }

    override fun onActivityPaused(a: Activity) {
        foreground = false
        sync()
    }

    override fun onActivityCreated(a: Activity, b: Bundle?) {}
    override fun onActivityDestroyed(a: Activity) {}
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityStopped(a: Activity) {}
    override fun onActivityStarted(a: Activity) {}
}
