package com.yidianmofa.starpool.underwater.v3

import android.content.Context
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val PORTAL_TAG = "StarPoolInput"

internal fun Entity.enableSpatialTap(radius: Float, offsetY: Float, label: String): Boolean = try {
    val sphere = ShapeResource.createSphere(radius).offsetByTranslation(Vector3(0f, offsetY, 0f))
    components.set(CollisionComponent(listOf(sphere), PhysicsMaterialResource()))
    components.set(InteractableComponent())
    Log.i(PORTAL_TAG, "Spatial tap ready: $label (r=$radius)")
    true
} catch (e: Exception) {
    Log.w(PORTAL_TAG, "Spatial tap unavailable for $label", e)
    false
}

internal fun Modifier.starPoolSpatialTaps(
    context: Context,
    key: Any,
    targets: List<Pair<Entity?, () -> Unit>>,
    onDragDelta: ((Float, Float, Float) -> Unit)? = null,
): Modifier {
    val active = targets.mapNotNull { (entity, action) -> entity?.let { it to action } }
    if (active.isEmpty() && onDragDelta == null) return this
    return pointerInput(key, active, onDragDelta != null) {
        coroutineScope {
            for ((entity, onTap) in active) {
                launch {
                    try {
                        detectSpatialTapGesture(
                            context = context,
                            targetedToEntity = TargetEntity.hit(entity),
                        ) {
                            onTap()
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(PORTAL_TAG, "Spatial tap listener ended safely", e)
                    }
                }
            }
            if (onDragDelta != null) {
                launch {
                    try {
                        detectSpatialDragGesture(
                            context = context,
                            targetedToEntity = TargetEntity.any(),
                        ) { drag ->
                            val d = drag.dragAmount
                            onDragDelta(d.x * 0.0015f, -d.y * 0.0015f, d.z * 0.0015f)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(PORTAL_TAG, "Spatial drag listener ended safely", e)
                    }
                }
            }
        }
    }
}

internal fun handleStarPoolKeyEvent(event: KeyEvent): Boolean {
    val session = StarPoolHub.active ?: return false
    if (event.isAltPressed || event.isCtrlPressed || event.isMetaPressed) {
        return false
    }
    val key = event.keyCode
    val handled = when (key) {
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_R, KeyEvent.KEYCODE_1, KeyEvent.KEYCODE_2,
        KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_SPACE,
        KeyEvent.KEYCODE_J, KeyEvent.KEYCODE_X, KeyEvent.KEYCODE_F, KeyEvent.KEYCODE_M, KeyEvent.KEYCODE_H -> true
        else -> false
    }
    if (!handled) return false

    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
        when (key) {
            KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP -> {
                val crossed = session.stepSwim(0, 1)
                val s = session.activeSwim
                Log.i("ReefSwim", "input=${KeyEvent.keyCodeToString(key)} crossed=$crossed chapter=${session.chapter} targetWorld=${s.targetX},${s.targetZ}")
            }
            KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN -> {
                val crossed = session.stepSwim(0, -1)
                val s = session.activeSwim
                Log.i("ReefSwim", "input=${KeyEvent.keyCodeToString(key)} crossed=$crossed chapter=${session.chapter} targetWorld=${s.targetX},${s.targetZ}")
            }
            KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT -> {
                session.stepSwim(-1, 0)
                val s = session.activeSwim
                Log.i("ReefSwim", "input=${KeyEvent.keyCodeToString(key)} targetWorld=${s.targetX},${s.targetZ}")
            }
            KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                session.stepSwim(1, 0)
                val s = session.activeSwim
                Log.i("ReefSwim", "input=${KeyEvent.keyCodeToString(key)} targetWorld=${s.targetX},${s.targetZ}")
            }
            KeyEvent.KEYCODE_R -> {
                if (session.inputLocked) StarPoolHub.onReplayKey?.invoke()
                session.homeSwim()
                val s = session.activeSwim
                Log.i("ReefSwim", "input=KEYCODE_R targetWorld=${s.targetX},${s.targetZ}")
            }
            KeyEvent.KEYCODE_1 -> {
                session.switchTo(StarPoolChapter.SHALLOW_REEF, "key_1")
                Log.i("StarPool", "input=KEYCODE_1 chapter=${session.chapter}")
            }
            KeyEvent.KEYCODE_2 -> {
                session.switchTo(StarPoolChapter.DEEP_OCEAN, "key_2")
                Log.i("StarPool", "input=KEYCODE_2 chapter=${session.chapter}")
            }
            KeyEvent.KEYCODE_TAB -> {
                val next = session.toggleChapter("key_tab")
                Log.i("StarPool", "input=KEYCODE_TAB chapter=$next")
            }
            KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_SPACE -> {
                session.triggerEcoPulse(System.nanoTime(), "key_pulse")
                Log.i("StarPool", "input=KEYCODE_PULSE count=${session.pulseCount} chapter=${session.chapter}")
            }
            KeyEvent.KEYCODE_J -> StarPoolHub.onJellyTap?.invoke()
            KeyEvent.KEYCODE_X -> StarPoolHub.onExploreKey?.invoke()
            KeyEvent.KEYCODE_F -> {
                StarPoolHub.onQuickInteract?.invoke(session.chapter)
                Log.i("StarPool", "input=KEYCODE_F chapter=${session.chapter}")
            }
            KeyEvent.KEYCODE_M -> {
                val m = OceanAudio15.toggleMute()
                session.setMutedState(m)
                Log.i("StarPool", "input=KEYCODE_M muted=$m")
            }
            KeyEvent.KEYCODE_H -> {
                val vis = session.toggleHud()
                Log.i("StarPool", "input=KEYCODE_H hudVisible=$vis")
            }
        }
    }
    return true
}
