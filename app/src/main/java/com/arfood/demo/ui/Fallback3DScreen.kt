package com.arfood.demo.ui

import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.arfood.demo.ar.applyPlateColor
import com.arfood.demo.ar.applyPreviewScale
import com.arfood.demo.ar.configureShadowsOnView
import com.arfood.demo.model.DishConfig
import com.arfood.demo.model.PlateColor
import com.google.android.filament.LightManager
import com.google.android.filament.utils.Manipulator
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Float4
import io.github.sceneview.Scene
import io.github.sceneview.gesture.CameraGestureDetector
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.node.LightNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.node.Node
import io.github.sceneview.rememberCameraManipulator
import io.github.sceneview.rememberCameraNode
import io.github.sceneview.rememberCollisionSystem
import io.github.sceneview.rememberEngine
import io.github.sceneview.rememberEnvironment
import io.github.sceneview.rememberEnvironmentLoader
import io.github.sceneview.rememberMainLightNode
import io.github.sceneview.rememberMaterialLoader
import io.github.sceneview.rememberModelLoader
import io.github.sceneview.rememberNodes
import io.github.sceneview.rememberView

@Composable
fun Fallback3DScreen(
    dish: DishConfig,
    fallbackBanner: String?,
    onBack: () -> Unit
) {
    val engine = rememberEngine()
    val modelLoader = rememberModelLoader(engine)
    val materialLoader = rememberMaterialLoader(engine)
    val environmentLoader = rememberEnvironmentLoader(engine)
    val environment = rememberEnvironment(environmentLoader, isOpaque = false)
    val view = rememberView(engine)
    val collisionSystem = rememberCollisionSystem(view)
    val childNodes = rememberNodes()
    val mainLightNode = rememberMainLightNode(engine) {
        intensity = 95_000f
        color = Float4(1f, 0.98f, 0.95f, 1f)
        lightDirection = Float3(-0.35f, -0.82f, -0.45f)
    }
    val fillLightNode = remember(engine) {
        LightNode(
            engine = engine,
            type = LightManager.Type.DIRECTIONAL
        ) {
            color(0.96f, 0.97f, 1.0f)
            intensity(34_000f)
            direction(0.55f, -0.45f, -0.70f)
            castShadows(false)
        }
    }

    DisposableEffect(fillLightNode) {
        childNodes += fillLightNode
        onDispose {
            childNodes -= fillLightNode
            runCatching { fillLightNode.destroy() }
        }
    }

    val context = LocalContext.current
    val homeCameraPos = remember { Position(0f, 0.19f, 0.32f) }
    val homeTargetPos = remember { Position(0f, 0f, 0f) }

    val filamentManipulator = remember {
        Manipulator.Builder()
            .targetPosition(homeTargetPos.x, homeTargetPos.y, homeTargetPos.z)
            .orbitHomePosition(homeCameraPos.x, homeCameraPos.y, homeCameraPos.z)
            .zoomSpeed(0f)
            .panning(false)
            .build(Manipulator.Mode.ORBIT)
    }
    val cameraNode = rememberCameraNode(engine) {
        position = homeCameraPos
        lookAt(homeTargetPos)
    }
    val cameraManipulator = rememberCameraManipulator(
        orbitHomePosition = homeCameraPos,
        targetPosition = homeTargetPos,
        creator = { CameraGestureDetector.DefaultCameraManipulator(filamentManipulator) }
    )

    LaunchedEffect(view) {
        configureShadowsOnView(view)
    }

    var selectedPortion by remember(dish.id) { mutableStateOf(dish.defaultPortion()) }
    var selectedPlateColor by remember(dish.id) { mutableStateOf(PlateColor.CLASSIC) }
    var currentYawDeg by remember(dish.id) { mutableFloatStateOf(dish.defaultRotationYDeg) }
    var zoomFactor by remember(dish.id) { mutableFloatStateOf(1f) }
    var blockOrbitUntilUp by remember(dish.id) { mutableStateOf(false) }

    val scaleDetector = remember(context, dish.id) {
        ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val sf = detector.scaleFactor
                    if (sf.isFinite() && sf > 0f) {
                        zoomFactor = (zoomFactor * sf).coerceIn(0.65f, 1.85f)
                    }
                    return true
                }
            }
        )
    }

    val defaultCm = dish.defaultPortion().diameterCm.coerceAtLeast(1)
    val portionRatio = (selectedPortion.diameterCm.toFloat() / defaultCm).coerceIn(0.80f, 1.08f)
    val previewHalfExtent = 0.105f * portionRatio

    var isModelLoading by remember(dish.id) { mutableStateOf(true) }
    var modelLoadError by remember(dish.id) { mutableStateOf<String?>(null) }
    var modelNode by remember(dish.id) { mutableStateOf<ModelNode?>(null) }
    var dishPivotNode by remember(dish.id) { mutableStateOf<Node?>(null) }

    DisposableEffect(dish.id) {
        onDispose {
            dishPivotNode?.let { childNodes -= it }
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
                val loadedModel = ModelNode(modelInstance = instance).apply {
                    isEditable = false
                    isShadowCaster = true
                    isShadowReceiver = true
                }
                applyPreviewScale(loadedModel, previewHalfExtent)
                applyPlateColor(
                    modelNode = loadedModel,
                    ceramicKeyword = dish.ceramicMaterialKeyword,
                    supportsPlateColor = dish.supportsPlateColor,
                    plateColor = selectedPlateColor
                )

                val pivot = Node(engine = engine).apply {
                    position = Position(0f, 0f, 0f)
                    rotation = Rotation(0f, currentYawDeg, 0f)
                    scale = Scale(zoomFactor)
                    addChildNode(loadedModel)
                }

                modelNode = loadedModel
                dishPivotNode = pivot
                childNodes += pivot
            }
        } catch (t: Throwable) {
            modelLoadError = t.localizedMessage ?: "Failed to load 3D dish model."
        } finally {
            isModelLoading = false
        }
    }

    LaunchedEffect(previewHalfExtent, modelNode) {
        modelNode?.let { applyPreviewScale(it, previewHalfExtent) }
    }

    LaunchedEffect(zoomFactor, dishPivotNode) {
        dishPivotNode?.scale = Scale(zoomFactor)
    }

    LaunchedEffect(selectedPlateColor, modelNode) {
        modelNode?.let {
            applyPlateColor(
                modelNode = it,
                ceramicKeyword = dish.ceramicMaterialKeyword,
                supportsPlateColor = dish.supportsPlateColor,
                plateColor = selectedPlateColor
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1A1F2B), Color(0xFF0E1117))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, start = 16.dp, end = 16.dp, bottom = 6.dp),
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
                    color = CardBg,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "Interactive 3D",
                        color = AccentOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val statusText = when {
                modelLoadError != null -> modelLoadError!!
                isModelLoading -> "Loading 3D dish model..."
                fallbackBanner != null -> "$fallbackBanner • Drag to orbit • Pinch to zoom"
                else -> "Drag to orbit • Pinch to zoom"
            }

            StatusBanner(
                text = statusText,
                isLoading = isModelLoading,
                isError = modelLoadError != null
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Scene(
                modifier = Modifier.fillMaxSize(),
                engine = engine,
                modelLoader = modelLoader,
                materialLoader = materialLoader,
                environmentLoader = environmentLoader,
                view = view,
                isOpaque = false,
                environment = environment,
                mainLightNode = mainLightNode,
                cameraNode = cameraNode,
                childNodes = childNodes,
                collisionSystem = collisionSystem,
                cameraManipulator = cameraManipulator,
                onTouchEvent = { motionEvent, _ ->
                    scaleDetector.onTouchEvent(motionEvent)
                    val action = motionEvent.actionMasked
                    when {
                        motionEvent.pointerCount > 1 || scaleDetector.isInProgress -> {
                            if (!blockOrbitUntilUp) {
                                cameraManipulator.grabEnd()
                                blockOrbitUntilUp = true
                            }
                            true
                        }
                        action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL -> {
                            if (blockOrbitUntilUp) {
                                blockOrbitUntilUp = false
                                true
                            } else {
                                false
                            }
                        }
                        blockOrbitUntilUp -> true
                        else -> false
                    }
                }
            )
        }

        DishControlPanel(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            dish = dish,
            selectedPortion = selectedPortion,
            selectedPlateColor = selectedPlateColor,
            showActionButtons = modelNode != null,
            scaleBadgeLabel = "Ø ${selectedPortion.diameterCm} cm • 3D Preview",
            onPortionSelected = { selectedPortion = it },
            onPlateColorSelected = { selectedPlateColor = it },
            onRotateClick = {
                dishPivotNode?.let { pivot ->
                    currentYawDeg = (currentYawDeg + 45f) % 360f
                    pivot.rotation = Rotation(0f, currentYawDeg, 0f)
                }
            },
            onResetClick = {
                currentYawDeg = dish.defaultRotationYDeg
                zoomFactor = 1f
                dishPivotNode?.rotation = Rotation(0f, currentYawDeg, 0f)
                dishPivotNode?.scale = Scale(1f)
                selectedPortion = dish.defaultPortion()
                runCatching {
                    filamentManipulator.jumpToBookmark(filamentManipulator.homeBookmark)
                }
            }
        )
    }
}
