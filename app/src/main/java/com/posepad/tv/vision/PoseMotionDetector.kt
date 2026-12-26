package com.posepad.tv.vision

import com.posepad.tv.data.GameAction
import com.posepad.tv.data.MovementMode
import kotlin.math.abs

/**
 * Low-latency, scale-invariant human pose -> game intent classifier.
 *
 * Key design choices for Subway Surfers & arcade games:
 *  - **Scale invariance**: Every displacement and velocity is normalized by torso height
 *    (shoulder-to-hip distance), so it works identically at 1.5 m or 3.5 m from the phone.
 *  - **Velocity-first early trigger**: Detects jump/crouch/step on the rising edge instead of
 *    waiting for the body to reach the apex, shaving 80–150 ms off perceived latency.
 *  - **Adaptive neutral baseline**: Slowly tracks minor drift via EMA while standing neutral,
 *    and freezes during active motions so a held crouch never corrupts the reference height.
 *  - **Hysteresis + per-action cooldowns**: Prevents double-triggering when returning to center.
 *  - **Dual modes**:
 *      1. `IMPULSE_LEAN`: Quick step/lean left or right returns cleanly without opposite input.
 *      2. `THREE_LANE_ZONES`: Tracks 3 virtual floor lanes (Left / Center / Right).
 */
class PoseMotionDetector {

    data class Config(
        val sensitivity: Float = 0.65f,
        val movementMode: MovementMode = MovementMode.IMPULSE_LEAN,
        val enableSpecialGesture: Boolean = true,
        val mirrorControls: Boolean = true,
        val jumpCooldownMs: Long = 420L,
        val horizontalCooldownMs: Long = 240L,
        val crouchCooldownMs: Long = 380L,
        val specialCooldownMs: Long = 950L
    )

    data class DetectionOutput(
        val actions: List<GameAction>,
        val telemetry: DetectorTelemetry
    )

    private var config = Config()

    // Calibration state
    private var calibrated = false
    private var calibrationSamples = 0
    private var sumCenterX = 0f
    private var sumShoulderY = 0f
    private var sumTorsoH = 0f
    private var baseCenterX = 0.5f
    private var baseShoulderY = 0.35f
    private var baseTorsoH = 0.24f

    // Previous frame for velocity estimation
    private var prevTimestampMs = 0L
    private var prevCenterX = 0.5f
    private var prevShoulderY = 0.35f
    private var smoothedVx = 0f
    private var smoothedVy = 0f

    // Hysteresis / state locks
    private var horizontalLock = 0 // -1 left, 0 neutral, +1 right
    private var jumpLocked = false
    private var crouchLocked = false
    private var currentLane = 0 // -1, 0, +1 for THREE_LANE_ZONES mode
    private var handsUpStartMs = 0L

    // Per-action cooldowns
    private val lastTriggeredMs = LongArray(GameAction.entries.size)

    fun updateConfig(newConfig: Config) {
        val modeChanged = newConfig.movementMode != config.movementMode
        config = newConfig
        if (modeChanged) {
            horizontalLock = 0
            currentLane = 0
        }
    }

    fun requestRecalibration() {
        calibrated = false
        calibrationSamples = 0
        sumCenterX = 0f
        sumShoulderY = 0f
        sumTorsoH = 0f
        horizontalLock = 0
        jumpLocked = false
        crouchLocked = false
        currentLane = 0
        handsUpStartMs = 0L
    }

    fun process(snapshot: PoseSnapshot): DetectionOutput {
        val ls = snapshot.leftShoulder
        val rs = snapshot.rightShoulder
        if (ls == null || rs == null || ls.confidence < MIN_CONF || rs.confidence < MIN_CONF) {
            return DetectionOutput(
                actions = emptyList(),
                telemetry = DetectorTelemetry(
                    isCalibrated = calibrated,
                    calibrationProgress = (calibrationSamples / CALIBRATION_FRAMES.toFloat()).coerceIn(0f, 1f),
                    personVisible = false,
                    currentLane = currentLane,
                    baselineCenterX = baseCenterX,
                    baselineShoulderY = baseShoulderY
                )
            )
        }

        // When a player faces the TV camera (front OR back), their physical LEFT side
        // moves toward larger X in the un-mirrored raw sensor frame, so invert X by default.
        val lsx = if (config.mirrorControls) 1f - ls.x else ls.x
        val rsx = if (config.mirrorControls) 1f - rs.x else rs.x
        val shoulderCenterX = (lsx + rsx) * 0.5f
        val shoulderCenterY = (ls.y + rs.y) * 0.5f
        val shoulderWidth = abs(lsx - rsx).coerceAtLeast(0.05f)

        val lh = snapshot.leftHip?.takeIf { it.confidence >= MIN_HIP_CONF }
        val rh = snapshot.rightHip?.takeIf { it.confidence >= MIN_HIP_CONF }

        val centerX: Float
        val torsoHeight: Float
        if (lh != null && rh != null) {
            val lhx = if (config.mirrorControls) 1f - lh.x else lh.x
            val rhx = if (config.mirrorControls) 1f - rh.x else rh.x
            val hipCenterX = (lhx + rhx) * 0.5f
            val hipCenterY = (lh.y + rh.y) * 0.5f
            centerX = shoulderCenterX * 0.55f + hipCenterX * 0.45f
            torsoHeight = abs(hipCenterY - shoulderCenterY).coerceIn(0.09f, 0.55f)
        } else {
            // Partial-body fallback (upper body only visible)
            centerX = shoulderCenterX
            torsoHeight = (shoulderWidth * 1.35f).coerceIn(0.09f, 0.55f)
        }

        val now = snapshot.timestampMs

        // 1. Auto-calibration across first N clean frames
        if (!calibrated) {
            sumCenterX += centerX
            sumShoulderY += shoulderCenterY
            sumTorsoH += torsoHeight
            calibrationSamples++
            if (calibrationSamples >= CALIBRATION_FRAMES) {
                baseCenterX = sumCenterX / calibrationSamples
                baseShoulderY = sumShoulderY / calibrationSamples
                baseTorsoH = (sumTorsoH / calibrationSamples).coerceAtLeast(0.10f)
                calibrated = true
            }
            prevTimestampMs = now
            prevCenterX = centerX
            prevShoulderY = shoulderCenterY
            smoothedVx = 0f
            smoothedVy = 0f

            return DetectionOutput(
                actions = emptyList(),
                telemetry = DetectorTelemetry(
                    isCalibrated = calibrated,
                    calibrationProgress = (calibrationSamples / CALIBRATION_FRAMES.toFloat()).coerceIn(0f, 1f),
                    personVisible = true,
                    currentLane = currentLane,
                    baselineCenterX = baseCenterX,
                    baselineShoulderY = baseShoulderY
                )
            )
        }

        // 2. Compute normalized displacement and smoothed velocity (in torso-heights per second)
        val dtSec = if (prevTimestampMs > 0L) {
            ((now - prevTimestampMs).coerceIn(8L, 250L)) / 1000f
        } else {
            0.033f
        }
        val rawVx = (centerX - prevCenterX) / baseTorsoH / dtSec
        val rawVy = (shoulderCenterY - prevShoulderY) / baseTorsoH / dtSec

        // Low-pass filter removes single-frame ML Kit landmark jitter while preserving fast edges
        smoothedVx = smoothedVx * 0.40f + rawVx * 0.60f
        smoothedVy = smoothedVy * 0.35f + rawVy * 0.65f

        val offsetX = (centerX - baseCenterX) / baseTorsoH
        val offsetY = (shoulderCenterY - baseShoulderY) / baseTorsoH // negative = upward (jump)

        prevTimestampMs = now
        prevCenterX = centerX
        prevShoulderY = shoulderCenterY

        // 3. Sensitivity scaling (higher sensitivity -> lower thresholds)
        val s = config.sensitivity.coerceIn(0.1f, 1.0f)
        val scale = 1.45f - s * 0.85f // s=0.1 -> 1.365, s=0.65 -> 0.897, s=1.0 -> 0.60

        val jumpDispThresh = 0.24f * scale
        val jumpVelThresh = 1.65f * scale
        val crouchDispThresh = 0.28f * scale
        val crouchVelThresh = 1.55f * scale
        val horizDispThresh = 0.34f * scale
        val horizVelThresh = 2.05f * scale
        val laneBoundary = 0.46f * scale

        val actions = ArrayList<GameAction>(2)

        // 4. JUMP detection (rising edge velocity OR sustained upward displacement)
        val jumpRelease = -jumpDispThresh * 0.45f
        if (!jumpLocked) {
            val isJumpImpulse = smoothedVy < -jumpVelThresh && offsetY < -jumpDispThresh * 0.32f
            val isJumpHeight = offsetY < -jumpDispThresh
            if ((isJumpImpulse || isJumpHeight) && canTrigger(GameAction.JUMP, now, config.jumpCooldownMs)) {
                actions.add(GameAction.JUMP)
                markTriggered(GameAction.JUMP, now)
                jumpLocked = true
            }
        } else if (offsetY > jumpRelease && smoothedVy > -0.6f) {
            jumpLocked = false
        }

        // 5. CROUCH / ROLL detection
        val crouchRelease = crouchDispThresh * 0.45f
        if (!crouchLocked && !jumpLocked) {
            val isCrouchImpulse = smoothedVy > crouchVelThresh && offsetY > crouchDispThresh * 0.32f
            val isCrouchDepth = offsetY > crouchDispThresh
            if ((isCrouchImpulse || isCrouchDepth) && canTrigger(GameAction.CROUCH, now, config.crouchCooldownMs)) {
                actions.add(GameAction.CROUCH)
                markTriggered(GameAction.CROUCH, now)
                crouchLocked = true
            }
        } else if (offsetY < crouchRelease && smoothedVy < 0.6f) {
            crouchLocked = false
        }

        // 6. Horizontal movement (LEFT / RIGHT)
        when (config.movementMode) {
            MovementMode.IMPULSE_LEAN -> {
                val returnBand = horizDispThresh * 0.42f
                when (horizontalLock) {
                    0 -> {
                        val triggerLeft = offsetX < -horizDispThresh ||
                            (smoothedVx < -horizVelThresh && offsetX < -horizDispThresh * 0.35f)
                        val triggerRight = offsetX > horizDispThresh ||
                            (smoothedVx > horizVelThresh && offsetX > horizDispThresh * 0.35f)

                        if (triggerLeft && canTrigger(GameAction.MOVE_LEFT, now, config.horizontalCooldownMs)) {
                            actions.add(GameAction.MOVE_LEFT)
                            markTriggered(GameAction.MOVE_LEFT, now)
                            horizontalLock = -1
                        } else if (triggerRight && canTrigger(GameAction.MOVE_RIGHT, now, config.horizontalCooldownMs)) {
                            actions.add(GameAction.MOVE_RIGHT)
                            markTriggered(GameAction.MOVE_RIGHT, now)
                            horizontalLock = 1
                        }
                    }

                    -1 -> if (offsetX > -returnBand && abs(smoothedVx) < horizVelThresh * 0.7f) {
                        horizontalLock = 0
                    }

                    1 -> if (offsetX < returnBand && abs(smoothedVx) < horizVelThresh * 0.7f) {
                        horizontalLock = 0
                    }
                }
            }

            MovementMode.THREE_LANE_ZONES -> {
                val hysteresis = 0.08f
                val targetLane = when (currentLane) {
                    -1 -> if (offsetX > -laneBoundary + hysteresis) 0 else -1
                    1 -> if (offsetX < laneBoundary - hysteresis) 0 else 1
                    else -> when {
                        offsetX < -laneBoundary -> -1
                        offsetX > laneBoundary -> 1
                        else -> 0
                    }
                }
                if (targetLane != currentLane) {
                    val action = if (targetLane < currentLane) GameAction.MOVE_LEFT else GameAction.MOVE_RIGHT
                    if (canTrigger(action, now, config.horizontalCooldownMs)) {
                        actions.add(action)
                        markTriggered(action, now)
                        currentLane = if (targetLane < currentLane) currentLane - 1 else currentLane + 1
                    }
                }
            }
        }

        // 7. SPECIAL gesture: Both hands raised cleanly above shoulders (e.g., Hoverboard)
        if (config.enableSpecialGesture) {
            val lw = snapshot.leftWrist?.takeIf { it.confidence >= MIN_WRIST_CONF }
            val rw = snapshot.rightWrist?.takeIf { it.confidence >= MIN_WRIST_CONF }
            val bothHandsHigh = lw != null && rw != null &&
                lw.y < (ls.y - baseTorsoH * 0.16f) &&
                rw.y < (rs.y - baseTorsoH * 0.16f)

            if (bothHandsHigh) {
                if (handsUpStartMs == 0L) {
                    handsUpStartMs = now
                } else if (now - handsUpStartMs >= HANDS_UP_HOLD_MS &&
                    canTrigger(GameAction.SPECIAL, now, config.specialCooldownMs)
                ) {
                    actions.add(GameAction.SPECIAL)
                    markTriggered(GameAction.SPECIAL, now)
                    handsUpStartMs = now + config.specialCooldownMs
                }
            } else {
                handsUpStartMs = 0L
            }
        }

        // 8. Slow EMA baseline adaptation ONLY when user is clearly neutral and still
        val isNeutralAndStill = !jumpLocked && !crouchLocked &&
            abs(smoothedVx) < 0.45f && abs(smoothedVy) < 0.45f &&
            abs(offsetY) < 0.12f
        if (isNeutralAndStill) {
            if (config.movementMode == MovementMode.IMPULSE_LEAN && horizontalLock == 0 && abs(offsetX) < 0.16f) {
                baseCenterX = baseCenterX * (1f - EMA_ALPHA) + centerX * EMA_ALPHA
            }
            baseShoulderY = baseShoulderY * (1f - EMA_ALPHA) + shoulderCenterY * EMA_ALPHA
            baseTorsoH = baseTorsoH * (1f - EMA_ALPHA_TORSO) + torsoHeight * EMA_ALPHA_TORSO
        }

        return DetectionOutput(
            actions = actions,
            telemetry = DetectorTelemetry(
                isCalibrated = true,
                calibrationProgress = 1f,
                personVisible = true,
                currentLane = currentLane,
                baselineCenterX = baseCenterX,
                baselineShoulderY = baseShoulderY,
                offsetX = offsetX,
                offsetY = offsetY
            )
        )
    }

    private fun canTrigger(action: GameAction, nowMs: Long, cooldownMs: Long): Boolean {
        return nowMs - lastTriggeredMs[action.ordinal] >= cooldownMs
    }

    private fun markTriggered(action: GameAction, nowMs: Long) {
        lastTriggeredMs[action.ordinal] = nowMs
    }

    companion object {
        private const val CALIBRATION_FRAMES = 10
        private const val HANDS_UP_HOLD_MS = 160L
        private const val MIN_CONF = 0.45f
        private const val MIN_HIP_CONF = 0.38f
        private const val MIN_WRIST_CONF = 0.40f
        private const val EMA_ALPHA = 0.025f
        private const val EMA_ALPHA_TORSO = 0.015f
    }
}
