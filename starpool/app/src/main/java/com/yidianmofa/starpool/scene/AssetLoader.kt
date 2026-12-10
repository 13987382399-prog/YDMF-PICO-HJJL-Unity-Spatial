package com.yidianmofa.starpool.scene

import android.content.Context
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "STARP_ASSET"

/**
 * Tripo API / Spatial Editor 资产热替换加载器：
 * 只需将 Tripo 导出的 .glb 或 .usdz 放进 app/src/main/assets/models/ 目录，
 * 如 cave_arch.glb、jellyfish.glb、fish.glb、crystal_quartz.glb、light_being.glb，
 * 运行时会自动优先加载精模；尚未放入时无缝降级为内置水彩程序化模型，保证 Demo 随时可运行。
 */
class AssetLoader(private val context: Context) {
    private val availableModelFiles: Set<String> by lazy {
        runCatching { context.assets.list("models")?.toSet().orEmpty() }.getOrDefault(emptySet())
    }

    suspend fun tryLoadModel(baseName: String): Entity? {
        val candidate = listOf("$baseName.glb", "$baseName.usdz", "$baseName.gltf")
            .firstOrNull { it in availableModelFiles }
            ?: return null

        return withContext(Dispatchers.IO) {
            runCatching {
                val uri = "asset://models/$candidate"
                Log.i(TAG, "Hot-loading Tripo/3D model: $uri")
                Entity.load(uri)
            }.onFailure { err ->
                Log.w(TAG, "Failed to load $candidate, falling back to procedural watercolor mesh: ${err.message}")
            }.getOrNull()
        }
    }
}
