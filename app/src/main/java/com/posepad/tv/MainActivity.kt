package com.posepad.tv

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.posepad.tv.ui.screens.ConnectScreen
import com.posepad.tv.ui.screens.GamesScreen
import com.posepad.tv.ui.screens.PlayScreen
import com.posepad.tv.ui.screens.SetupGuideScreen
import com.posepad.tv.ui.theme.BgObsidian
import com.posepad.tv.ui.theme.NeonCyan
import com.posepad.tv.ui.theme.PosePadTheme
import com.posepad.tv.ui.theme.SurfaceCard
import com.posepad.tv.ui.theme.TextSecondary

private enum class AppTab(val label: String, val icon: ImageVector) {
    PLAY("Play", Icons.Rounded.PlayCircle),
    CONNECT("Connect", Icons.Rounded.Tv),
    GAMES("Games", Icons.Rounded.SportsEsports),
    GUIDE("Guide", Icons.Rounded.HelpOutline)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep phone screen awake while tracking poses during gameplay
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            PosePadTheme {
                PosePadRoot()
            }
        }
    }
}

@Composable
private fun PosePadRoot(viewModel: MainViewModel = viewModel()) {
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.PLAY) }
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val adbLatencyMs by viewModel.adbLatencyMs.collectAsStateWithLifecycle()
    val commandsSent by viewModel.commandsSent.collectAsStateWithLifecycle()
    val lastDispatchedLabel by viewModel.lastDispatchedLabel.collectAsStateWithLifecycle()
    val livePose by viewModel.livePose.collectAsStateWithLifecycle()
    val keyFingerprint by viewModel.keyFingerprint.collectAsStateWithLifecycle()
    val phoneLocalIp by viewModel.phoneLocalIp.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val message = statusBanner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearBanner()
    }

    Scaffold(
        containerColor = BgObsidian,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = SurfaceCard) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BgObsidian,
                            selectedTextColor = NeonCyan,
                            indicatorColor = NeonCyan,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                AppTab.PLAY -> PlayScreen(
                    settings = settings,
                    connectionState = connectionState,
                    adbLatencyMs = adbLatencyMs,
                    livePose = livePose,
                    onPoseFrame = viewModel::onPoseFrame,
                    onNoPose = viewModel::onNoPose,
                    onSwitchCamera = viewModel::toggleCameraLens,
                    onToggleTracking = viewModel::toggleTracking,
                    onRecalibrate = viewModel::recalibrate,
                    onToggleSkeleton = { viewModel.updateShowSkeleton(!settings.showSkeletonOverlay) },
                    onOpenConnectTab = { selectedTab = AppTab.CONNECT }
                )

                AppTab.CONNECT -> ConnectScreen(
                    settings = settings,
                    connectionState = connectionState,
                    adbLatencyMs = adbLatencyMs,
                    commandsSent = commandsSent,
                    lastDispatchedLabel = lastDispatchedLabel,
                    keyFingerprint = keyFingerprint,
                    phoneLocalIp = phoneLocalIp,
                    onConnect = viewModel::connectToTv,
                    onDisconnect = viewModel::disconnectFromTv,
                    onPing = viewModel::pingTv,
                    onManualKey = viewModel::sendManualKey,
                    onRotateKey = viewModel::rotateAdbKey,
                    onRefreshNetwork = viewModel::refreshNetworkInfo,
                    onOpenGuide = { selectedTab = AppTab.GUIDE }
                )

                AppTab.GAMES -> GamesScreen(
                    settings = settings,
                    onSelectProfile = viewModel::selectProfile,
                    onUpdateKeyCode = viewModel::updateActionKeyCode,
                    onUpdateSensitivity = viewModel::updateSensitivity,
                    onUpdateMovementMode = viewModel::updateMovementMode,
                    onUpdateCommandMode = viewModel::updateCommandMode,
                    onUpdateMirrorControls = viewModel::updateMirrorControls,
                    onUpdateHaptics = viewModel::updateHaptics,
                    onUpdateSpecialGesture = viewModel::updateSpecialGesture,
                    onUpdateDoubleTapSpecial = viewModel::updateDoubleTapSpecial,
                    onUpdateCooldowns = viewModel::updateCooldowns
                )

                AppTab.GUIDE -> SetupGuideScreen()
            }
        }
    }
}
