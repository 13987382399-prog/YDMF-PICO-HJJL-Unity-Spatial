package com.yidianmofa.starpool.underwater.platform

import android.util.Log
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity
import com.yidianmofa.starpool.underwater.v3.StarPoolHub
import com.yidianmofa.starpool.underwater.v3.Stroke04
import com.yidianmofa.starpool.underwater.v3.handleStarPoolKeyEvent

class LaunchActivity : SpatialLaunchActivity() {
    private val stroke04 = Stroke04()

    private fun swim04(direction: Int, label: String) {
        val session = StarPoolHub.active ?: return
        if (direction == 0) return
        val crossed = session.stepSwim(0, direction)
        val s = session.activeSwim
        Log.i(
            "ReefSwim",
            "input=$label dir=$direction crossed=$crossed chapter=${session.chapter} targetWorld=${s.targetX},${s.targetZ}",
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (StarPoolHub.active == null || event.pointerCount != 1) {
            stroke04.cancel()
        } else {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> stroke04.down(event.x, event.y)
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN -> stroke04.cancel()
                MotionEvent.ACTION_UP -> swim04(
                    stroke04.up(event.x, event.y, resources.displayMetrics.density, event.eventTime),
                    "SWIPE",
                )
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (StarPoolHub.active != null &&
            event.actionMasked == MotionEvent.ACTION_SCROLL &&
            event.isFromSource(InputDevice.SOURCE_CLASS_POINTER)
        ) {
            val dir = stroke04.scroll(
                event.getAxisValue(MotionEvent.AXIS_VSCROLL),
                event.getAxisValue(MotionEvent.AXIS_HSCROLL),
                event.eventTime,
            )
            if (dir != 0) {
                swim04(dir, "VSCROLL")
                return true
            }
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (handleStarPoolKeyEvent(event)) return true
        return super.dispatchKeyEvent(event)
    }
}
