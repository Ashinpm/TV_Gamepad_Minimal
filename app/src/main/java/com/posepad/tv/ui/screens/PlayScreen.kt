package com.posepad.tv.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.posepad.tv.ActionFlash
import com.posepad.tv.LivePoseUiState
import com.posepad.tv.adb.AdbClient
import com.posepad.tv.data.AppSettings
import com.posepad.tv.data.GameAction
import com.posepad.tv.ui.components.PoseOverlay
import com.posepad.tv.ui.theme.BgObsidian
import com.posepad.tv.ui.theme.NeonAmber
import com.posepad.tv.ui.theme.NeonCoral
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.NeonLime
import com.posepad.tv.ui.theme.SurfaceCard
import com.posepad.tv.ui.theme.TextSecondary
import com.posepad.tv.vision.CameraPoseAnalyzer
import com.posepad.tv.vision.PoseSnapshot
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

@Composable
fun PlayScreen(
    settings: AppSettings,
    connectionState: AdbClient.ConnectionState,
    adbLatencyMs: Long?,
    livePose: LivePoseUiState,
    onPoseFrame: (PoseSnapshot, Long, Float) -> Unit,
    onNoPose: (Long, Float) -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleTracking: () -> Unit,
    onRecalibrate: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onOpenConnectTab: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    if (!hasCameraPermission) {
        CameraPermissionCard(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    // Track whether the recent directional action flash should be visible (~450ms)
    var showFlash by remember { mutableStateOf(false) }
    var visibleFlash by remember { mutableStateOf<ActionFlash?>(null) }
    LaunchedEffect(livePose.lastActionFlash?.timestampMs) {
        val flash = livePose.lastActionFlash ?: return@LaunchedEffect
        val age = SystemClock.elapsedRealtime() - flash.timestampMs
        if (age < 550L) {
            visibleFlash = flash
            showFlash = true
            delay(460L)
            showFlash = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
    ) {
        // 1. Live CameraX preview + zero-copy ML Kit Pose analyzer
        CameraPosePreview(
            useFrontCamera = settings.useFrontCamera,
            onPoseFrame = onPoseFrame,
            onNoPose = onNoPose,
            modifier = Modifier.fillMaxSize()
        )

        // 2. Real-time pose skeleton + lane/baseline guides
        PoseOverlay(
            pose = livePose.latestPose,
            telemetry = livePose.telemetry,
            movementMode = settings.movementMode,
            mirrorFrontPreview = settings.mirrorFrontPreview,
            showSkeleton = settings.showSkeletonOverlay,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle dark gradient scrims for crisp readability
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(BgObsidian.copy(alpha = 0.85f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, BgObsidian.copy(alpha = 0.92f))
                    )
                )
        )

        // 3. Top telemetry HUD
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ConnectionStatusPill(
                    state = connectionState,
                    onClick = onOpenConnectTab
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = SurfaceCard.copy(alpha = 0.85f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = settings.activeProfile.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }

            // Compact performance metrics bar
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricChip(
                    label = "FPS",
                    value = "%.0f".format(livePose.fps),
                    accent = NeonLime
                )
                MetricChip(
                    label = "POSE",
                    value = "${livePose.inferenceMs}ms",
                    accent = NeonCyan
                )
                MetricChip(
                    label = "ADB",
                    value = adbLatencyMs?.let { "${it}ms" } ?: "--",
                    accent = if (adbLatencyMs != null && adbLatencyMs < 40L) NeonLime else NeonAmber
                )
                MetricChip(
                    label = "CAM",
                    value = if (settings.useFrontCamera) "FRONT" else "BACK",
                    accent = Color.White
                )
            }

            // Auto-calibration banner when waiting for neutral stance
            if (livePose.trackingActive && !livePose.telemetry.isCalibrated) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceCard.copy(alpha = 0.88f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (livePose.telemetry.personVisible) {
                                "Hold neutral stance to calibrate..."
                            } else {
                                "Step into view (upper body or full body visible)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = NeonAmber
                        )
                        LinearProgressIndicator(
                            progress = { livePose.telemetry.calibrationProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = NeonAmber,
                            trackColor = Color.White.copy(alpha = 0.15f)
                        )
                    }
                }
            }
        }

        // 4. Center directional flash indicator (visible from 2–3 meters away!)
        AnimatedVisibility(
            visible = showFlash && visibleFlash != null,
            enter = fadeIn() + scaleIn(initialScale = 0.72f),
            exit = fadeOut() + scaleOut(targetScale = 1.15f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            visibleFlash?.let { flash ->
                ActionFlashBadge(flash = flash)
            }
        }

        // Paused overlay badge
        if (!livePose.trackingActive) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = BgObsidian.copy(alpha = 0.78f),
                border = androidx.compose.foundation.BorderStroke(1.dp, NeonAmber),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "TRACKING PAUSED",
                    color = NeonAmber,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
        }

        // 5. Bottom camera control dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DockActionButton(
                icon = Icons.Rounded.Cameraswitch,
                label = if (settings.useFrontCamera) "Back Cam" else "Front Cam",
                tint = Color.White,
                onClick = onSwitchCamera
            )
            DockActionButton(
                icon = if (livePose.trackingActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                label = if (livePose.trackingActive) "Pause" else "Resume",
                tint = if (livePose.trackingActive) NeonLime else NeonAmber,
                isPrimary = true,
                onClick = onToggleTracking
            )
            DockActionButton(
                icon = Icons.Rounded.CenterFocusStrong,
                label = "Calibrate",
                tint = NeonCyan,
                onClick = onRecalibrate
            )
            DockActionButton(
                icon = if (settings.showSkeletonOverlay) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                label = "Skeleton",
                tint = if (settings.showSkeletonOverlay) NeonLime else TextSecondary,
                onClick = onToggleSkeleton
            )
        }
    }
}

@Composable
private fun CameraPosePreview(
    useFrontCamera: Boolean,
    onPoseFrame: (PoseSnapshot, Long, Float) -> Unit,
    onNoPose: (Long, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnPose by rememberUpdatedState(onPoseFrame)
    val latestOnNoPose by rememberUpdatedState(onNoPose)
    val latestUseFront by rememberUpdatedState(useFrontCamera)

    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val analyzer = remember {
        CameraPoseAnalyzer(
            isFrontCamera = { latestUseFront },
            onPoseFrame = { pose, ms, fps -> latestOnPose(pose, ms, fps) },
            onNoPose = { ms, fps -> latestOnNoPose(ms, fps) }
        )
    }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            analyzer.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(useFrontCamera, lifecycleOwner) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()
            val selector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val preview = Preview.Builder()
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            val resolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(480, 360),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            val imageAnalysis = ImageAnalysis.Builder()
                .setResolutionSelector(resolutionSelector)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                .build()
                .also { it.setAnalyzer(analysisExecutor, analyzer) }

            runCatching {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    imageAnalysis
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier
    )
}

@Composable
private fun ConnectionStatusPill(
    state: AdbClient.ConnectionState,
    onClick: () -> Unit
) {
    val (dotColor, text) = when (state) {
        is AdbClient.ConnectionState.Connected -> NeonLime to "TV ${state.host}"
        is AdbClient.ConnectionState.Connecting -> NeonAmber to "Connecting..."
        is AdbClient.ConnectionState.AwaitingTvApproval -> NeonAmber to "Approve on TV"
        is AdbClient.ConnectionState.Error -> NeonCoral to "TV Error"
        is AdbClient.ConnectionState.Disconnected -> NeonCoral to "Disconnected"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = SurfaceCard.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(1.dp, dotColor.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = BgObsidian.copy(alpha = 0.75f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = TextSecondary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                fontSize = 11.sp,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ActionFlashBadge(flash: ActionFlash) {
    val (icon, title, color) = when (flash.action) {
        GameAction.JUMP -> Triple(Icons.Rounded.ArrowUpward, "JUMP", NeonLime)
        GameAction.CROUCH -> Triple(Icons.Rounded.ArrowDownward, "ROLL", NeonAmber)
        GameAction.MOVE_LEFT -> Triple(Icons.Rounded.ArrowBack, "LEFT", NeonCyan)
        GameAction.MOVE_RIGHT -> Triple(Icons.Rounded.ArrowForward, "RIGHT", NeonCyan)
        GameAction.SPECIAL -> Triple(Icons.Rounded.AutoAwesome, "SPECIAL", NeonAmber)
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(BgObsidian.copy(alpha = 0.80f))
            .border(2.5.dp, color, RoundedCornerShape(24.dp))
            .padding(horizontal = 28.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = color,
            modifier = Modifier.size(56.dp)
        )
        Text(
            text = title,
            color = color,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp
        )
        Text(
            text = "KEY ${flash.keyCode}",
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DockActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    isPrimary: Boolean = false,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(if (isPrimary) 62.dp else 50.dp)
                .clip(CircleShape)
                .background(
                    if (isPrimary) tint.copy(alpha = 0.22f) else SurfaceCard.copy(alpha = 0.86f)
                )
                .border(
                    width = if (isPrimary) 2.dp else 1.dp,
                    color = if (isPrimary) tint else Color.White.copy(alpha = 0.2f),
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(if (isPrimary) 30.dp else 24.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun CameraPermissionCard(onRequestPermission: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(BgObsidian)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(NeonCyan.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccessibilityNew,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Text(
                    text = "Camera Access Needed",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "PosePad TV runs Google ML Kit Pose Detection completely on-device to turn your jumps, rolls, and sidesteps into instant Android TV game controls. No video leaves your phone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onRequestPermission,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = NeonCyan,
                        contentColor = BgObsidian
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Enable Camera", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
