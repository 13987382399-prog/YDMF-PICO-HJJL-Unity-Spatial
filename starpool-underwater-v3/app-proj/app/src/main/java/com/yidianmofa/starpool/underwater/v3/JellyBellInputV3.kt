package com.yidianmofa.starpool.underwater.v3

import android.content.Context
import android.util.Log
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import kotlinx.coroutines.CancellationException

private const val TAG = "JellyEncounterV3"

/** Local metres: the 0.42 m bell in v3_creatures.py, not the whole tentacle AABB. */
internal fun Entity.enableJellyBellTap(): Boolean = try {
    val bell = ShapeResource.createSphere(0.43f).offsetByTranslation(Vector3(0f, 0.118f, 0f))
    components.set(CollisionComponent(listOf(bell), PhysicsMaterialResource()))
    components.set(InteractableComponent())
    Log.i(TAG, "Jelly bell target ready")
    true
} catch (e: Exception) {
    Log.w(TAG, "No jelly bell target; continuing ambient scene", e)
    false
}

/** Let the platform resolve the input source. No tracking permission or camera motion. */
internal fun Modifier.jellyBellTap(
    context: Context,
    target: Entity?,
    encounter: JellyEncounterV3,
): Modifier {
    if (target == null) return this
    return pointerInput(target, encounter) {
        try {
            detectSpatialTapGesture(context = context, targetedToEntity = TargetEntity.hit(target)) {
                if (encounter.trigger(System.nanoTime())) Log.i(TAG, "Jelly bell tapped: ${it.interactionKind}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Spatial tap unavailable; continuing ambient scene", e)
        }
    }
}
