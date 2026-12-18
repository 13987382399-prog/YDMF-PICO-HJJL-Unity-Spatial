package com.yidianmofa.starpool.underwater.v3

/** Deep reef camera path, in the authored coordinates of the luminous thread. */
internal object DeepRoute {
    const val END = 12f
    const val STAR_X = 2.8f
    const val STAR_Y = 1.65f
    const val STAR_Z = -15.07f
    fun ease(u: Float): Float {
        val x = u.coerceIn(0f,1f)
        return x*x*(3f-2f*x)
    }
    fun side(z: Float) = 1.89f * ease(z/6.3f) + (STAR_X-1.89f) * ease((z-6.3f)/5.7f)
    fun lift(z: Float) = 0.48f * ease(z/5.5f) - 0.28f * ease((z-7f)/5f)
}
