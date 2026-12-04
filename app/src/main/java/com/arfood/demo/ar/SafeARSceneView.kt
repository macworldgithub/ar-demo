package com.arfood.demo.ar

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.google.android.filament.Engine
import com.google.android.filament.Scene
import com.google.android.filament.View
import com.google.ar.core.Config
import com.google.ar.core.Frame
import com.google.ar.core.LightEstimate
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.FatalException
import dev.romainguy.kotlin.math.Float4
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.camera.ARCameraStream
import io.github.sceneview.ar.node.ARCameraNode
import io.github.sceneview.collision.CollisionSystem
import io.github.sceneview.environment.Environment
import io.github.sceneview.gesture.GestureDetector
import io.github.sceneview.loaders.EnvironmentLoader
import io.github.sceneview.loaders.MaterialLoader
import io.github.sceneview.loaders.ModelLoader
import io.github.sceneview.node.LightNode

/**
 * Defensive [ARSceneView] subclass that prevents SceneView 2.3.0's uncaught
 * `ARSession.updateOrNull()` exceptions and async teardown races from crashing the app.
 */
class SafeARSceneView(
    context: Context,
    activity: ComponentActivity?,
    lifecycle: Lifecycle?,
    engine: Engine,
    modelLoader: ModelLoader,
    materialLoader: MaterialLoader,
    environmentLoader: EnvironmentLoader,
    scene: Scene,
    view: View,
    renderer: com.google.android.filament.Renderer,
    cameraNode: ARCameraNode,
    mainLightNode: LightNode,
    environment: Environment,
    collisionSystem: CollisionSystem,
    cameraStream: ARCameraStream?,
    sessionConfiguration: ((Session, Config) -> Unit)?,
    onSessionFailed: ((Exception) -> Unit)?,
    onTrackingFailureChanged: ((TrackingFailureReason?) -> Unit)?,
    onGestureListener: GestureDetector.OnGestureListener?,
    onSessionUpdated: ((Session, Frame) -> Unit)?
) : ARSceneView(
    context = context,
    sharedActivity = activity,
    sharedLifecycle = lifecycle,
    sharedEngine = engine,
    sharedModelLoader = modelLoader,
    sharedMaterialLoader = materialLoader,
    sharedEnvironmentLoader = environmentLoader,
    sharedScene = scene,
    sharedView = view,
    sharedRenderer = renderer,
    sharedCameraNode = cameraNode,
    sharedMainLightNode = mainLightNode,
    sharedEnvironment = environment,
    isOpaque = true,
    sharedCollisionSystem = collisionSystem,
    sharedCameraStream = cameraStream,
    sessionConfiguration = sessionConfiguration,
    onSessionResumed = { resumedSession ->
        // SceneView 2.3.0 forces FocusMode.AUTO on resume, which hunts/blurs up close; restore FIXED focus.
        runCatching {
            val cfg = resumedSession.config
            if (cfg.focusMode != Config.FocusMode.FIXED) {
                cfg.focusMode = Config.FocusMode.FIXED
                resumedSession.configure(cfg)
            }
        }
    },
    onSessionFailed = onSessionFailed,
    onTrackingFailureChanged = onTrackingFailureChanged,
    onGestureListener = onGestureListener,
    onSessionUpdated = onSessionUpdated
) {
    @Volatile
    private var arSessionStopped = false
    private var lastLightEstimateTimestamp: Long = Long.MIN_VALUE

    override fun onSessionUpdated(session: Session, frame: Frame) {
        super.onSessionUpdated(session, frame)
        // SceneView 2.3.0 multiplies mainLightNode.intensity/color in-place on every light estimate update,
        // causing exponential decay toward 0 indoors; restore absolute intensity/color when estimate changes.
        val light = mainLightNode ?: return
        runCatching {
            val le = frame.lightEstimate
            if (le.state == LightEstimate.State.VALID && le.timestamp != lastLightEstimateTimestamp) {
                lastLightEstimateTimestamp = le.timestamp
                val rgb = le.environmentalHdrMainLightIntensity
                val peak = maxOf(rgb[0], rgb[1], rgb[2])
                if (peak > 1e-4f) {
                    light.color = Float4(
                        (rgb[0] / peak).coerceIn(0.2f, 1f),
                        (rgb[1] / peak).coerceIn(0.2f, 1f),
                        (rgb[2] / peak).coerceIn(0.2f, 1f),
                        1f
                    )
                    light.intensity = (100_000f * peak).coerceIn(22_000f, 380_000f)
                } else {
                    light.color = Float4(1f, 1f, 1f, 1f)
                    light.intensity = 22_000f
                }
            }
        }
    }

    override fun onFrame(frameTimeNanos: Long) {
        if (isDestroyed || arSessionStopped) return
        try {
            super.onFrame(frameTimeNanos)
        } catch (e: FatalException) {
            arSessionStopped = true
            runCatching { session?.pause() }
            onSessionFailed?.invoke(e)
        } catch (e: CameraNotAvailableException) {
            arSessionStopped = true
            runCatching { session?.pause() }
            onSessionFailed?.invoke(e)
        } catch (_: Exception) {
            // Skip transient frame update errors (e.g. SessionPausedException, MissingGlContextException).
        }
    }

    override fun destroy() {
        arSessionStopped = true
        // Pause and close ARCore synchronously so ARSceneView's background executor cannot race with the next AR session.
        runCatching { session?.pause() }
        runCatching { arCore.destroy() }
        super.destroy()
    }
}
