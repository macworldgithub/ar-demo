package com.arfood.demo.ui

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arfood.demo.ar.ARFrameHolder
import com.arfood.demo.ar.SafeARSceneView
import com.arfood.demo.ar.applyPlateColor
import com.arfood.demo.ar.applyTrueScale
import com.arfood.demo.ar.configureShadowsOnView
import com.arfood.demo.ar.findStrictTableHit
import com.arfood.demo.ar.levelPoseAt
import com.arfood.demo.ar.resolveRootPlane
import com.arfood.demo.model.DishConfig
import com.arfood.demo.model.PlateColor
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import io.github.sceneview.ar.getDescription
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.ar.rememberARCameraNode
import io.github.sceneview.ar.rememberARCameraStream
import io.github.sceneview.ar.rememberAREnvironment
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.rememberCollisionSystem
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberOnGestureListener
import io.github.sceneview.rememberRenderer
import io.github.sceneview.rememberScene
import io.github.sceneview.rememberView
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun ARFoodScreen(
    dish: DishConfig,
    onBack: () -> Unit,
    onOpen3DFallback: () -> Unit,
    onRetryAR: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val componentActivity = remember(context) { context.findComponentActivity() }
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val environmentLoader = rememberEnvironmentLoader(engine)
    val scene = rememberScene(engine)
    val view = rememberView(engine)
    val renderer = rememberRenderer(engine)
    val cameraNode = rememberARCameraNode(engine)
    val mainLightNode = rememberMainLightNode(engine)
    val environment = rememberAREnvironment(engine)
    val cameraStream = rememberARCameraStream(materialLoader)
    val childNodes = rememberNodes()
    val collisionSystem = rememberCollisionSystem(view)
    val frameHolder = remember { ARFrameHolder() }

    LaunchedEffect(view) {
        configureShadowsOnView(view)
    }

    var selectedPortion by remember(dish.id) { mutableStateOf(dish.defaultPortion()) }
    var selectedPlateColor by remember(dish.id) { mutableStateOf(PlateColor.CLASSIC) }
    var currentYawDeg by remember(dish.id) { mutableFloatStateOf(dish.defaultRotationYDeg) }

    var isModelLoading by remember(dish.id) { mutableStateOf(true) }
    var modelLoadError by remember(dish.id) { mutableStateOf<String?>(null) }
    var reusableModelNode by remember(dish.id) { mutableStateOf<ModelNode?>(null) }
    var dishPivotNode by remember(dish.id) { mutableStateOf<Node?>(null) }
    var currentAnchorNode by remember { mutableStateOf<AnchorNode?>(null) }
    var trackedPlane by remember { mutableStateOf<Plane?>(null) }

    var hasDetectedPlane by remember { mutableStateOf(false) }
    var isTrackingLost by remember { mutableStateOf(false) }
    var trackingFailureReason by remember { mutableStateOf<TrackingFailureReason?>(null) }
    var sessionError by remember { mutableStateOf<String?>(null) }

    var isDragging by remember { mutableStateOf(false) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetZ by remember { mutableFloatStateOf(0f) }
    var lastValidDragPose by remember { mutableStateOf<Pose?>(null) }
    var lastValidDragPlane by remember { mutableStateOf<Plane?>(null) }

    fun resetPlacement() {
        val anchorNode = currentAnchorNode
        val pivot = dishPivotNode
        if (anchorNode != null) {
            pivot?.let { anchorNode.removeChildNode(it) }
            childNodes -= anchorNode
            runCatching { anchorNode.anchor.detach() }
        }
        currentAnchorNode = null
        trackedPlane = null
        frameHolder.trackingLostSinceMs = 0L
        isTrackingLost = false
        isDragging = false
        lastValidDragPose = null
        lastValidDragPlane = null
        currentYawDeg = dish.defaultRotationYDeg
        pivot?.rotation = Rotation(0f, currentYawDeg, 0f)
        selectedPortion = dish.defaultPortion()
        frameHolder.arSceneView?.planeRenderer?.isVisible = true
    }

    DisposableEffect(dish.id) {
        onDispose {
            runCatching { frameHolder.session?.pause() }
            runCatching { currentAnchorNode?.anchor?.detach() }
            childNodes.clear()
        }
    }

    LaunchedEffect(dish.id, modelLoader) {
        isModelLoading = true
        modelLoadError = null
        try {
            val instance = modelLoader.loadModelInstance(dish.modelAssetPath)
            if (instance == null) {
                modelLoadError = "Could not load 3D model (${dish.modelAssetPath})."
            } else {
                val model = ModelNode(modelInstance = instance).apply {
                    isEditable = false
                    isPositionEditable = false
                    isRotationEditable = false
                    isScaleEditable = false
                    isTouchable = false
                    isShadowCaster = true
                    isShadowReceiver = true
                }
                applyTrueScale(model, selectedPortion.diameterMeters)
                applyPlateColor(
                    modelNode = model,
                    ceramicKeyword = dish.ceramicMaterialKeyword,
                    supportsPlateColor = dish.supportsPlateColor,
                    plateColor = selectedPlateColor
                )

                val pivot = Node(engine = engine).apply {
                    position = Position(0f, 0f, 0f)
                    rotation = Rotation(0f, currentYawDeg, 0f)
                    isEditable = false
                    isTouchable = false
                    addChildNode(model)
                }

                reusableModelNode = model
                dishPivotNode = pivot
            }
        } catch (t: Throwable) {
            modelLoadError = t.localizedMessage ?: "Failed to load 3D dish model."
        } finally {
            isModelLoading = false
        }
    }

    LaunchedEffect(selectedPortion, reusableModelNode) {
        reusableModelNode?.let { applyTrueScale(it, selectedPortion.diameterMeters) }
    }

    LaunchedEffect(selectedPlateColor, reusableModelNode) {
        reusableModelNode?.let {
            applyPlateColor(
                modelNode = it,
                ceramicKeyword = dish.ceramicMaterialKeyword,
                supportsPlateColor = dish.supportsPlateColor,
                plateColor = selectedPlateColor
            )
        }
    }

    val gestureListener = rememberOnGestureListener(
        onSingleTapConfirmed = { motionEvent, _ ->
            val pivot = dishPivotNode
            if (currentAnchorNode == null && !isTrackingLost && pivot != null) {
                val tableHit = findStrictTableHit(frameHolder.frame, motionEvent.x, motionEvent.y)
                if (tableHit != null) {
                    val hp = tableHit.hitResult.hitPose
                    val uprightPose = levelPoseAt(hp.tx(), hp.ty(), hp.tz())
                    val anchor = runCatching {
                        tableHit.plane.createAnchor(uprightPose)
                    }.getOrNull()
                    if (anchor != null) {
                        val anchorNode = AnchorNode(engine = engine, anchor = anchor).apply {
                            isEditable = false
                            isPositionEditable = false
                            isRotationEditable = false
                            isScaleEditable = false
                            isTouchable = false
                        }
                        reusableModelNode?.let { applyTrueScale(it, selectedPortion.diameterMeters) }
                        pivot.rotation = Rotation(0f, currentYawDeg, 0f)
                        anchorNode.addChildNode(pivot)
                        childNodes += anchorNode
                        currentAnchorNode = anchorNode
                        trackedPlane = tableHit.plane
                        frameHolder.arSceneView?.planeRenderer?.isVisible = false
                    }
                }
            }
        },
        onMoveBegin = { _, motionEvent, _ ->
            val anchorNode = currentAnchorNode ?: return@rememberOnGestureListener
            if (isTrackingLost || motionEvent.pointerCount != 1) return@rememberOnGestureListener

            val hit = findStrictTableHit(frameHolder.frame, motionEvent.x, motionEvent.y)
                ?: return@rememberOnGestureListener
            val hp = hit.hitResult.hitPose
            val anchorPose = anchorNode.anchor.pose
            val grabDistance = hypot(
                (hp.tx() - anchorPose.tx()).toDouble(),
                (hp.tz() - anchorPose.tz()).toDouble()
            ).toFloat()
            val maxGrabRadius = selectedPortion.diameterMeters * 0.75f + 0.06f
            if (grabDistance <= maxGrabRadius) {
                dragOffsetX = anchorPose.tx() - hp.tx()
                dragOffsetZ = anchorPose.tz() - hp.tz()
                isDragging = true
                anchorNode.updateAnchorPose = false
                lastValidDragPose = null
                lastValidDragPlane = null
            }
        },
        onMove = { _, motionEvent, _ ->
            val anchorNode = currentAnchorNode ?: return@rememberOnGestureListener
            if (!isDragging) return@rememberOnGestureListener
            if (motionEvent.pointerCount != 1 || isTrackingLost) {
                isDragging = false
                anchorNode.updateAnchorPose = true
                return@rememberOnGestureListener
            }

            val hit = findStrictTableHit(frameHolder.frame, motionEvent.x, motionEvent.y)
                ?: return@rememberOnGestureListener
            val hp = hit.hitResult.hitPose
            val targetPose = levelPoseAt(hp.tx() + dragOffsetX, hp.ty(), hp.tz() + dragOffsetZ)
            if (hit.plane.isPoseInPolygon(targetPose)) {
                anchorNode.pose = targetPose
                lastValidDragPose = targetPose
                lastValidDragPlane = hit.plane
            }
        },
        onMoveEnd = { _, _, _ ->
            val anchorNode = currentAnchorNode ?: return@rememberOnGestureListener
            val finalPose = lastValidDragPose
            val finalPlane = lastValidDragPlane
            if (isDragging && finalPose != null && finalPlane != null) {
                runCatching {
                    val newAnchor = finalPlane.createAnchor(finalPose)
                    val oldAnchor = anchorNode.anchor
                    anchorNode.anchor = newAnchor
                    trackedPlane = finalPlane
                    runCatching { oldAnchor.detach() }
                }
            }
            anchorNode.updateAnchorPose = true
            isDragging = false
            lastValidDragPose = null
            lastValidDragPlane = null
        },
        onRotate = { detector, _, _ ->
            val pivot = dishPivotNode ?: return@rememberOnGestureListener
            if (currentAnchorNode != null && !isTrackingLost) {
                val rawDelta = (detector.currentAngle - detector.lastAngle).toDouble()
                val wrappedDelta = atan2(sin(rawDelta), cos(rawDelta)).toFloat()
                val deltaDeg = -wrappedDelta * (180f / PI.toFloat())
                currentYawDeg = (currentYawDeg + deltaDeg) % 360f
                pivot.rotation = Rotation(0f, currentYawDeg, 0f)
            }
        }
        // Pinch-to-scale intentionally omitted to preserve strict 1:1 portion sizing.
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                SafeARSceneView(
                    context = ctx,
                    activity = componentActivity,
                    lifecycle = lifecycleOwner.lifecycle,
                    engine = engine,
                    modelLoader = modelLoader,
                    materialLoader = materialLoader,
                    environmentLoader = environmentLoader,
                    scene = scene,
                    view = view,
                    renderer = renderer,
                    cameraNode = cameraNode,
                    mainLightNode = mainLightNode,
                    environment = environment,
                    collisionSystem = collisionSystem,
                    cameraStream = cameraStream,
                    sessionConfiguration = { _, config ->
                        runCatching {
                            config.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL
                            config.instantPlacementMode = Config.InstantPlacementMode.DISABLED
                            config.lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                            config.focusMode = Config.FocusMode.FIXED
                            // Keep Depth API disabled for stability and to avoid monocular depth clipping.
                            config.depthMode = Config.DepthMode.DISABLED
                            frameHolder.arSceneView?.cameraStream?.isDepthOcclusionEnabled = false
                        }
                    },
                    onSessionUpdated = { session, updatedFrame ->
                        runCatching {
                            frameHolder.session = session
                            frameHolder.frame = updatedFrame

                            val cameraTracking = updatedFrame.camera.trackingState == TrackingState.TRACKING
                            val anyUpwardPlane = session.getAllTrackables(Plane::class.java).any { plane ->
                                plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                                    plane.trackingState == TrackingState.TRACKING &&
                                    plane.subsumedBy == null
                            }
                            if (hasDetectedPlane != anyUpwardPlane) {
                                hasDetectedPlane = anyUpwardPlane
                            }

                            val activeAnchorNode = currentAnchorNode
                            if (activeAnchorNode != null) {
                                val anchorTracking = activeAnchorNode.anchor.trackingState == TrackingState.TRACKING
                                val trackingOk = cameraTracking && anchorTracking
                                if (trackingOk) {
                                    frameHolder.trackingLostSinceMs = 0L
                                    if (isTrackingLost) {
                                        isTrackingLost = false
                                        activeAnchorNode.isVisible = true
                                    }
                                } else {
                                    val nowMs = SystemClock.elapsedRealtime()
                                    if (frameHolder.trackingLostSinceMs == 0L) {
                                        frameHolder.trackingLostSinceMs = nowMs
                                    } else if (nowMs - frameHolder.trackingLostSinceMs >= 1_500L && !isTrackingLost) {
                                        isTrackingLost = true
                                        activeAnchorNode.isVisible = false
                                    }
                                }

                                // Gently migrate anchor if ARCore merges its supporting plane into a larger one.
                                val currentPlane = trackedPlane
                                if (trackingOk && !isDragging && currentPlane != null && currentPlane.subsumedBy != null) {
                                    val rootPlane = resolveRootPlane(currentPlane)
                                    if (rootPlane.trackingState == TrackingState.TRACKING) {
                                        val prevPose = activeAnchorNode.anchor.pose
                                        val planeY = rootPlane.centerPose.ty()
                                        val targetY = if (abs(planeY - prevPose.ty()) < 0.04f) planeY else prevPose.ty()
                                        val reanchoredPose = levelPoseAt(prevPose.tx(), targetY, prevPose.tz())
                                        runCatching {
                                            val newAnchor = rootPlane.createAnchor(reanchoredPose)
                                            val oldAnchor = activeAnchorNode.anchor
                                            activeAnchorNode.anchor = newAnchor
                                            trackedPlane = rootPlane
                                            runCatching { oldAnchor.detach() }
                                        }
                                    }
                                }
                            } else {
                                frameHolder.trackingLostSinceMs = 0L
                                if (isTrackingLost) {
                                    isTrackingLost = false
                                }
                            }
                        }
                    },
                    onSessionFailed = { exception ->
                        sessionError = exception.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: "AR session interrupted. Retry AR or switch to 3D view."
                    },
                    onTrackingFailureChanged = { reason ->
                        trackingFailureReason = reason
                    },
                    onGestureListener = gestureListener
                ).apply {
                    frameHolder.arSceneView = this
                    planeRenderer.isEnabled = true
                    planeRenderer.isShadowReceiver = true
                    planeRenderer.isVisible = (currentAnchorNode == null)
                    this.childNodes = childNodes
                }
            },
            update = { sceneView ->
                frameHolder.arSceneView = sceneView
                sceneView.childNodes = childNodes
                sceneView.onGestureListener = gestureListener
                sceneView.planeRenderer.isEnabled = true
                sceneView.planeRenderer.isShadowReceiver = true
                sceneView.planeRenderer.isVisible = (currentAnchorNode == null)
            },
            onRelease = { sceneView ->
                sceneView.destroy()
            }
        )

        // Top navigation & status bar
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 10.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onBack,
                    color = CardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = "← Menu",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }

                Surface(
                    onClick = onOpen3DFallback,
                    color = CardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = "3D View",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val statusText = when {
                sessionError != null -> sessionError!!
                modelLoadError != null -> modelLoadError!!
                isModelLoading -> "Loading 3D dish model..."
                isTrackingLost -> "Tracking paused — point camera back at the table"
                currentAnchorNode != null -> "Drag dish to move • Twist with 2 fingers to rotate"
                trackingFailureReason != null -> trackingFailureReason!!.getDescription(context)
                hasDetectedPlane -> "Surface ready — tap the table to place dish"
                else -> "Slowly sweep camera over a flat table"
            }

            StatusBanner(
                text = statusText,
                isLoading = isModelLoading,
                isError = sessionError != null || modelLoadError != null
            )

            if (sessionError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            sessionError = null
                            onRetryAR()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentOrange)
                    ) {
                        Text(
                            text = "Retry AR",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(
                        onClick = onOpen3DFallback,
                        colors = ButtonDefaults.buttonColors(containerColor = ChipBg)
                    ) {
                        Text(
                            text = "3D Viewer",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Scanning coach overlay & tap reticle before placement
        AnimatedVisibility(
            modifier = Modifier.align(Alignment.Center),
            visible = currentAnchorNode == null && !isModelLoading && sessionError == null && modelLoadError == null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            ScanningCoachOverlay(hasDetectedPlane = hasDetectedPlane)
        }

        // Tracking lost overlay while placed
        AnimatedVisibility(
            modifier = Modifier.align(Alignment.Center),
            visible = currentAnchorNode != null && isTrackingLost,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                color = CardBg,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = AccentOrange
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Restoring table lock…",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Aim back at the table with good lighting",
                        color = MutedText,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // Bottom control card
        DishControlPanel(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            dish = dish,
            selectedPortion = selectedPortion,
            selectedPlateColor = selectedPlateColor,
            showActionButtons = currentAnchorNode != null,
            scaleBadgeLabel = "Ø ${selectedPortion.diameterCm} cm • True 1:1",
            onPortionSelected = { selectedPortion = it },
            onPlateColorSelected = { selectedPlateColor = it },
            onRotateClick = {
                dishPivotNode?.let { pivot ->
                    currentYawDeg = (currentYawDeg + 45f) % 360f
                    pivot.rotation = Rotation(0f, currentYawDeg, 0f)
                }
            },
            onResetClick = { resetPlacement() }
        )
    }
}

@Composable
private fun ScanningCoachOverlay(hasDetectedPlane: Boolean) {
    val transition = rememberInfiniteTransition(label = "scanPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(bottom = 80.dp)
    ) {
        Canvas(modifier = Modifier.size(110.dp)) {
            val radius = (size.minDimension * 0.36f) * pulse
            val ringColor = if (hasDetectedPlane) AccentOrange else Color.White.copy(alpha = 0.78f)
            drawCircle(
                color = ringColor,
                radius = radius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.25f),
                radius = radius * 0.22f,
                center = center
            )
            val tick = 10.dp.toPx()
            drawLine(ringColor, Offset(center.x - radius - tick, center.y), Offset(center.x - radius + 4f, center.y), 2.5f)
            drawLine(ringColor, Offset(center.x + radius - 4f, center.y), Offset(center.x + radius + tick, center.y), 2.5f)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            color = CardBg,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
        ) {
            Text(
                text = if (hasDetectedPlane) {
                    "Tap anywhere on the highlighted surface"
                } else {
                    "Move phone gently side-to-side to scan table"
                },
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }
    }
}

private tailrec fun Context.findComponentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.findComponentActivity()
    else -> null
}
