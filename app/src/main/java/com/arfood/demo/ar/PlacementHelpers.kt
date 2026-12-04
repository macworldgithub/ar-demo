package com.arfood.demo.ar

import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.android.filament.Colors
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.math.Position
import io.github.sceneview.node.ModelNode
import com.arfood.demo.model.PlateColor
import kotlin.math.max

/**
 * Non-Compose holder for high-frequency ARCore objects so 30-60 fps frame updates
 * never trigger Jetpack Compose recompositions.
 */
class ARFrameHolder {
    var session: Session? = null
    var frame: Frame? = null
    var arSceneView: ARSceneView? = null
    var trackingLostSinceMs: Long = 0L
}

data class TableHit(
    val hitResult: HitResult,
    val plane: Plane
)

/**
 * Returns the first valid hit strictly on a tracked horizontal upward-facing [Plane],
 * inside its polygon, not subsumed by a merged plane, and within practical tabletop distance.
 * Never falls back to raw feature points, depth points, or instant placement.
 */
fun findStrictTableHit(frame: Frame?, x: Float, y: Float): TableHit? {
    if (frame == null || frame.camera.trackingState != TrackingState.TRACKING) return null
    val hits = runCatching { frame.hitTest(x, y) }.getOrNull() ?: return null
    for (hit in hits) {
        val plane = hit.trackable as? Plane ?: continue
        if (plane.type != Plane.Type.HORIZONTAL_UPWARD_FACING) continue
        if (plane.trackingState != TrackingState.TRACKING) continue
        if (plane.subsumedBy != null) continue
        if (hit.distance < 0.12f || hit.distance > 4.5f) continue
        if (!plane.isPoseInPolygon(hit.hitPose)) continue
        return TableHit(hitResult = hit, plane = plane)
    }
    return null
}

/**
 * Walks ARCore's `subsumedBy` chain to find the surviving merged plane.
 */
fun resolveRootPlane(plane: Plane): Plane {
    var current = plane
    var guard = 0
    while (guard < 16) {
        val next = current.subsumedBy ?: break
        current = next
        guard++
    }
    return current
}

/**
 * Builds a gravity-aligned upright [Pose] at `(x, y, z)` so minor plane normal noise
 * never tilts a flat plate on the table.
 */
fun levelPoseAt(x: Float, y: Float, z: Float): Pose {
    return Pose(floatArrayOf(x, y, z), floatArrayOf(0f, 0f, 0f, 1f))
}

/**
 * Scales [modelNode] so its horizontal footprint (`max(widthX, depthZ)`) equals [targetDiameterMeters],
 * centers X/Z on `(0, 0)`, and places the bottom of the plate flush on `y = 0`.
 */
fun applyTrueScale(modelNode: ModelNode, targetDiameterMeters: Float) {
    val half = modelNode.halfExtent
    val horizExtent = max(half.x * 2f, half.z * 2f).coerceAtLeast(1e-4f)
    val s = targetDiameterMeters / horizExtent
    modelNode.scale = io.github.sceneview.math.Scale(s, s, s)
    val c = modelNode.center
    val minY = c.y - half.y
    modelNode.position = Position(
        x = -c.x * s,
        y = -minY * s,
        z = -c.z * s
    )
}

/**
 * Scales [modelNode] so its largest 3D half-extent equals [targetMaxHalfExtentMeters]
 * and centers all three axes on `(0, 0, 0)` for bounded, centered 3D preview framing.
 */
fun applyPreviewScale(modelNode: ModelNode, targetMaxHalfExtentMeters: Float) {
    val half = modelNode.halfExtent
    val maxHalf = maxOf(half.x, half.y, half.z).coerceAtLeast(1e-4f)
    val s = targetMaxHalfExtentMeters / maxHalf
    modelNode.scale = io.github.sceneview.math.Scale(s, s, s)
    val c = modelNode.center
    modelNode.position = Position(
        x = -c.x * s,
        y = -c.y * s,
        z = -c.z * s
    )
}

/**
 * Updates only the ceramic plate PBR material (if the dish specifies one) using dielectric
 * physically based parameters (`metallic = 0.0f`, calibrated roughness).
 */
fun applyPlateColor(
    modelNode: ModelNode,
    ceramicKeyword: String?,
    supportsPlateColor: Boolean,
    plateColor: PlateColor
) {
    if (!supportsPlateColor || ceramicKeyword.isNullOrBlank()) return
    modelNode.modelInstance.materialInstances
        .distinct()
        .filter { it.name.contains(ceramicKeyword, ignoreCase = true) }
        .forEach { mi ->
            val material = mi.material
            if (material.hasParameter("baseColorFactor")) {
                mi.setParameter(
                    "baseColorFactor",
                    Colors.RgbaType.SRGB,
                    plateColor.color.red,
                    plateColor.color.green,
                    plateColor.color.blue,
                    1.0f
                )
            }
            if (material.hasParameter("metallicFactor")) {
                mi.setParameter("metallicFactor", plateColor.metallic)
            }
            if (material.hasParameter("roughnessFactor")) {
                mi.setParameter("roughnessFactor", plateColor.roughness)
            }
        }
}

