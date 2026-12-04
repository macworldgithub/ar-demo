package com.arfood.demo.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arfood.demo.ar.ARCoreInstallResult
import com.arfood.demo.ar.ARCoreStatus
import com.arfood.demo.ar.checkARCoreStatus
import com.arfood.demo.ar.requestARCoreInstall
import com.arfood.demo.model.DishConfig

@Composable
fun ARPermissionAndInstallGate(
    dish: DishConfig,
    onBack: () -> Unit,
    onFallbackTo3D: (reason: String?) -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current

    var arCoreStatus by remember { mutableStateOf<ARCoreStatus>(ARCoreStatus.Checking) }
    var installError by remember { mutableStateOf<String?>(null) }
    var installCheckTrigger by remember { mutableIntStateOf(0) }
    var arRetryKey by remember(dish.id) { mutableIntStateOf(0) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasRequestedPermissionOnce by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        hasRequestedPermissionOnce = true
    }

    // Re-check camera permission and ARCore status whenever user returns from Settings / Play Store.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                installCheckTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(installCheckTrigger) {
        arCoreStatus = checkARCoreStatus(context)
    }

    LaunchedEffect(arCoreStatus, hasCameraPermission) {
        when (val status = arCoreStatus) {
            is ARCoreStatus.Unsupported -> onFallbackTo3D(status.reason)
            ARCoreStatus.SupportedInstalled -> {
                if (!hasCameraPermission && !hasRequestedPermissionOnce) {
                    hasRequestedPermissionOnce = true
                    permissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
            else -> Unit
        }
    }

    when (val status = arCoreStatus) {
        ARCoreStatus.Checking -> {
            GateLoadingCard(
                title = "Checking AR Support…",
                subtitle = "Verifying Google Play Services for AR",
                onBack = onBack
            )
        }
        is ARCoreStatus.Unsupported -> {
            // LaunchedEffect transitions immediately to Fallback3DScreen.
            GateLoadingCard(
                title = "Opening 3D Viewer…",
                subtitle = status.reason,
                onBack = onBack
            )
        }
        ARCoreStatus.NeedsInstall -> {
            GatePromptCard(
                title = "Install Google Play Services for AR",
                body = installError
                    ?: "Google Play Services for AR is needed to detect your table and show ${dish.name} at real size.",
                primaryLabel = "Install / Update ARCore",
                onPrimaryClick = {
                    if (activity != null) {
                        when (val res = requestARCoreInstall(activity, userRequestedInstall = true)) {
                            ARCoreInstallResult.Installed -> {
                                installError = null
                                arCoreStatus = ARCoreStatus.SupportedInstalled
                            }
                            ARCoreInstallResult.InstallRequested -> installError = null
                            ARCoreInstallResult.UserDeclined ->
                                installError = "Installation cancelled. You can still inspect the dish in 3D."
                            is ARCoreInstallResult.Unsupported ->
                                onFallbackTo3D(res.reason)
                            is ARCoreInstallResult.Failed -> installError = res.reason
                        }
                    }
                },
                secondaryLabel = "View in 3D Instead",
                onSecondaryClick = { onFallbackTo3D("ARCore not installed") },
                onBack = onBack
            )
        }
        ARCoreStatus.SupportedInstalled -> {
            if (hasCameraPermission) {
                key(dish.id, arRetryKey) {
                    ARFoodScreen(
                        dish = dish,
                        onBack = onBack,
                        onOpen3DFallback = { onFallbackTo3D(null) },
                        onRetryAR = { arRetryKey++ }
                    )
                }
            } else {
                val permanentlyDenied = hasRequestedPermissionOnce &&
                    activity != null &&
                    !ActivityCompat.shouldShowRequestPermissionRationale(
                        activity,
                        Manifest.permission.CAMERA
                    )

                GatePromptCard(
                    title = "Camera Access Required",
                    body = if (permanentlyDenied) {
                        "Camera permission was denied. Enable it in App Settings to place ${dish.name} on your table, or switch to the 3D viewer."
                    } else {
                        "Camera access is needed to detect your table and place ${dish.name} at true 1:1 scale."
                    },
                    primaryLabel = if (permanentlyDenied) "Open App Settings" else "Grant Camera Permission",
                    onPrimaryClick = {
                        if (permanentlyDenied) {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            context.startActivity(intent)
                        } else {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    secondaryLabel = "View in 3D Instead",
                    onSecondaryClick = { onFallbackTo3D("Camera permission skipped") },
                    onBack = onBack
                )
            }
        }
    }
}

@Composable
private fun GateLoadingCard(
    title: String,
    subtitle: String,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .statusBarsPadding()
            .padding(24.dp)
    ) {
        Surface(
            onClick = onBack,
            color = CardBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.align(Alignment.TopStart)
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
            modifier = Modifier.align(Alignment.Center),
            color = CardBg,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = AccentOrange,
                    strokeWidth = 2.5.dp
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(text = title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = subtitle, color = MutedText, fontSize = 13.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun GatePromptCard(
    title: String,
    body: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    onSecondaryClick: () -> Unit,
    onBack: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceDark)
            .statusBarsPadding()
            .padding(24.dp)
    ) {
        Surface(
            onClick = onBack,
            color = CardBg,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier.align(Alignment.TopStart)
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
            modifier = Modifier.align(Alignment.Center).fillMaxWidth(),
            color = CardBg,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = body,
                    color = MutedText,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onPrimaryClick,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = primaryLabel, color = Color.White, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onSecondaryClick,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(text = secondaryLabel, color = Color.White, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

