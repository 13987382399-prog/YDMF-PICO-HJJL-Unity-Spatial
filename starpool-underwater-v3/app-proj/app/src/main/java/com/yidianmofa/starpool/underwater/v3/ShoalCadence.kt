package com.yidianmofa.starpool.underwater.v3

/** Only throttle distant visual writes. Simulation and interaction remain at full rate. */
internal class ShoalCadence(count: Int) {
    private val lastSlot = IntArray(count) { Int.MIN_VALUE }

    fun due(index: Int, t: Float, dx: Float, dz: Float, reacting: Boolean): Boolean {
        // Spread writes over 50 ms, even when every fish starts at the same time.
        val slot = (t * 20f + (index * 7 % 19) / 19f).toInt()
        val changed = lastSlot[index] != slot
        lastSlot[index] = slot
        return changed || reacting || dx*dx + dz*dz < 3.5f*3.5f
    }
}
