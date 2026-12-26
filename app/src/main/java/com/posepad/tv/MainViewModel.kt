package com.posepad.tv

import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.posepad.tv.adb.AdbClient
import com.posepad.tv.adb.LocalNetworkValidator
import com.posepad.tv.data.AppSettings
import com.posepad.tv.data.GameAction
import com.posepad.tv.data.GameProfile
import com.posepad.tv.data.MovementMode
import com.posepad.tv.vision.DetectorTelemetry
import com.posepad.tv.vision.PoseMotionDetector
import com.posepad.tv.vision.PoseSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActionFlash(
    val action: GameAction,
    val keyCode: Int,
    val timestampMs: Long
)

data class LivePoseUiState(
    val trackingActive: Boolean = true,
    val latestPose: PoseSnapshot? = null,
    val telemetry: DetectorTelemetry = DetectorTelemetry(),
    val inferenceMs: Long = 0L,
    val fps: Float = 0f,
    val lastActionFlash: ActionFlash? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as PosePadApp
    private val keyManager = app.keyManager
    val adbClient = app.adbClient
    private val settingsRepo = app.settingsRepository

    val settings: StateFlow<AppSettings> = settingsRepo.settings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppSettings()
    )

    val connectionState: StateFlow<AdbClient.ConnectionState> = adbClient.state
    val adbLatencyMs: StateFlow<Long?> = adbClient.lastLatencyMs
    val commandsSent: StateFlow<Long> = adbClient.commandsSent
    val lastDispatchedLabel: StateFlow<String?> = adbClient.lastDispatchedLabel

    private val _livePose = MutableStateFlow(LivePoseUiState())
    val livePose: StateFlow<LivePoseUiState> = _livePose.asStateFlow()

    private val _keyFingerprint = MutableStateFlow("Loading...")
    val keyFingerprint: StateFlow<String> = _keyFingerprint.asStateFlow()

    private val _phoneLocalIp = MutableStateFlow<String?>(null)
    val phoneLocalIp: StateFlow<String?> = _phoneLocalIp.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val motionDetector = PoseMotionDetector()

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val manager = application.getSystemService(VibratorManager::class.java)
        manager?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        application.getSystemService(Vibrator::class.java)
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _keyFingerprint.value = runCatching { keyManager.getPublicKeyFingerprint() }
                .getOrDefault("Unavailable")
            _phoneLocalIp.value = LocalNetworkValidator.getDeviceLocalIp()
        }

        // Keep detector config & ADB command mode synchronized with persisted settings
        viewModelScope.launch {
            settings.collect { s ->
                adbClient.setCommandMode(s.commandMode)
                motionDetector.updateConfig(
                    PoseMotionDetector.Config(
                        sensitivity = s.sensitivity,
                        movementMode = s.movementMode,
                        enableSpecialGesture = s.enableSpecialGesture,
                        mirrorControls = s.mirrorFrontPreview,
                        jumpCooldownMs = s.jumpCooldownMs.toLong(),
                        horizontalCooldownMs = s.horizontalCooldownMs.toLong(),
                        crouchCooldownMs = s.crouchCooldownMs.toLong(),
                        specialCooldownMs = s.specialCooldownMs.toLong()
                    )
                )
            }
        }
    }

    fun refreshNetworkInfo() {
        viewModelScope.launch(Dispatchers.IO) {
            _phoneLocalIp.value = LocalNetworkValidator.getDeviceLocalIp()
        }
    }

    fun connectToTv(host: String, portText: String, enforceLanOnly: Boolean) {
        val port = portText.trim().toIntOrNull() ?: 5555
        viewModelScope.launch {
            settingsRepo.saveTvTarget(host, port, enforceLanOnly)
        }
        adbClient.connect(host, port, enforceLanOnly)
    }

    fun disconnectFromTv() {
        adbClient.disconnect()
    }

    fun pingTv() {
        adbClient.pingLatency()
    }

    fun sendManualKey(keyCode: Int, label: String) {
        val sent = adbClient.sendKeyEvent(keyCode, label)
        if (!sent && connectionState.value !is AdbClient.ConnectionState.Connected) {
            _statusBanner.value = "Connect to your Android TV first."
        } else {
            triggerHaptic(light = true)
        }
    }

    fun rotateAdbKey() {
        viewModelScope.launch(Dispatchers.IO) {
            adbClient.disconnect()
            runCatching {
                keyManager.rotateKeyPair()
                _keyFingerprint.value = keyManager.getPublicKeyFingerprint()
                _statusBanner.value = "New RSA-2048 key generated. Approve it on TV when reconnecting."
            }.onFailure {
                _statusBanner.value = "Failed to rotate key: ${it.message}"
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun toggleCameraLens() {
        viewModelScope.launch {
            settingsRepo.setUseFrontCamera(!settings.value.useFrontCamera)
            motionDetector.requestRecalibration()
        }
    }

    fun toggleTracking() {
        val next = !_livePose.value.trackingActive
        _livePose.value = _livePose.value.copy(trackingActive = next)
        if (next) {
            motionDetector.requestRecalibration()
        }
    }

    fun recalibrate() {
        motionDetector.requestRecalibration()
        triggerHaptic(light = true)
    }

    fun onPoseFrame(snapshot: PoseSnapshot, inferenceMs: Long, fps: Float) {
        val currentState = _livePose.value
        val activeSettings = settings.value

        if (!currentState.trackingActive) {
            _livePose.value = currentState.copy(
                latestPose = snapshot,
                inferenceMs = inferenceMs,
                fps = fps
            )
            return
        }

        val result = motionDetector.process(snapshot)
        var newFlash = currentState.lastActionFlash

        for (action in result.actions) {
            val keyCode = activeSettings.keyCodeFor(action)
            val isDouble = action == GameAction.SPECIAL && activeSettings.doubleTapSpecial
            adbClient.sendKeyEvent(
                keyCode = keyCode,
                label = "${action.shortLabel} ($keyCode)",
                doubleTap = isDouble
            )
            newFlash = ActionFlash(
                action = action,
                keyCode = keyCode,
                timestampMs = SystemClock.elapsedRealtime()
            )
            if (activeSettings.hapticsEnabled) {
                triggerHaptic(light = false)
            }
        }

        _livePose.value = currentState.copy(
            latestPose = snapshot,
            telemetry = result.telemetry,
            inferenceMs = inferenceMs,
            fps = fps,
            lastActionFlash = newFlash
        )
    }

    fun onNoPose(inferenceMs: Long, fps: Float) {
        val current = _livePose.value
        _livePose.value = current.copy(
            latestPose = null,
            telemetry = current.telemetry.copy(personVisible = false),
            inferenceMs = inferenceMs,
            fps = fps
        )
    }

    fun selectProfile(profile: GameProfile) {
        viewModelScope.launch {
            settingsRepo.selectProfile(profile)
            motionDetector.requestRecalibration()
        }
    }

    fun updateActionKeyCode(action: GameAction, keyCode: Int) {
        viewModelScope.launch { settingsRepo.setActionKeyCode(action, keyCode) }
    }

    fun updateSensitivity(value: Float) {
        viewModelScope.launch { settingsRepo.setSensitivity(value) }
    }

    fun updateMovementMode(mode: MovementMode) {
        viewModelScope.launch { settingsRepo.setMovementMode(mode) }
    }

    fun updateCommandMode(mode: AdbClient.CommandMode) {
        viewModelScope.launch { settingsRepo.setCommandMode(mode) }
    }

    fun updateShowSkeleton(show: Boolean) {
        viewModelScope.launch { settingsRepo.setShowSkeletonOverlay(show) }
    }

    fun updateHaptics(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setHapticsEnabled(enabled) }
    }

    fun updateMirrorControls(mirror: Boolean) {
        viewModelScope.launch { settingsRepo.setMirrorFrontPreview(mirror) }
    }

    fun updateSpecialGesture(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setEnableSpecialGesture(enabled) }
    }

    fun updateDoubleTapSpecial(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setDoubleTapSpecial(enabled) }
    }

    fun updateCooldowns(jumpMs: Int, horizMs: Int, crouchMs: Int) {
        viewModelScope.launch { settingsRepo.setCooldowns(jumpMs, horizMs, crouchMs) }
    }

    private fun triggerHaptic(light: Boolean) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        runCatching {
            val duration = if (light) 18L else 28L
            val amplitude = if (light) 90 else 160
            vib.vibrate(VibrationEffect.createOneShot(duration, amplitude))
        }
    }

    override fun onCleared() {
        super.onCleared()
        adbClient.disconnect()
    }
}
